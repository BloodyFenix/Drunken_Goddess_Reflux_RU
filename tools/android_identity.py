"""Отдельный пакет Android для русской сборки Ludashi 5.0.3."""

import hashlib
import struct


BASE_ID = "com.drunkengoddess.reflux"
APP_ID = BASE_ID + ".ru"
LABEL = "Drunken Goddess Reflux RU"
MANIFEST = "AndroidManifest.xml"
RESOURCES = "resources.arsc"
SUFFIXES = (
    "",
    ".DYNAMIC_RECEIVER_NOT_EXPORTED_PERMISSION",
    ".tileprovider",
    ".core.WinlatorFilesProvider",
    ".androidx-startup",
)


def _manifest(data):
    # Меняем строки, сохраняя их индексы. Один индекс разрешения использован в двух узлах.
    kind, offset, total = struct.unpack_from("<HHI", data)
    if (kind, offset, total) != (3, 8, len(data)):
        raise ValueError("Неизвестный формат манифеста.")
    kind, header, size, count, styles, flags, start, style_offset = struct.unpack_from("<HH6I", data, offset)
    if (kind, header, styles, flags, style_offset) != (1, 28, 0, 0, 0) or start != header + 4 * count:
        raise ValueError("Ожидалась таблица строк UTF-16 из APK Ludashi 5.0.3.")

    replacements = {BASE_ID + suffix: APP_ID + suffix for suffix in SUFFIXES}
    replacements["Drunken Goddess Reflux"] = LABEL
    pool = bytearray(data[offset:offset + start])
    for index in range(count):
        pointer = header + 4 * index
        pos = offset + start + struct.unpack_from("<I", data, offset + pointer)[0]
        length = struct.unpack_from("<H", data, pos)[0]
        if length >= 0x8000 or pos + 4 + length * 2 > offset + size:
            raise ValueError("Повреждена строка манифеста.")
        old = data[pos + 2:pos + 2 + length * 2].decode("utf-16le")
        value = replacements.pop(old, old).encode("utf-16le")
        struct.pack_into("<I", pool, pointer, len(pool) - start)
        pool.extend(struct.pack("<H", len(value) // 2) + value + b"\0\0")
    if replacements:
        raise ValueError(f"В манифесте не найдены строки {sorted(replacements)}.")
    pool.extend(bytes(-len(pool) % 4))
    struct.pack_into("<I", pool, 4, len(pool))
    result = bytearray(data[:offset]) + pool + data[offset + size:]
    struct.pack_into("<I", result, 4, len(result))
    return bytes(result)


def _resources(data):
    # Поле имени пакета имеет фиксированную длину 128 символов UTF-16.
    name = BASE_ID.encode("utf-16le").ljust(256, b"\0")
    pos = data.find(name)
    if data.count(name) != 1 or pos < 12:
        raise ValueError("Не найден однозначный заголовок пакета ресурсов.")
    kind, header, length, package = struct.unpack_from("<HHII", data, pos - 12)
    if (kind, header, package) != (0x0200, 288, 0x7F) or pos - 12 + length != len(data):
        raise ValueError("Изменилась структура пакета ресурсов.")
    return data[:pos] + APP_ID.encode("utf-16le").ljust(256, b"\0") + data[pos + 256:]


def replacements(apk):
    """Подготовить манифест и таблицу ресурсов из проверенной исходной версии."""
    manifest = apk.read(MANIFEST)
    resources = apk.read(RESOURCES)
    if hashlib.sha256(manifest).hexdigest() != "28b2d5d5740c468dea2ba42210d62eaed2ca1a01ae448ff4f43013ccee05bdea":
        raise ValueError("Манифест не соответствует версии 5.0.3.")
    if hashlib.sha256(resources).hexdigest() != "b6f248d30ea1d1059b64097e256804362b381f58241590e8080abb1bd6d6ad14":
        raise ValueError("Таблица ресурсов не соответствует версии 5.0.3.")
    return {MANIFEST: _manifest(manifest), RESOURCES: _resources(resources)}


def verify(apk):
    """Проверить идентификаторы приложения, его разрешения и всех трёх поставщиков данных."""
    manifest = apk.read(MANIFEST)
    for value in (LABEL, *(APP_ID + suffix for suffix in SUFFIXES)):
        if manifest.count((value + "\0").encode("utf-16le")) != 1:
            raise ValueError(f"Не найдено уникальное имя {value} в манифесте.")
    if apk.read(RESOURCES).count(APP_ID.encode("utf-16le").ljust(256, b"\0")) != 1:
        raise ValueError("Пакет ресурсов не совпадает с пакетом приложения.")
    for name in apk.namelist():
        if name.startswith("classes") and name.endswith(".dex"):
            data = apk.read(name)
            if b"DgrUpdateChecker" in data or b"Haicu256" in data:
                raise ValueError(f"В {name} осталась проверка обновлений исходного проекта.")
