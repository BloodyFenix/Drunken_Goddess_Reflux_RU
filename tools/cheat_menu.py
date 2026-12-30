"""Установка русской чит-панели из комплекта Fam’s Love без сюжетного дополнения."""

import hashlib
import json
import shutil
import zipfile
from pathlib import Path

from localization.cheat_menu import pack as locale


WIN64 = "PUKEY_GODDESS_SHOT_TRICK/Binaries/Win64/"
PROFILE = "assets/dgr-controls-579.icp"
# В комплект входят исполняемые файлы. Поддерживаем только проверенный состав архива.
ARCHIVE_HASH = locale.EXPECTED
# Сохраняем путь, который оболочка использует для обновления русской панели.
UI_ASSETS = "assets/fams-ru/"
MOD_LIST = "ue4ss/Mods/mods.txt"
STORY_DIR = "ue4ss/Mods/PukeyStoryPatch/"


def without_story(data):
    # Оставляем порядок загрузки, комментарии и переводы строк исходного списка.
    lines = data.splitlines(keepends=True)
    result = [line for line in lines if line.partition(b":")[0].strip() != b"PukeyStoryPatch"]
    if len(result) != len(lines) - 1:
        raise ValueError("В списке модов ожидалась одна запись PukeyStoryPatch.")
    return b"".join(result)


def extract(archive, destination):
    names = {name.replace("\\", "/").casefold() for name in archive.namelist()}
    if "dwmapi.dll" not in names and "ue4ss/ue4ss.dll" not in names:
        return False
    with Path(archive.filename).open("rb") as stream:
        checksum = hashlib.sha256()
        while chunk := stream.read(1024 * 1024):
            checksum.update(chunk)
    if checksum.hexdigest() != ARCHIVE_HASH:
        raise ValueError("Этот ZIP содержит другой комплект DLL. Сборщик поддерживает версию Fam's Love 301201.")
    if destination.exists():
        raise ValueError("В mods есть две копии загрузчика UE4SS. Оставь один архив с чит-панелью.")
    replacements = {
        locale.MENU: locale.translated_menu(archive).encode("utf-8"),
        MOD_LIST: without_story(archive.read(MOD_LIST)),
    }
    destination.mkdir()
    print("  Добавляю UE4SS, PukeyModFramework и PukeyCheatMenu без сюжетного дополнения.")
    for info in archive.infolist():
        name = info.filename
        if name == "README_INSTALL.txt" or name.startswith(STORY_DIR):
            continue
        if name != "dwmapi.dll" and not name.startswith("ue4ss/"):
            raise ValueError(f"Неизвестный путь в ZIP Fam's Love — {name}.")
        out = destination / name
        if not out.resolve().is_relative_to(destination.resolve()):
            raise ValueError(f"Недопустимый путь в ZIP Fam's Love — {name}.")
        if info.is_dir():
            out.mkdir(parents=True, exist_ok=True)
            continue
        out.parent.mkdir(parents=True, exist_ok=True)
        if name in replacements:
            out.write_bytes(replacements[name])
            continue
        with archive.open(info) as src, out.open("xb") as dst:
            shutil.copyfileobj(src, dst, 1024 * 1024)
    return True


def add_update_assets(target, game_data):
    # Установленная игра пропускает полную распаковку. Сохраняем перевод меню отдельно.
    with zipfile.ZipFile(game_data) as game:
        total = 0
        for item in game.infolist():
            if item.filename.startswith(WIN64 + "ue4ss/") or item.filename == WIN64 + "dwmapi.dll":
                total += item.file_size
            else:
                break
        target.writestr(UI_ASSETS + "size.txt", str(total).encode("ascii"))
        target.writestr(UI_ASSETS + locale.MENU, game.read(WIN64 + locale.MENU), compress_type=zipfile.ZIP_DEFLATED)


def verify_translation(apk, game, directory):
    total = sum(path.stat().st_size for path in directory.rglob("*") if path.is_file())
    if int(apk.read(UI_ASSETS + "size.txt")) != total:
        raise ValueError("Размер файлов UE4SS в APK не совпал с расчётом.")
    assets = {k.removeprefix(UI_ASSETS) for k in apk.namelist() if k.startswith(UI_ASSETS)}
    menu = (directory / locale.MENU).read_bytes()
    if assets != {"size.txt", locale.MENU} or apk.read(UI_ASSETS + locale.MENU) != menu:
        raise ValueError("В APK неверный состав файлов обновления чит-панели.")
    if any(name.startswith(WIN64 + STORY_DIR) for name in game.namelist()):
        raise ValueError("В игровом архиве осталось сюжетное дополнение.")
    mods = game.read(WIN64 + MOD_LIST)
    required = {b"PukeyCheatMenu : 1", b"PukeyModFramework : 1"}
    if not required.issubset(mods.splitlines()) or b"PukeyStoryPatch" in mods:
        raise ValueError("Проверь список активных модов UE4SS.")


def entries(directory):
    if not directory.is_dir():
        return
    # При обновлении оболочка читает этот блок в начале ZIP. Загрузчик записываем последним.
    for path in sorted((directory / "ue4ss").rglob("*")):
        name = WIN64 + path.relative_to(directory).as_posix()
        if path.is_dir():
            name += "/"
        yield path, name
    yield directory / "dwmapi.dll", WIN64 + "dwmapi.dll"


def controls(profile_data):
    profile = json.loads(profile_data)
    profile["id"] = 579
    profile["name"] = "Drunken Goddess · Чит-панель"
    # Верхние кнопки рисует DgrControlsToggle. В профиле остаются стик и E.
    return json.dumps(profile, separators=(",", ":"), ensure_ascii=False).encode("utf-8")
