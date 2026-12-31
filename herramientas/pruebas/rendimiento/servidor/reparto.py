"""reparto.py pilas.txt Clase.metodo...: en qué se va el tiempo de cada método (parte del total del hilo)"""
import collections
import sys

cuentas = {m: collections.Counter() for m in sys.argv[2:]}
total = 0
for linea in open(sys.argv[1]):
    pila = linea.rstrip(";\n").split(";")
    total += 1
    for metodo, cuenta in cuentas.items():
        for i, paso in enumerate(pila):
            if paso.endswith(metodo):
                cuenta[pila[i - 1] if i else "propio"] += 1
                break
for metodo, cuenta in cuentas.items():
    print(f"== {metodo} {100 * sum(cuenta.values()) / total:.1f} %")
    for hijo, n in cuenta.most_common(12):
        print(f"   {100 * n / total:5.1f} % {hijo[-110:]}")
