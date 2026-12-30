"""Русский перевод чит-панели F1."""

import json
import re
from pathlib import Path

HERE = Path(__file__).resolve().parent
EXPECTED = "862f84990e8b779eac7c7f4bf1d7d6580253d035d4a1117aa142ff7a25c7523f"
MENU = "ue4ss/Mods/PukeyCheatMenu/Scripts/main.lua"


def replace_once(text, old, new):
    if text.count(old) != 1:
        raise ValueError(f"В моде изменилась строка {old!r}.")
    return text.replace(old, new)


def translate_menu(text, ru):
    english = text.split("    en = {", 1)[1].split("\n    },", 1)[0]
    original = dict(re.findall(r'^\s*(\w+)\s*=\s*"([^"]*)"', english, re.MULTILINE))
    if original.keys() != ru.keys():
        raise ValueError(f"Проверь ключи ru.json. Отличия — {sorted(original.keys() ^ ru.keys())}")
    strings = []
    for key, source in original.items():
        value = ru[key]
        if not isinstance(value, str) or not value.strip():
            raise ValueError(f"В ru.json нужна непустая строка {key}.")
        if re.findall(r"%[.\d]*[sdf%]", source) != re.findall(r"%[.\d]*[sdf%]", value):
            raise ValueError(f"Проверь текст и параметры подстановки в {key}.")
        strings.append(f"        {key} = {json.dumps(value, ensure_ascii=False)},")
    block = "local I18N = {\n    ru = {\n" + "\n".join(strings) + "\n    },"
    text = replace_once(text, "local I18N = {", block)
    text = replace_once(text, 'lang               = "zh"', 'lang               = "ru"')
    text = replace_once(text, "I18N[state.lang] or I18N.zh", "I18N[state.lang] or I18N.ru")
    line = '            { label = "English",     onClick = function() set_language("en") end },'
    choice = '''
            {
                label = "Русский",
                onClick = function()
                    set_language("ru")
                end,
            },'''
    text = replace_once(text, line, line + choice)
    line = '        if langRow[2] then langRow[2].setActive(state.lang == "en") end'
    active = '''
        if langRow[3] then
            langRow[3].setActive(state.lang == "ru")
        end'''
    return replace_once(text, line, line + active)


def translated_menu(archive):
    """Перевести чит-панель без чтения сценария и озвучки."""
    ru = json.loads((HERE / "ru.json").read_text(encoding="utf-8-sig"))
    if not isinstance(ru, dict):
        raise ValueError("В ru.json нужен словарь строк интерфейса.")
    menu = archive.read(MENU).decode("utf-8-sig").replace("\r\n", "\n")
    result = translate_menu(menu, ru)
    print(f"  Русская чит-панель — {len(ru)} строк меню.")
    return result
