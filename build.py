"""Собрать русскую оболочку из релизного или исходного APK 5.0.3."""

import argparse
import copy
import hashlib
import json
import os
import shutil
import subprocess
import sys
import tempfile
import zipfile
from datetime import datetime
from pathlib import Path

from tools import android_identity
from tools import build_mods as mods
from tools import cheat_menu as menu
from tools import loading
from tools.compiler import compile_dex


ROOT = Path(__file__).resolve().parent
RELEASE = "DrunkenGoddessReflux-5.0.3-RU-CheatMenu-GVH.apk"
RU_HASH = "1c04e9a3e78a29a6d8151a54284bf28b2f937a27f09c4f63b47277a2f96121c5"
ORIGINAL_HASH = "83f6e25c577f83a40c9cace8266ba79214cdd7dc023e0dd4d9159f91fc05b248"
PROFILE = "assets/inputcontrols/profiles/controls-5.icp"
DLL = "assets/dgr_version_vi2.dll"


def sdk_paths():
    locations = [Path(os.environ[key]) for key in ("ANDROID_HOME", "ANDROID_SDK_ROOT") if os.getenv(key)]
    locations.append(Path.home() / "AppData/Local/Android/Sdk")
    for sdk in locations:
        tools = sdk / "build-tools/33.0.2"
        jar = sdk / "platforms/android-34/android.jar"
        files = ("lib/d8.jar", "lib/apksigner.jar", "zipalign.exe", "dexdump.exe")
        if jar.is_file() and all((tools / file).is_file() for file in files):
            return tools.resolve(), jar.resolve()
    raise ValueError("Проверьте ANDROID_HOME и установку Android SDK 34 и Build Tools 33.0.2.")


def russian_language(data):
    """Выбрать русский язык и убрать дополнительную кнопку вьетнамской локализации."""
    if hashlib.sha256(data).hexdigest() != "92236c98bfcc16e30ea60af85698bf1033fae631283fbf5a3140d06bb90ca019":
        raise ValueError("Неизвестная версия библиотеки выбора языка.")
    dll = bytearray(data)
    dll[763637] = 0xC3
    labels = "vi\0Tiếng Việt\0vietnamese\0".encode("utf-16le")
    start = dll.index(labels)
    dll[start:start + len(labels)] = "ru\0".encode("utf-16le").ljust(len(labels), b"\0")
    # Обнуляем таблицу добавленного перевода. Обработчик курсора остаётся на месте.
    dll[628736:628736 + 134504] = bytes(134504)
    if hashlib.sha256(dll).hexdigest() != "472eed577837d32453a2256f7c57da79c512e26be02f9784cf7ca0749dc80f08":
        raise ValueError("Не совпала контрольная сумма русской библиотеки.")
    return bytes(dll)


def prepare_original(apk, work, options, replacements):
    """Собрать архив игры, не меняя оригинальные пакеты Unreal Engine."""
    ffmpeg = shutil.which(options.ffmpeg)
    if not ffmpeg:
        raise ValueError("Укажите путь к ffmpeg.exe в параметре --ffmpeg.")
    staged = work / "staged/~mods"
    staged.mkdir(parents=True)
    clips = mods.stage_mods(options.mods.resolve(), staged)
    if not (staged.parent / "Win64").is_dir():
        raise ValueError("Для сборки из Ludashi нужен ZIP с чит-панелью версии 301201. См. docs/BUILD.md.")
    if not all((staged / ("PukeyGoddessGrickVoiceRU_P" + suffix)).is_file() for suffix in mods.EXTENSIONS):
        raise ValueError("Поместите в mods установщик GVH или VoiceGVH.zip.")
    version = russian_language(apk.read(DLL))
    replacements[DLL] = version
    packed = work / "game_data.zip"
    with apk.open(mods.DATA) as raw, zipfile.ZipFile(raw) as game:
        if game.read(menu.WIN64 + "version.dll") != apk.read(DLL):
            raise ValueError("Версии библиотек выбора языка в исходной сборке отличаются.")
        for name, data in loading.prepare(game, work, ffmpeg).items():
            replacements["assets/" + name] = data
        mods.prepare_clips(game, clips, staged)
        mods.repack_game(game, staged, packed, version)
    return packed


def repack(apk, target, replacements, game_data):
    with zipfile.ZipFile(target, "w", allowZip64=False) as out:
        if game_data is not None:
            menu.add_update_assets(out, game_data)
        for item in apk.infolist():
            name = item.filename
            if name.startswith("META-INF/") or name in replacements:
                continue
            if name == mods.DATA and game_data is not None:
                out.write(game_data, name, compress_type=zipfile.ZIP_STORED)
                continue
            entry = copy.copy(item)
            entry.extra = b""
            with apk.open(item) as src, out.open(entry, "w") as dst:
                shutil.copyfileobj(src, dst, mods.CHUNK)
        for name, data in replacements.items():
            compression = apk.getinfo(name).compress_type if name in apk.NameToInfo else zipfile.ZIP_STORED
            out.writestr(name, data, compress_type=compression)


def align_and_sign(tools, work, keystore):
    align = tools / "zipalign.exe"
    signer = ["java", "-jar", tools / "lib/apksigner.jar"]
    result = work / "aligned.apk"
    subprocess.run([align, "-p", "4", work / "unsigned.apk", result], check=True)
    if keystore:
        signed = work / "signed.apk"
        # Пароль запрашивает apksigner. Сборщик его не сохраняет.
        subprocess.run(signer + [
            "sign", "--ks", keystore.resolve(), "--v4-signing-enabled", "false", "--out", signed, result,
        ], check=True)
        subprocess.run(signer + ["verify", "--verbose", signed], check=True)
        result = signed
    subprocess.run([align, "-c", "-p", "4", result], check=True)
    return result


def build(options):
    path = options.apk
    if path is None:
        path = ROOT / RELEASE
        if not path.is_file():
            path = ROOT.parent / RELEASE
    if not path.is_file():
        raise ValueError("Положите APK рядом с build.py или укажите его путь через --apk.")
    if options.keystore and not options.keystore.is_file():
        raise ValueError("Файл ключа подписи не найден.")
    tools, jar = sdk_paths()
    with path.open("rb") as stream:
        checksum = mods.digest(stream)
    if checksum not in {RU_HASH, ORIGINAL_HASH}:
        raise ValueError(f"Входной APK отличается от поддерживаемых версий 5.0.3. SHA-256 — {checksum}")
    original = checksum == ORIGINAL_HASH
    if not original and (options.mods != ROOT / "mods" or options.ffmpeg != "ffmpeg.exe"):
        raise ValueError("Для замены модов и генерации заставок укажите исходный APK Ludashi.")
    output = ROOT / "build"
    output.mkdir(exist_ok=True)
    with tempfile.TemporaryDirectory(dir=output) as temp:
        work = Path(temp)
        with zipfile.ZipFile(path) as apk:
            print("Компилирую Java и проверяю совместимость классов.")
            items = compile_dex(apk, ROOT, work, tools, jar, original)
            profile = json.loads((ROOT / "config/controls-5.icp").read_bytes())
            items[PROFILE] = json.dumps(profile, separators=(",", ":")).encode()
            items[menu.PROFILE] = menu.controls(items[PROFILE])
            game = None
            if original:
                items.update(android_identity.replacements(apk))
                game = prepare_original(apk, work, options, items)
            else:
                print("Беру игровые данные, моды и заставки из релизного APK.")
            repack(apk, work / "unsigned.apk", items, game)
        result = align_and_sign(tools, work, options.keystore)
        with zipfile.ZipFile(result) as check:
            android_identity.verify(check)
            error = check.testzip()
            if error or len(set(check.namelist())) != len(check.namelist()):
                raise ValueError("Нарушена целостность APK.")
            for key, data in items.items():
                if check.read(key) != data:
                    raise ValueError(f"Не совпало содержимое {key}.")
            if original:
                with check.open(mods.DATA) as raw, zipfile.ZipFile(raw) as data:
                    menu.verify_translation(check, data, work / "staged/Win64")
        kind = "signed" if options.keystore else "unsigned"
        target = output / f"DrunkenGoddessReflux-5.0.3-RU-{datetime.now():%Y%m%d-%H%M%S}-{kind}.apk"
        if target.exists():
            raise FileExistsError(target)
        result.rename(target)
    print(f"Готово — {target}")
    if not options.keystore:
        print("APK без подписи. Для установки соберите его с параметром --keystore.")


if __name__ == "__main__":
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--apk", type=Path, help="Путь к релизному RU или исходному APK Ludashi.")
    parser.add_argument("--mods", type=Path, default=ROOT / "mods", help="Каталог модов для исходного APK.")
    parser.add_argument("--ffmpeg", default="ffmpeg.exe", help="FFmpeg с поддержкой libwebp для исходного APK.")
    parser.add_argument("--keystore", type=Path, help="Личное хранилище с одним ключом подписи.")
    try:
        build(parser.parse_args())
    except (ValueError, OSError, KeyError, RuntimeError, subprocess.CalledProcessError, zipfile.BadZipFile) as exc:
        sys.exit(f"Сборка остановлена. {exc}")
