"""parones.py lentos.txt MS [NIVELES]: qué hacía el juego en cada parón de más de MS milésimas"""
import re
import sys

umbral = float(sys.argv[2])
niveles = int(sys.argv[3]) if len(sys.argv) > 3 else 14
for bloque in re.split(r"(?m)^(?==== )", open(sys.argv[1]).read()):
    m = re.match(r"=== \S+ tic \d+ trabajo [\d.]+ periodo ([\d.]+)", bloque)
    if not m or float(m[1]) <= umbral:
        continue
    print(bloque.split("\n")[0])
    for pila in re.split(r"(?m)^  (?=\d+/\d+$)", bloque)[1:3]:
        cuantas, _, resto = pila.partition("\n")
        pasos = [x.strip().replace("net.minecraft.", "") for x in resto.split("\n") if x.strip()]
        pasos = [x for x in pasos if not re.match(r"java|jdk|util\.thread|server\.MinecraftServer|server\.dedicated", x)]
        print("  ", cuantas, " < ".join(pasos[:niveles]))
