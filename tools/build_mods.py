"""Сборка дополнений, перевода и голосовых пакетов."""

import hashlib
import json
import shutil
import zipfile
from pathlib import PureWindowsPath

from . import cheat_menu


DATA = "assets/game_data.zip"
DEST = "PUKEY_GODDESS_SHOT_TRICK/Content/Paks/~mods/"
MOVIE_PATCH = "LocalMovies_P.pak"
EXTENSIONS = {".pak", ".ucas", ".utoc"}
VOICE_PACKS = {"xenvoiceru_p": "XEN", "pukeygoddessgrickvoiceru_p": "GVH"}
RESERVED = {"global", "pukey_goddess_shot_trick-windows"}
CHUNK = 1024 * 1024


def digest(stream):
    result = hashlib.sha256()
    while block := stream.read(CHUNK):
        result.update(block)
    return result.hexdigest()


def read_gvh(path, add):
    # Установщик GVH содержит обычный ZIP. Читаем только данные озвучки без запуска EXE.
    error = f"В {path.name} нет установщика GVH для PUKEY GODDESS SHOT TRICK."
    if not zipfile.is_zipfile(path):
        raise ValueError(error)
    with zipfile.ZipFile(path) as archive:
        if "config.json" not in archive.namelist() or archive.getinfo("config.json").file_size > 65536:
            raise ValueError(error)
        config = json.loads(archive.read("config.json").decode("utf-8-sig"))
        if not isinstance(config, dict) or config.get("Author") != "GrickVoiceHentai":
            raise ValueError(error)
        if config.get("GameExeName") != "PUKEY_GODDESS_SHOT_TRICK-Win64-Shipping.exe":
            raise ValueError(error)
        if PureWindowsPath(str(config.get("TargetRelativePath"))) != PureWindowsPath(DEST):
            raise ValueError(error)
        for ext in sorted(EXTENSIONS):
            name = "PukeyGoddessGrickVoiceRU_P" + ext
            entry = "VoiceFiles/" + name
            if archive.namelist().count(entry) != 1:
                raise ValueError(f"В {path.name} ожидается один файл {entry}.")
            with archive.open(entry) as stream:
                add(name, archive.getinfo(entry).file_size, stream)


def stage_mods(directory, destination):
    names = set()
    clips = []
    packages = {}

    def add(name, size, stream):
        filename = PureWindowsPath(name)
        if filename.name != name or filename.is_reserved() or any(ch in name for ch in '<>:"/\\|?*'):
            raise ValueError(f"Недопустимое имя файла мода — {name!r}.")
        stem = filename.stem.casefold()
        if stem in RESERVED:
            raise ValueError(f"{name} совпадает с именем основного файла игры.")
        if name.casefold() in names:
            raise ValueError(f"Два файла с именем {name}. Оставь одну копию мода.")
        if size == 0:
            raise ValueError(f"Файл {name} пуст.")
        if size > shutil.disk_usage(destination).free:
            raise ValueError(f"Не хватает места для {name}.")
        names.add(name.casefold())
        packages.setdefault(stem, set()).add(filename.suffix.lower())
        with (destination / name).open("xb") as target:
            shutil.copyfileobj(stream, target, CHUNK)
        print(f"  {name}  ({size / CHUNK:.2f} МиБ)")

    for path in sorted(directory.rglob("*")):
        if not path.is_file() or path.name.startswith(".") or "__MACOSX" in path.parts:
            continue
        ext = path.suffix.lower()
        if ext == ".off":
            continue
        if ext == ".mp4":
            clips.append(path)
        elif ext == ".exe" and path.name.upper().startswith(("[GVH]", "GVH_")):
            read_gvh(path, add)
        elif ext in EXTENSIONS:
            with path.open("rb") as stream:
                add(path.name, path.stat().st_size, stream)
        elif ext == ".zip":
            with zipfile.ZipFile(path) as archive:
                if cheat_menu.extract(archive, destination.parent / "Win64"):
                    continue
                before = len(names)
                for item in archive.infolist():
                    entry = PureWindowsPath(item.filename)
                    if item.is_dir() or entry.name.startswith(".") or "__MACOSX" in entry.parts:
                        continue
                    if entry.suffix.lower() in EXTENSIONS:
                        with archive.open(item) as stream:
                            add(entry.name, item.file_size, stream)
                if len(names) == before:
                    if any(name.lower().endswith(".mp4") for name in archive.namelist()):
                        raise ValueError(f"В {path.name} есть видео. Извлеки нужные MP4 в папку mods.")
                    raise ValueError(f"Формат мода в {path.name} не поддерживается. См. docs/BUILD.md.")
        elif ext == ".dll" and path.name.casefold() in {"dwmapi.dll", "ue4ss.dll"}:
            raise ValueError("Для чит-панели положи в mods исходный ZIP целиком. Не распаковывай его.")
        elif path.name != "README.md":
            print(f"  Пропускаю {path.name}. Поддерживаются PAK, UCAS, UTOC, ZIP, MP4 и установщик [GVH].")

    voices = VOICE_PACKS.keys() & packages.keys()
    if len(voices) > 1:
        raise ValueError("GVH и XEN меняют одни и те же реплики. Оставь только одну озвучку в mods.")
    for stem in voices:
        if packages[stem] != EXTENSIONS:
            raise ValueError(f"Для озвучки {VOICE_PACKS[stem]} нужны все три файла .pak, .ucas и .utoc.")
        print(f"  Русская озвучка — {VOICE_PACKS[stem]}.")
    for stem, types in packages.items():
        if (".ucas" in types) != (".utoc" in types):
            raise ValueError(f"Неполный мод {stem}. Нужна пара .ucas и .utoc с одинаковым именем.")
    if clips and MOVIE_PATCH.casefold() in names:
        raise ValueError(f"Убери готовый {MOVIE_PATCH} или отдельные MP4. Выбери один вариант.")
    return clips


def prepare_clips(game, clips, mods):
    if clips:
        from tools.movie_mod import make_movie_mod

        print(f"Упаковываю замены MP4 в {MOVIE_PATCH}. Роликов — {len(clips)}.")
        make_movie_mod(game, clips, mods / MOVIE_PATCH)


def extra_entries(mods):
    # Оболочка читает отдельный блок Win64 в начале архива при обновлении установленной игры.
    yield from cheat_menu.entries(mods.parent / "Win64")
    for path in sorted(mods.iterdir()):
        yield path, DEST + path.name


def repack_game(game, mods, output, version):
    occupied = {name.casefold() for name in game.namelist()}
    # Сначала записываем моды. Последние обязательные файлы игры подтверждают завершение распаковки.
    with zipfile.ZipFile(output, "w", allowZip64=False) as target:
        for path, name in extra_entries(mods):
            if name.casefold() in occupied:
                raise ValueError(f"В игре уже есть файл {name}.")
            occupied.add(name.casefold())
            target.write(path, name)
        for entry in game.infolist():
            if entry.filename == cheat_menu.WIN64 + "version.dll":
                target.writestr(entry.filename, version)
                continue
            with game.open(entry) as src, target.open(entry.filename, "w") as dst:
                shutil.copyfileobj(src, dst, CHUNK)
