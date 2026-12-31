#!/usr/bin/env python3
"""Lo que se le manda a la gráfica en cada fotograma, contado por gl.c. cuentagl.py SEGUNDOS VECES"""
import struct
import sys
import time


def leer():
    return struct.unpack("8q", open("/tmp/w/gl.cnt", "rb").read(64))


antes, cada = leer(), float(sys.argv[1])
for _ in range(int(sys.argv[2])):
    time.sleep(cada)
    ahora = leer()
    dibujos, multi, subidas, bytes_, cambios, fotogramas, indices, trozos = (b - a for a, b in zip(antes, ahora))
    antes, n = ahora, max(fotogramas, 1)
    print(f"{fotogramas / cada:6.0f} FPS; órdenes sueltas {dibujos / n:.1f}, múltiples {multi / n:.1f} ({trozos / n:.0f} trozos); {indices / n / 3000:.1f} mil triángulos; {bytes_ / n / 1024:.0f} KB subidos en {subidas / n:.1f} veces; {cambios / n:.1f} cambios de textura o programa", flush=True)
