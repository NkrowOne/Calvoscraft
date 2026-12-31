#!/usr/bin/env python3
"""Las pausas de Java en un registro de memoria (-Xlog:gc*=info:file=X.log:uptime). pausas.py DESDE_SEGUNDO X.log..."""
import re
import sys

for f in sys.argv[2:]:
    pausas, fin = [], 0
    for linea in open(f):
        m = re.match(r"\[([\d.]+)s\].*GC\(\d+\) Pause .* ([\d.]+)ms$", linea.strip())
        if m:
            fin = max(fin, float(m[1]))
            if float(m[1]) > float(sys.argv[1]):
                pausas.append(float(m[2]))
    pausas.sort()
    if pausas:
        print(f"{f}: {len(pausas)} en {fin - float(sys.argv[1]):.0f} s; suma {sum(pausas):.0f} ms, mediana {pausas[len(pausas) // 2]:.1f}, máxima {pausas[-1]:.1f}; de más de 16 ms, {sum(p > 16.6 for p in pausas)}")
