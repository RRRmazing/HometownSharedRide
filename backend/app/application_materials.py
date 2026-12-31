"""Private driver-application materials: reference-photo checks and demo placeholders."""
import struct
import zlib

PHOTO_KINDS = ("id_card", "driving_license", "vehicle_license", "vehicle")
PHOTO_LABELS = {
    "id_card": "身份证",
    "driving_license": "驾驶证",
    "vehicle_license": "行驶证",
    "vehicle": "车辆照片",
}
PNG_SIGNATURE = b"\x89PNG\r\n\x1a\n"
JPEG_SIGNATURE = b"\xff\xd8"


def valid_photo(data: bytes) -> bool:
    return 16 <= len(data) <= 1_000_000 and (data.startswith(JPEG_SIGNATURE) or data.startswith(PNG_SIGNATURE))


def _png_chunk(tag: bytes, data: bytes) -> bytes:
    return struct.pack(">I", len(data)) + tag + data + struct.pack(">I", zlib.crc32(tag + data) & 0xFFFFFFFF)


def demo_photo_png(kind: str) -> bytes:
    """Small synthetic placeholder for seeded demo applications (not a real document)."""
    width, height = 240, 150
    backgrounds = {
        "id_card": (214, 232, 244),
        "driving_license": (246, 228, 200),
        "vehicle_license": (214, 240, 222),
        "vehicle": (222, 232, 246),
    }
    background = backgrounds.get(kind, (230, 230, 230))
    white = (255, 255, 255)
    border = (160, 175, 190)
    line = (188, 202, 216)
    rows = []
    for y in range(height):
        row = bytearray([0])
        for x in range(width):
            color = background
            if kind == "vehicle":
                if 96 <= y < 132 and 52 <= x < 188:
                    color = (255, 255, 255)
                if 70 <= y < 96 and 84 <= x < 156:
                    color = (238, 245, 255)
                if 126 <= y < 146 and (66 <= x < 92 or 148 <= x < 174):
                    color = (96, 112, 136)
                if 104 <= y < 112 and (58 <= x < 80 or 160 <= x < 182):
                    color = (174, 214, 232)
            elif 14 <= x < width - 14 and 14 <= y < height - 14:
                if x in (18, 19, width - 20, width - 19) or y in (18, 19, height - 20, height - 19):
                    color = border
                else:
                    color = white
                    if y in (42, 43):
                        color = (150, 170, 195)
                    if kind == "id_card" and 30 <= x < 94 and 34 <= y < 112:
                        color = (178, 208, 232)
                    if kind == "id_card" and 112 <= x < 216 and y in (44, 45, 68, 69, 92, 93):
                        color = line
                    if kind in ("driving_license", "vehicle_license") and 30 <= x < 216 and y in (54, 55, 78, 79, 102, 103):
                        color = line
            row.extend(color)
        rows.append(bytes(row))
    raw = b"".join(rows)
    header = struct.pack(">IIBBBBB", width, height, 8, 2, 0, 0, 0)
    return PNG_SIGNATURE + _png_chunk(b"IHDR", header) + _png_chunk(b"IDAT", zlib.compress(raw, 9)) + _png_chunk(b"IEND", b"")
