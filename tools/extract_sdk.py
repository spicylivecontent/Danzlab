#!/usr/bin/env python3
"""Extract only the documented AAR from Lovense's official SDK zip."""
from pathlib import Path
import sys, zipfile, shutil
root=Path(__file__).resolve().parents[1]
with zipfile.ZipFile(sys.argv[1]) as archive:
    entries=[info for info in archive.infolist() if not info.is_dir() and info.filename.lower().endswith(".aar") and not info.filename.startswith("__MACOSX/")]
    exact=[item for item in entries if Path(item.filename).name.lower()=="lovense.aar"]
    candidates=exact or [item for item in entries if "lovense" in Path(item.filename).name.lower()]
    if len(candidates)!=1:
        sys.exit(f"Expected one official Lovense AAR; got {[info.filename for info in entries]}")
    path=root/"app/libs/lovense.aar"
    path.parent.mkdir(parents=True,exist_ok=True)
    with archive.open(candidates[0]) as src, path.open("wb") as dst:
        shutil.copyfileobj(src,dst)
with zipfile.ZipFile(path) as aar:
    if "classes.jar" not in aar.namelist():
        sys.exit("AAR is missing classes.jar")
print(f"Official Lovense AAR extracted ({path.stat().st_size} bytes)")
