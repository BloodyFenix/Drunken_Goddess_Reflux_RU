"""Сборка классов русской оболочки для Drunken Goddess Reflux 5.0.3."""

import os
import re
import struct
import subprocess
import zipfile

from .dex_utils import Dex, string


def class_names(data):
    # Для остальных DEX нужны только имена классов.
    if data[:8] != b"dex\n039\0":
        raise ValueError("Ожидался файл DEX версии 039.")
    strings, types, count, rows = (struct.unpack_from("<I", data, at)[0] for at in (60, 68, 96, 100))
    names = set()
    for i in range(count):
        kind = struct.unpack_from("<I", data, rows + 32 * i)[0]
        index = struct.unpack_from("<I", data, types + 4 * kind)[0]
        offset = struct.unpack_from("<I", data, strings + 4 * index)[0]
        names.add(string(data, offset))
    if len(names) != count:
        raise ValueError("Таблица DEX содержит повторные определения классов.")
    return names


def d8(source, output, tools, android_jar):
    archive = output.with_suffix(".zip")
    args = [
        "java", "-Xmx2g", "-cp", tools / "lib" / "d8.jar", "com.android.tools.r8.D8",
        "--min-api", "28", "--no-desugaring", "--lib", android_jar, "--output", archive, source,
    ]
    subprocess.run(args, check=True, cwd=output.parent)
    with zipfile.ZipFile(archive) as bundle:
        if bundle.namelist() != ["classes.dex"]:
            raise ValueError(f"D8 не создал единственный DEX для {source.name}.")
        data = bundle.read("classes.dex")
    output.write_bytes(data)
    subprocess.run([tools / "dexdump.exe", output], stdout=subprocess.DEVNULL, check=True, cwd=output.parent)
    return data


def prepare(apk, work, tools, android_jar, original):
    data = apk.read("classes3.dex")
    if not original:
        # В русской сборке заменяемые классы уже перенесены в classes5.dex.
        return data, Dex(apk.read("classes5.dex"))

    old = Dex(data)
    if len(old.rows) != 9031 or len(old.targets) != 20:
        raise ValueError("Структура classes3.dex не соответствует исходному APK 5.0.3.")
    source = work / "stripped-input.dex"
    source.write_bytes(old.strip())
    stripped = d8(source, work / "classes3.dex", tools, android_jar)
    new = Dex(stripped)
    if new.targets or set(new.rows) != set(old.rows) - old.targets:
        raise ValueError("После обработки classes3.dex изменился состав классов Winlator.")
    for name in new.rows:
        if new.signature(name) != old.signature(name):
            raise ValueError(f"Изменилась сигнатура класса Winlator {name!r}.")
    return stripped, old


def check_classes(previous, new):
    # При обработке исходного APK удаляем проверку обновлений вместе с её вложенными классами.
    prefix = b"Lcom/winlator/cmod/DgrUpdateChecker"
    removed = {name for name in previous.targets if name == prefix + b";" or name.startswith(prefix + b"$")}
    required = previous.targets - removed
    if not required or not required.issubset(new.rows):
        raise ValueError("В новой оболочке отсутствуют классы, необходимые Winlator.")
    if b"Lcom/winlator/cmod/PakMigration;" not in new.rows:
        raise ValueError("В исходниках отсутствует PakMigration.java.")
    for name in required:
        before, members = previous.signature(name)
        after, updated = new.signature(name)
        if before[:2] != after[:2] or not set(before[2]).issubset(after[2]):
            raise ValueError(f"Изменилась иерархия класса {name!r}.")
        for key, value in members.items():
            # Пропускаем закрытые члены и вспомогательные методы компилятора Java.
            if value[1] & (0x2 | 0x1000):
                continue
            if updated.get(key) != value:
                raise ValueError(f"Нарушена совместимость с прежней оболочкой для {key!r}.")


def javac(files, out, classpath):
    out.mkdir()
    args = [
        "javac.exe", "--release", "8", "-encoding", "UTF-8",
        "-classpath", os.pathsep.join(map(str, classpath)), "-d", out, *files,
    ]
    subprocess.run(args, check=True, cwd=out.parent)


def compile_dex(apk, project, work, tools, android_jar, original):
    """Вернуть classes3.dex и classes5.dex для упаковки в APK."""
    project, work = project.resolve(), work.resolve()
    tools, android_jar = tools.resolve(), android_jar.resolve()
    shared, previous = prepare(apk, work, tools, android_jar, original)
    occupied = class_names(shared)
    if len(occupied) != 9011:
        raise ValueError("Неверное число классов в classes3.dex.")
    for name in apk.namelist():
        if name in ("classes3.dex", "classes5.dex") or not re.fullmatch(r"classes[0-9]*\.dex", name):
            continue
        names = class_names(apk.read(name))
        if occupied & names:
            raise ValueError(f"Повторное определение класса в {name}.")
        occupied.update(names)

    sources = sorted((project / "src" / "java").rglob("*.java"))
    stubs = sorted((project / "src" / "stubs").rglob("*.java"))
    if not sources or not stubs:
        raise ValueError("Проверьте исходники Java в src/java и заглушки в src/stubs.")
    snapshot = {p: p.read_bytes() for p in sources + stubs}
    api = work / "api"
    classes = work / "classes"
    javac(stubs, api, [android_jar])
    javac(sources, classes, [android_jar, api])

    # В JAR попадают только классы приложения. Заглушки нужны лишь для javac.
    jar = work / "launcher.jar"
    with zipfile.ZipFile(jar, "w") as archive:
        for file in sorted(classes.rglob("*.class")):
            archive.write(file, file.relative_to(classes).as_posix())
        expected = {b"L" + name.removesuffix(".class").encode() + b";" for name in archive.namelist()}
    if occupied & expected:
        raise ValueError(f"Класс оболочки уже есть в APK — {min(occupied & expected)!r}.")

    launcher = d8(jar, work / "classes5.dex", tools, android_jar)
    current = Dex(launcher)
    if class_names(launcher) != expected or set(current.rows) != expected:
        raise ValueError("Состав классов в JAR и classes5.dex не совпал.")
    check_classes(previous, current)
    for path, saved in snapshot.items():
        if path.read_bytes() != saved:
            raise RuntimeError(f"Во время сборки изменился файл {path}. Повторите сборку.")
    print(f"Проверено классов Winlator — {len(occupied)}. Собрано классов оболочки — {len(expected)}.")
    return {"classes3.dex": shared, "classes5.dex": launcher}
