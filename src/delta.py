"""Package changes and references to the installed class files."""
import hashlib
import struct
import sys
import zipfile
from pathlib import Path


def delta(original, patched):
    size = 16
    offsets = {}
    for pos in range(len(original) - size + 1):
        offsets.setdefault(original[pos:pos + size], pos)
    yield hashlib.sha256(original).digest()
    start = pos = 0
    while pos <= len(patched) - size:
        offset = offsets.get(patched[pos:pos + size])
        if offset is None:
            pos += 1
            continue
        if pos > start:
            yield struct.pack(">i", start - pos)
            yield patched[start:pos]
        length = size
        while (pos + length < len(patched) and offset + length < len(original)
               and patched[pos + length] == original[offset + length]):
            length += 1
        yield struct.pack(">ii", length, offset)
        pos += length
        start = pos
    if start < len(patched):
        yield struct.pack(">i", start - len(patched))
        yield patched[start:]
    yield struct.pack(">i", 0)
    yield hashlib.sha256(patched).digest()


game, transformed, output = map(Path, sys.argv[1:])
output.mkdir(parents=True, exist_ok=True)
with zipfile.ZipFile(game / "asplit-A.zip") as a, zipfile.ZipFile(game / "asplit-B.zip") as b:
    for file in transformed.iterdir():
        name = "com/zarkonnen/airships/" + file.name + ".class"
        original = (a if name in a.namelist() else b).read(name)
        (output / file.name).write_bytes(b"".join(delta(original, file.read_bytes())))
