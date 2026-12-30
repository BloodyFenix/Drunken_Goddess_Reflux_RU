"""Подмена роликов в отдельном пакете Unreal Engine 5 для русской сборки."""

import hashlib
import io
import struct
import zipfile
from pathlib import Path


_PAK = "PUKEY_GODDESS_SHOT_TRICK/Content/Paks/PUKEY_GODDESS_SHOT_TRICK-Windows.pak"
_MOUNT = b"../../../\0"
_DESCRIPTOR = struct.Struct("<IQQ20s")
_FOOTER = struct.Struct("<16sBIIQQ20s160s")


def _uint(stream):
    return struct.unpack("<I", stream.read(4))[0]


def _string(stream):
    size = _uint(stream)
    data = stream.read(size)
    if len(data) != size:
        raise ValueError("Повреждён путь в индексе игры.")
    return data.removesuffix(b"\0").decode("utf-8")


def _encode(text):
    data = text.encode("utf-8") + b"\0"
    return struct.pack("<I", len(data)) + data


def _catalog(game):
    # В сборке 5.0.3 все индексы помещаются в последний мегабайт пакета.
    entry = game.getinfo(_PAK)
    start = max(0, entry.file_size - 1024 * 1024)
    with game.open(entry) as pak:
        pak.seek(start)
        tail = pak.read()
    footer = tail[-_FOOTER.size:]
    _, encrypted, magic, version, offset, length, digest, _ = _FOOTER.unpack(footer)
    if encrypted or magic != 0x5A6F12E1 or version != 12:
        raise ValueError("Для замены видео нужен открытый пакет игры версии 12.")

    def index(pos, size, expected):
        begin = pos - start
        data = tail[begin:begin + size]
        if begin < 0 or len(data) != size or hashlib.sha1(data).digest() != expected:
            raise ValueError("Не удалось проверить индекс основного игрового пакета.")
        return io.BytesIO(data)

    main = index(offset, length, digest)
    if _string(main) != "../../../":
        raise ValueError("Неизвестный корневой каталог пакета.")
    count = _uint(main)
    seed = main.read(8)
    indexes = []
    for _ in range(2):
        exists, pos, size, expected = _DESCRIPTOR.unpack(main.read(_DESCRIPTOR.size))
        if not exists:
            raise ValueError("В основном пакете отсутствует индекс путей.")
        indexes.append(index(pos, size, expected))
    hashes, folders = indexes
    if _uint(hashes) != count:
        raise ValueError("Число записей в индексах игры не совпадает.")
    # Имена и корень пакета сохраняются. Ключи путей остаются прежними.
    paths = {ptr: key for key, ptr in struct.iter_unpack("<8sI", hashes.read(count * 12))}
    result = {}
    for _ in range(_uint(folders)):
        folder = _string(folders)
        for _ in range(_uint(folders)):
            name = _string(folders)
            ptr = _uint(folders)
            key = name.casefold()
            if key.endswith(".mp4"):
                if key in result or ptr not in paths:
                    raise ValueError(f"Неоднозначный путь к ролику {name} в игре.")
                result[key] = (folder, name, paths[ptr])
    return footer, seed, result


def _directories(folders):
    data = bytearray(struct.pack("<I", len(folders)))
    for folder, entries in folders.items():
        data += _encode(folder) + struct.pack("<I", len(entries))
        for name, ptr in entries:
            data += _encode(name) + struct.pack("<I", ptr)
    return data


def _write_index(dst, footer, seed, records, hashes, folders):
    directory = _directories(folders)
    hashes += directory
    prefix = struct.pack("<I", len(_MOUNT)) + _MOUNT + struct.pack("<I", len(records) // 12) + seed
    end = struct.pack("<I", len(records)) + records + bytes(4)
    offset = dst.tell()
    pos = offset + len(prefix) + 2 * _DESCRIPTOR.size + len(end)
    for data in (hashes, directory):
        prefix += _DESCRIPTOR.pack(1, pos, len(data), hashlib.sha1(data).digest())
        pos += len(data)
    main = prefix + end
    dst.write(main)
    dst.write(hashes)
    dst.write(directory)
    dst.write(footer[:25] + struct.pack("<QQ", offset, len(main)) + hashlib.sha1(main).digest() + footer[61:])


def make_movie_mod(game: zipfile.ZipFile, clips: list[Path], output: Path) -> None:
    """Записать только выбранные ролики. Исходная игра остаётся без изменений."""
    if not clips:
        raise ValueError("Не выбраны ролики для замены.")
    footer, seed, catalog = _catalog(game)
    selected = {}
    for clip in clips:
        key = clip.name.casefold()
        if key not in catalog:
            raise ValueError(f"Ролик {clip.name} отсутствует в игре. Сохраните исходное имя файла.")
        if key in selected:
            raise ValueError(f"Ролик {clip.name} указан дважды.")
        selected[key] = clip

    folders = {"/": []}
    records = bytearray()
    hashes = bytearray(struct.pack("<I", len(selected)))
    with output.open("xb") as dst:
        for key, clip in sorted(selected.items()):
            folder, name, path_hash = catalog[key]
            parent = ""
            for part in folder.rstrip("/").split("/"):
                parent += part + "/"
                folders.setdefault(parent, [])
            folders[folder].append((name, len(records)))
            hashes += path_hash + struct.pack("<I", len(records))
            dst.write(bytes(-dst.tell() % 2048))
            start = dst.tell()
            dst.write(bytes(53))
            digest = hashlib.sha1()
            with clip.open("rb") as src:
                while chunk := src.read(1024 * 1024):
                    digest.update(chunk)
                    dst.write(chunk)
            end = dst.tell()
            size = end - start - 53
            if not size or end >= 2**32:
                raise ValueError(f"Проверьте размер ролика {name}. Пакет должен быть меньше 4 ГиБ.")
            # Без сжатия, три 32-битных поля. Размер в индексе хранится один раз.
            records += struct.pack("<III", 0xE0000000, start, size)
            dst.seek(start)
            dst.write(struct.pack("<QQQI20s5x", 0, size, size, 0, digest.digest()))
            dst.seek(end)
        _write_index(dst, footer, seed, records, hashes, folders)
