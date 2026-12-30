#!/usr/bin/env python3
"""fortaleza.nbt -> fortaleza.json {size, palette:[{id,properties}], blocks:[[x,y,z,i]]}"""
import gzip, json, sys
sys.path.insert(0, "/work/tmp")
from mapa import nbt
o = nbt(gzip.decompress(open("/work/jefe2/fortaleza.nbt", "rb").read()))
print(list(o), o["size"], len(o["palette"]), len(o["blocks"]), len(o.get("entities", [])))
pal = [{"id": p.get("Name") or p.get("id"), **({"properties": p.get("Properties") or p.get("properties")} if (p.get("Properties") or p.get("properties")) else {})} for p in o["palette"]]
bl = [[*map(int, b["pos"]), int(b["state"])] for b in o["blocks"]]
json.dump({"size": [int(v) for v in o["size"]], "palette": pal, "blocks": bl}, open("/work/jefe2/fortaleza.json", "w"))
from collections import Counter
c = Counter(pal[b[3]]["id"] for b in bl)
print(c.most_common(60))
print(sum("nbt" in b for b in o["blocks"]))
