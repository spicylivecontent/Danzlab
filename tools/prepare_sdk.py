#!/usr/bin/env python3
"""Resolve import names from the supplied official SDK archive.
Never downloads or executes the archive. Run after obtaining it from Lovense."""
from pathlib import Path
import sys, zipfile, io
root=Path(__file__).resolve().parents[1]
aar=root/"app/libs/lovense.aar"
if not aar.is_file():
    sys.exit("Place the official lovense.aar in app/libs/ first.")
names=["Lovense","LovenseToy","LovenseError","OnSearchToyListener","OnConnectListener","CommandType"]
with zipfile.ZipFile(aar) as z:
    with zipfile.ZipFile(io.BytesIO(z.read("classes.jar"))) as classes:
        paths=classes.namelist()
imports=[]
for name in names:
    matches=[p[:-6].replace("/",".") for p in paths if p.endswith("/"+name+".class")]
    if len(matches)!=1:
        sys.exit(f"Cannot resolve {name} uniquely: {matches}. Check the official SDK demo.")
    imports.append("import "+matches[0]+";")
source=(root/"tools/SdkBluetooth.java.template").read_text()
destination=root/"app/src/sdk/java/se/danslab/SdkBluetooth.java"
destination.parent.mkdir(parents=True,exist_ok=True)
destination.write_text(source.replace("@SDK_IMPORTS@","\n".join(imports)))
print(destination)
