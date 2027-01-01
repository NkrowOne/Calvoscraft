"""Los sonidos de la Megaloot, La Veta y La Caída. Los escribe generar_sonidos_suerte.py con los demás de las tragaperras.

Lo que dura cada uno sale de los tiempos de MaquinaMegaloot.java.
"""
import numpy as np

import generar_sonidos_suerte as s
from bedrock_maquinas import numeros


def redoble(dura, desde, hasta, cada=0.055):
    """Un redoble de timbales que crece y sube."""
    p, q = s.Pista(dura + 0.05), 0.0
    while q < dura - 0.03:
        k = q / dura
        p.pon(q, s.timbal(desde + (hasta - desde) * k, 0.25), 0.3 + 0.6 * k).pon(q, s.chasquido(0.03, 2500), 0.05 + 0.2 * k)
        q += cada
    return p


def fanfarria(notas, dura, acorde=None, monedas=0, platos=()):
    """Trompetas a dos voces con timbales. notas: (cuándo, nota, cuánto dura)."""
    p = s.Pista(dura)
    for q, n, d in notas:
        p.pon(q, s.trompa(n, d), 0.6).pon(q, s.trompa(n - 5 if (n - 60) % 12 in (0, 5, 7) else n - 4, d), 0.32).pon(q, s.timbal(36 + n % 12, 0.3), 0.4)
    if acorde:
        q, base, d = acorde
        for n in (-12, 0, 4, 7, 12, 16):
            p.pon(q, s.trompa(base + n, d), 0.32)
        p.pon(q, s.timbal(36, 0.5), 0.8)
    for q in platos:
        p.pon(q, s.plato(1.6), 0.28)
    for _ in range(monedas):
        p.pon(s.AZAR.uniform(0.2, dura - 0.6), s.tilin(s.AZAR.uniform(2300, 4300), 0.25), s.AZAR.uniform(0.06, 0.18))
    return p.sala(0.22).fin(cola=min(0.6, dura / 4))


def megaloot():
    para, tiembla = numeros("MaquinaMegaloot", "PARA", "TIEMBLA")
    p = s.Pista(0.7).pon(0, s.golpe(0.2, 110), 1).pon(0.02, s.ruido(0.12, 200, 1800) * np.linspace(1, 0, int(s.HZ * 0.12)) ** 2, 0.8).pon(0.12, s.tilin(1500, 0.2), 0.3)
    yield "mega_cierra", p.sala().fin()
    p = s.Pista(0.8).pon(0, s.golpe(), 0.8).pon(0.01, s.trompa(72, 0.3), 0.4).pon(0.01, s.campana(84, 0.6), 0.5).pon(0.05, s.campana(91, 0.5), 0.3)
    yield "mega_corona", p.sala(0.2).fin(cola=0.2)
    for i in range(4):
        yield f"mega_sube_{i + 1}", redoble((para[i + 1] - para[i]) / 20, 38 + 3 * i, 43 + 4 * i, 0.075 - 0.008 * i).sala().fin(cola=0.03)
    p = s.Pista(0.7).pon(0, s.golpe(), 0.8).pon(0.02, s.trompa(55, 0.16), 0.5).pon(0.2, s.trompa(51, 0.32), 0.5)
    yield "mega_falla", p.sala().fin(0.6)
    p = redoble(tiembla / 20, 36, 50, 0.045)
    for i in range(9):
        p.pon(i * tiembla / 180, s.tilin(1700 + 170 * i, 0.12), 0.18)
    yield "mega_tiembla", p.sala().fin(cola=0.03)
    p = s.Pista(1).pon(0, s.golpe(0.2, 150), 0.7)
    for i in range(9):
        p.pon(0.05 + i * 0.05, s.campana(79 + (0, 4, 7)[i % 3] + 12 * (i // 3), 0.3), 0.3)
    yield "mega_abre", p.pon(0.1, s.plato(0.8), 0.15).sala(0.25).fin(cola=0.3)
    yield "mega_premio_0", fanfarria([(0, 67, 0.12), (0.14, 72, 0.4)], 1, monedas=5)
    yield "mega_premio_1", fanfarria([(0, 67, 0.12), (0.14, 72, 0.12), (0.28, 76, 0.5)], 1.4, monedas=8)
    yield "mega_premio_2", fanfarria([(0, 67, 0.12), (0.14, 67, 0.12), (0.28, 72, 0.24), (0.56, 76, 0.24), (0.84, 79, 0.7)], 2.2, monedas=16, platos=(0.84,))
    subida = [(0, 67, 0.12), (0.14, 67, 0.12), (0.28, 67, 0.12), (0.42, 72, 0.4), (0.84, 67, 0.12), (0.98, 72, 0.12), (1.12, 76, 0.5)]
    yield "mega_premio_3", fanfarria(subida + [(1.7, 77, 0.2), (1.92, 76, 0.2), (2.14, 74, 0.2)], 4.2, (2.4, 72, 1.3), 40, (0.42, 2.4))
    yield "mega_premio_4", fanfarria(subida + [(q + 1.7, n + 5, d) for q, n, d in subida] + [(3.4, 84, 0.3), (3.75, 83, 0.2), (4, 81, 0.2), (4.25, 83, 0.3)], 7, (4.65, 72, 1.9), 90, (0.42, 2.12, 4.65))


def veta():
    def piedras(cuantas, dura, grave=250):
        p = s.Pista(dura)
        for i in range(cuantas):
            q = i * (dura - 0.25) / max(1, cuantas - 1)
            p.pon(q, s.golpe(0.1, grave + s.AZAR.uniform(-40, 60)), 0.5).pon(q, s.ruido(0.05, 500, 3500) * np.linspace(1, 0, int(s.HZ * 0.05)) ** 2, 0.6)
        return p
    yield "veta_boton", s.Pista(0.3).pon(0, s.golpe(0.1, 300), 0.8).pon(0, s.chasquido(0.04, 2000), 0.5).pon(0.06, s.pico(), 0.4).fin()
    yield "veta_cae", piedras(9, 0.9).sala().fin()
    yield "veta_sigue", piedras(4, 0.5, 300).sala().fin()
    p = s.Pista(0.7)
    for i, n in enumerate((0, 7, 12, 19)):
        p.pon(i * 0.05, s.campana(84 + n, 0.3), 0.4)
    yield "veta_brilla", p.sala(0.2).fin(cola=0.2)
    p = s.Pista(0.6).pon(0, s.golpe(0.15, 200), 0.8)
    for i in range(8):
        p.pon(0.02 + i * 0.03, s.ruido(0.06, 700, 5000) * np.linspace(1, 0, int(s.HZ * 0.06)) ** 2, 0.7 - 0.07 * i).pon(0.03 + i * 0.04, s.tilin(s.AZAR.uniform(2400, 4000), 0.15), 0.14)
    yield "veta_rompe", p.sala().fin()
    yield "veta_gana", fanfarria([(0, 69, 0.12), (0.14, 74, 0.12), (0.28, 78, 0.5)], 1.4, monedas=10)
    yield "veta_grande", fanfarria([(0, 69, 0.12), (0.14, 69, 0.12), (0.28, 74, 0.3), (0.62, 78, 0.12), (0.76, 78, 0.12), (0.9, 81, 0.5), (1.45, 79, 0.2), (1.67, 81, 0.2)], 3.6, (1.95, 74, 1.2), 34, (0.28, 1.95))


def caida():
    p = s.Pista(0.4).pon(0, s.golpe(0.1, 260), 0.6).pon(0, s.tilin(1900, 0.3), 0.5).pon(0.05, s.muelle(200, 0.3), 0.3)
    yield "caida_suelta", p.fin()
    yield "caida_toca", s.Pista(0.25).pon(0, s.xilofono(79, 0.2), 0.8).pon(0, s.chasquido(0.02, 4000), 0.3).fin()
    yield "caida_poco", s.Pista(0.5).pon(0, s.golpe(), 0.6).pon(0.02, s.marimba(67, 0.2), 0.5).pon(0.14, s.marimba(62, 0.3), 0.5).sala().fin(0.6)
    yield "caida_gana", fanfarria([(0, 72, 0.12), (0.14, 76, 0.12), (0.28, 79, 0.45)], 1.3, monedas=10)
    yield "caida_grande", fanfarria([(0, 72, 0.12), (0.14, 72, 0.12), (0.28, 76, 0.12), (0.42, 79, 0.4), (0.9, 77, 0.14), (1.06, 79, 0.14), (1.22, 81, 0.14), (1.38, 83, 0.24)], 3.4, (1.68, 72, 1.2), 34, (0.42, 1.68))


def todos():
    return {k: v for f in (megaloot, veta, caida) for k, v in f()}
