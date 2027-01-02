"""El monumento del parque de las Artes: el diseño de la Calvomática que no salió elegido, un calvo con gafas y la cabeza de cristal (ver Esculpidas.java).
Las medidas y las piezas comunes son las de calvomatica.py. Mira hacia z negativa.
"""

import numpy as np

from calvomatica import BLANCO, BOMBILLA, CAPSULAS, CRISTAL, HONDO, MARMOL, ORO, PIEZAS, REFLEJO, _nueva, bombillas, monton, peana, reflejos
from escultor import alrededor, giro

CRISTAL_EJE = (0, 45, 0)


def calvo():
    """Un calvo esculpido: gafas de sol, barba, pendiente y la lengua por rampa. La calva es de cristal y guarda las cápsulas."""
    e = _nueva()
    pon = e.pon
    x, y, z = (e.p[..., k] for k in range(3))
    peana(e)
    # cabeza: sienes anchas y mandíbula algo más estrecha
    an = np.interp(y, (4, 9, 18, 28, 38, 42), (13.6, 15.4, 16.6, 17.0, 17.2, 17.0)).astype(np.float32)
    fo = np.interp(y, (4, 9, 18, 28, 38, 42), (12.6, 14.6, 15.4, 15.4, 16.0, 16.0)).astype(np.float32)
    k = ((np.abs(x) / an) ** 2.7 + (np.abs(z) / fo) ** 2.7) ** (1 / 2.7)
    pon(e._borroso(np.maximum((k - 1) * 14, np.maximum(3.6 - y, y - 38.5)).astype(np.float32), 2), "piel")
    for q in (-1, 1):
        pon(e.bola((q * 9.4, 20.6, -11.6), (4.6, 3.4, 4.0)), "piel", 1.6)
        # orejas
        pon(e.bola((q * 17.6, 23.6, 0.6), (1.9, 4.6, 3.2)), "piel", 0.8)
        e.quita(e.bola((q * 19.4, 23.9, -0.4), (1.0, 3.0, 1.9)), 0.3)
    # barba cerrada, peinada hacia abajo, con el labio al aire
    filo = np.where(np.abs(x) < 8, 14.6 + 0.02 * x * x, np.minimum(15.8 + 0.55 * (np.abs(x) - 8), 22.5))
    barba = np.maximum((k - 1) * 14 - 1.7, np.maximum(y - filo, np.maximum(z - 3.5 - 0.0 * y, 3.4 - y)))
    pon(e._borroso(barba.astype(np.float32), 1), "barba")
    pon(e.bola((0, 7.0, -13.4), (8.6, 5.2, 4.4)), "barba", 2.0)
    for q in (-1, 1):
        pon(e.tubo([(q * 0.6, 17.6, -17.4), (q * 3.6, 17.2, -17.6), (q * 7.4, 15.6, -16.2), (q * 10.6, 14.2, -13.6)], [1.7, 2.2, 1.9, 1.0]), "barba", 0.4)
    # boca abierta, dientes y lengua que baja hasta el suelo
    e.quita(e.bola((0, 11.6, -17.0), (6.4, 3.9, 6.0)), 0.3)
    e.tinta(e.bola((0, 11.6, -16.0), (6.9, 4.4, 7.4)), "hondo")
    pon(e.bloque((0, 14.6, -15.6), (5.0, 0.9, 0.8), 0.4), "blanco")
    for i in range(-2, 3):
        e.quita(e.bloque((i * 2.0, 14.4, -16.5), (0.14, 1.0, 0.4)))
    pon(e.tubo([(0, 9.4, -11.0), (0, 9.6, -16.0), (0, 7.4, -20.0), (0, 4.6, -21.8), (0, 3.2, -22.6)], [3.0, 3.3, 3.3, 2.9, 1.7]), "lengua", 0.0)
    e.quita(e.tubo([(0, 13.2, -14.0), (0, 12.9, -17.4), (0, 10.0, -22.0), (0, 7.4, -24.0)], [0.5, 0.55, 0.5, 0.4]), 0.8)
    # nariz
    pon(e.hueso((0, 27.0, -15.4), (0, 21.4, -18.4), 1.5, 2.7), "piel", 0.8)
    for q in (-1, 1):
        pon(e.bola((q * 2.3, 20.8, -16.8), (1.7, 1.5, 1.8)), "piel", 0.5)
    # gafas de sol
    for q in (-1, 1):
        t = giro(0, -q * 9, 0)
        pon(e.bloque((q * 8.0, 27.4, -16.4), (6.4, 4.4, 1.3), 1.9, t), "montura")
        lente = e.bloque((q * 8.0, 27.3, -17.3), (5.5, 3.6, 1.0), 1.5, t)
        pon(lente, "lente")
        for s, w in ((-0.4, 1.0), (2.2, 0.5)):
            e.tinta(np.maximum(np.abs(x - q * 8.0 - (y - 27.3) * 0.55 - s) - w, lente - 0.2), "destello")
        pon(e.tubo([(q * 14.0, 28.8, -14.6), (q * 17.6, 28.4, -9.0), (q * 18.0, 27.8, 0.4)], [1.1, 0.9, 0.8]), "montura")
        pon(e.hueso((q * 3.2, 33.4, -17.0), (q * 12.8, 34.0, -14.8), 1.35, 0.9), "barba", 0.4)
    pon(e.bloque((0, 29.0, -17.6), (2.4, 0.9, 0.9), 0.5), "montura")
    pon(e.aro((-18.6, 17.6, 0.6), 1.9, 0.6, giro(0, 0, 90)), "oro")
    # aro de oro con bombillas y la ranura en la frente
    pon(e.disco((0, 39.4, 0), 17.9, 2.0, 0.6), "oro")
    pon(e.disco((0, 39.4, 0), 18.3, 1.1, 0.3), "montura")
    bombillas(e, 39.4, 18.1, 24)
    pon(e.disco((0, 41.6, 0), 17.6, 0.6, 0.3), "oro")
    pon(e.bloque((0, 39.4, -18.4), (4.6, 2.5, 1.0), 0.7), "oro")
    e.quita(e.bloque((0, 38.8, -19.6), (2.0, 0.4, 0.9)))
    pon(e.disco((0, 40.4, -19.0), 1.8, 0.35, 0.1, giro(90)), "moneda")
    centro, radio = (0, 45.0, 0), (17.0, 21.0, 16.8)
    dentro = lambda a, b, c, r: (a / (radio[0] - r - 0.4)) ** 2 + ((b - 45) / (radio[1] - r - 0.4)) ** 2 + (c / (radio[2] - r - 0.4)) ** 2 < 1
    monton(e, dentro, 40.8, 56.5)
    v = _nueva()
    d = v.bola(centro, radio)
    v.pon(d, "cristal")
    reflejos(v, centro, radio, d)
    v.quita(v.p[..., 1] - 42.0)
    pelo = lambda a, b, c, g: 0.86 + 0.24 * (np.sin(1.9 * np.abs(a) + 0.5 * b + 1.6 * np.sin(0.35 * b)) > 0.1) * 0.6 + 0.08 * np.random.default_rng(2).random(len(a))
    paleta = dict(
        oro=ORO, marmol=MARMOL, piel=dict(c=(232, 178, 142), brillo=0.28, fino=14), barba=dict(c=(112, 68, 42), brillo=0.12, dibujo=pelo), lengua=dict(c=(240, 118, 138), brillo=0.4, fino=16),
        montura=dict(c=(24, 26, 36), brillo=0.5, fino=22), lente=dict(c=(34, 42, 66), brillo=0.7, fino=26), destello=dict(c=(120, 198, 240), luz=True),
        bombilla=BOMBILLA, hondo=HONDO, moneda=dict(c=(255, 210, 84), brillo=0.8, metal=0.6), blanco=BLANCO, cristal=CRISTAL, reflejo=REFLEJO, **CAPSULAS,
    )
    return e, v, paleta


def main():
    e, v, paleta = calvo()
    e.HUECOS = v.HUECOS = 200  # menos hueco en la lámina, que es de todos
    e.tallar(paleta)
    v.tallar(paleta)
    fuera = alrededor((34, 90), (7, 30, 60, 90), 16) + alrededor((60,), (220,), 8)
    e.aligerar(fuera)
    v.aligerar(fuera)
    for n, (eje, tramo) in PIEZAS.items():
        print(n, *e.escribir(f"descartada/{n}", eje, tramo))
    print("cristal", *v.escribir("descartada/cristal", CRISTAL_EJE))


if __name__ == "__main__":
    main()
