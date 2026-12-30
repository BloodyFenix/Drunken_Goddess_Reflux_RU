"""Подготовить четыре заставки из пяти роликов исходного APK 5.0.3."""

import hashlib
import struct
import subprocess
import tempfile
import zipfile
from pathlib import Path

from tools.movie_mod import _PAK


# Для открытого PAK версии 5.0.3 указаны смещения заголовков несжатых роликов.
# Проверяем сами ролики до передачи в FFmpeg.
_HEADER = struct.Struct("<QQQI20s5s")
_CLIPS = (
    ("Event/T_PRERENDER_TITLE.mp4", 151083008, 3344485,
     "779cd44b41ca62ec63381e3955d6cfa5fc73f383bae8bc637a38bd6cfac630fc"),
    ("Fam/T_FAM_RESULT_A_TYPEA_02.mp4", 280666112, 657395,
     "5a88cc69cd871a0362537ef8ecbe5fbae70b7d4b737c588456b55e84c00b92bd"),
    ("Fam/T_FAM_RESULT_A_TYPEB_02.mp4", 281325568, 662842,
     "41645e1d015a57ddbe405441c05576ec45f5d50e19712c5af463f6419cc2b8ce"),
    ("Fam/T_FAM_STANDBY_A_TYPEB.mp4", 284280832, 969718,
     "44ea0ca393b451ae0cc982f2d0420a8c4f545d6396858628ebbce03df7acbf39"),
    ("Fam/T_FAM_STANDBY_A_TYPEB_02.mp4", 285251584, 616555,
     "a1ed7ff216484ef40310b819bd916663a215ec0c124a29127e521f353183631a"),
)
_SCENES = (
    ("dgr-loading-01.webp", "RESULT_A_TYPEA_02", 13, 8),
    ("dgr-loading-02.webp", "RESULT_A_TYPEB_02", 13, 8),
    ("dgr-loading-03.webp", "STANDBY_A_TYPEB_02", 12, 8),
    ("dgr-loading.webp", "STANDBY_A_TYPEB", 24, 4),
)


def _extract(game: zipfile.ZipFile, target: Path) -> None:
    with game.open(_PAK) as pak:
        for name, offset, size, expected in _CLIPS:
            pak.seek(offset)
            header = pak.read(_HEADER.size)
            if len(header) != _HEADER.size or _HEADER.unpack(header)[1:4] != (size, size, 0):
                raise ValueError(f"В пакете не найден исходный ролик {name}. Проверьте версию APK.")
            data = pak.read(size)
            if hashlib.sha256(data).hexdigest() != expected:
                raise ValueError(f"Контрольная сумма ролика {name} не совпадает с версией 5.0.3.")
            path = target / name
            path.parent.mkdir(parents=True, exist_ok=True)
            path.write_bytes(data)


def _render(root, ffmpeg, name, clip, frames, repeats):
    # Четыре секунды фона должны вместить целое число повторов анимации.
    total = frames * repeats
    timing = "setpts=N/(24*TB)"
    if total != 96:
        timing = f"settb=expr=1/24000,setpts=N*96000/{total},tpad=stop=2:stop_mode=clone,fps=24"
    filters = (
        "[0:v]setpts=N/(28.25*TB),fps=24,scale=1440:810,crop=1440:648:0:66,"
        "gblur=sigma=3.0,eq=brightness=-0.018:saturation=1.20,tpad=stop=2:stop_mode=clone[bg];"
        "[1:v]format=yuva444p,chromakey=0x00ff00:0.14:0.11,format=rgba,despill=type=green:mix=0.5,"
        f"scale=1152:648,loop=loop={repeats - 1}:size={frames}:start=0,{timing}[fg];"
        "[bg][fg]overlay=x=(W-w)/2:y=0:format=yuv420[scene]"
    )
    subprocess.run([
        ffmpeg, "-nostdin", "-loglevel", "error", "-i", root / "Event/T_PRERENDER_TITLE.mp4",
        "-i", root / f"Fam/T_FAM_{clip}.mp4", "-filter_complex", filters, "-map", "[scene]",
        "-an", "-frames:v", "96", "-c:v", "libwebp", "-quality", "87", "-loop", "0", root / name,
    ], check=True)
    return (root / name).read_bytes()


def prepare(game: zipfile.ZipFile, work: Path, ffmpeg: str) -> dict[str, bytes]:
    """Вернуть имена и содержимое заставок. Промежуточные ролики удалить при выходе."""
    with tempfile.TemporaryDirectory(prefix="loading-", dir=work) as temporary:
        root = Path(temporary).resolve()
        _extract(game, root)
        files = {}
        for name, clip, frames, repeats in _SCENES:
            print(f"Готовлю заставку {name}.")
            data = _render(root, ffmpeg, name, clip, frames, repeats)
            if len(data) < 30 or data[8:16] != b"WEBPVP8X" or not data[20] & 2:
                raise ValueError(f"FFmpeg не создал анимацию WebP для {name}.")
            files[name] = data
        return files
