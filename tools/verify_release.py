"""Reject runnable native payloads and scripts, even inside dependency jars."""
from pathlib import Path
from zipfile import ZipFile
from io import BytesIO
import sys
found=set()
def verify(z, depth=0):
    if depth > 3 or len(z.infolist()) > 10000:
        raise ValueError("unexpected archive structure")
    for klass in ("javazoom/jl/decoder/Decoder.class","org/jflac/FLACDecoder.class"):
        if klass in z.namelist(): found.add(klass)
    for item in z.infolist():
        name=item.filename.lower()
        if item.is_dir():
            continue
        if name.endswith((".exe",".bat",".cmd",".com",".msi",".dll",".so",".dylib",".ps1",".sh")):
            raise ValueError("unexpected executable or script: "+name)
        with z.open(item) as f:
            if f.read(4).startswith((b"MZ",b"\x7fELF")):
                raise ValueError("native executable payload: "+name)
        if name.endswith(".jar"):
            if item.file_size>16*1024*1024:
                raise ValueError("unexpected nested archive size")
            with ZipFile(BytesIO(z.read(item))) as nested: verify(nested,depth+1)
files=[p for p in Path(sys.argv[1]).glob("*.jar") if not p.name.endswith("-sources.jar")]
if len(files)!=1: raise ValueError("expected one release artifact")
with ZipFile(files[0]) as z: verify(z)
if len(found)!=2: raise ValueError("Missing Java codec libraries")
print("Verified:",files[0].name)
