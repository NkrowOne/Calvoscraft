"""Nube, el gato blanco de Ivy: cabezón, de pelo largo, con el pecho y la cola como una nube y un collar del color de la sudadera de su dueña."""

import numpy as np

from animador import M
from criaturas.criatura import montar
from criaturas.pelaje import ruido, suave, tono, tonos
from escultor import curva, giro
from liso import unitario
from molde import LUZ, Molde


# --- Pintar -----------------------------------------------------------------------------------------------------------------
def claro(N):
    """Lo que alumbra a cada lado la luz pintada, sin sombras: la misma cuenta que molde.iluminar."""
    lado = np.stack((-np.abs(N[..., 0]) * 0.55, N[..., 1], N[..., 2]), -1)
    return 0.34 + 0.30 * (0.5 + 0.5 * N[..., 1]) + 0.56 * (np.clip(lado @ LUZ, 0, 1) + 0.16 * np.abs(N[..., 0]))


def sin_luz(c, N):
    """El color que hay que dar para que, después de molde.iluminar, quede como `c`."""
    return c / (np.maximum(claro(N), 0.3) * 1.12)[..., None]


def azar(a, b, s=1):
    return np.abs(np.sin(a * 127.1 + b * 311.7 + s * 74.7) * 43758.5453) % 1


def mechones(s, w, largo, ancho, semilla=1, punta=0.55, filo=1.3):
    """Mechones que se montan unos sobre otros, como tejas acabadas en punta. @param s cuánto se avanza hacia donde cae el pelo @param w hacia un lado @param punta, filo cuánto baja la punta y cómo de aguda es
    @return de 0, la raíz, que queda bajo el mechón de encima, a 1, la punta; y un número propio de cada uno"""
    i, sale = np.floor(w / ancho), []
    for d in (-1, 0, 1):
        j = i + d
        u = (w / ancho - j - 0.5) * 2 / 1.5  # de -1 a 1, algo más ancho que su sitio, para que se monten
        f = s / largo + 0.5 * (j % 2) + 0.35 * azar(j, 1, semilla) + punta * np.abs(u) ** filo
        sale.append((np.where(np.abs(u) < 1, f % 1, -1), azar(j, np.floor(f) + 7, semilla)))
    t, z = (np.stack([q[k] for q in sale]) for k in (0, 1))
    q = np.argmax(np.where(t < 0, -9, z), 0)[None]
    return np.take_along_axis(t, q, 0)[0], np.take_along_axis(z, q, 0)[0]


NIEVE = ((0.0, (178, 184, 210)), (0.28, (212, 216, 232)), (0.6, (238, 239, 246)), (1.0, (255, 253, 249)))
#: El cuerpo se pinta como si estuviera a medio sentar: así la tripa no sale gris cuando se sienta, que es casi siempre.
SENTADO = giro(x=32)


def nieve(N, t=0.5, fuerza=0.34):
    """Pelo blanco, tal como se tiene que ver: crema donde le da el sol y gris azulado en la sombra. @param t lo claro que es cada punto, de 0 a 1"""
    return tonos(np.clip((claro(N) - 0.38) / 0.60, 0, 1) * 0.72 + 0.2 + (t - 0.5) * fuerza, *NIEVE)


def rizo(t, z):
    """De un mechón, lo claro que es cada punto: la raíz en sombra y la punta al sol."""
    return 0.12 + 0.75 * suave(0.0, 0.45, t) + 0.25 * (z - 0.5)


def pelo(P, N):
    x, y, z = P[..., 0], P[..., 1] - 13.4, P[..., 2]
    a = np.abs(np.arctan2(x, y)) * 6.4
    t, q = mechones(z * 0.84 + a * 0.55 + 0.8 * ruido(P, 5, 2, 4), (a * 0.84 - z * 0.55) * np.where(x < 0, -1, 1), 6.6, 3.9, 3)
    return sin_luz(nieve(N @ SENTADO.T, rizo(t, q) + 0.30 * suave(-7.0, -10.5, z), 0.24), N)


def pata(P, N):
    atras = P[..., 2] > 0
    x = np.abs(P[..., 0]) - np.where(atras, 4.4, 3.6)
    z = P[..., 2] - np.where(atras, 5.4, -7.2)
    t, q = mechones(-P[..., 1], np.arctan2(x, -z) * 2.9, 6.4, 3.0, 7)
    baja = suave(6.5, 4.6, P[..., 1])
    c = nieve(N, rizo(t, q) * (1 - baja) + 0.70 * baja, 0.2)
    dedos = suave(0.34, 0.12, np.abs(np.abs(x) - 0.85)) * suave(-1.4, -2.0, z) * suave(2.9, 2.2, P[..., 1]) * suave(0.35, 0.7, P[..., 1])
    c = tono(c, (176, 166, 196), dedos * 0.85)
    # Las almohadillas.
    planta = suave(-0.55, -0.8, N[..., 1])
    yema = np.minimum(np.hypot(x / 1.15, (z - 0.5) / 0.85), np.minimum(np.hypot(x / 0.55, (z + 1.5) / 0.6), np.hypot((np.abs(x) - 1.35) / 0.5, (z + 1.0) / 0.6)))
    c = tono(c, (246, 158, 174), planta * suave(1.1, 0.9, yema))
    return sin_luz(c, N)


CARA, NUCA = np.array((0, 23.6, -12.0)), unitario((0, -0.86, 0.50))


def cara_(P, N):
    q = P - CARA
    va = (q @ NUCA) / np.maximum(np.linalg.norm(q, axis=-1), 1e-6)
    s = np.arccos(np.clip(-va, -1, 1)) * 7.6
    arriba = np.cross(NUCA, (1.0, 0, 0))
    t, z = mechones(s + 0.9 * ruido(P, 4, 2, 4), np.arctan2(q[..., 0], q @ arriba) * 6.2, 4.8, 2.7, 5)
    fuera = np.maximum(suave(-16, -11, P[..., 2]), suave(7.0, 9.0, np.abs(P[..., 0])))
    c = nieve(N, rizo(t, z) * fuera * 0.9 + 0.1 * fuera + 0.72 * (1 - fuera))
    rubor = np.exp(-(((np.abs(P[..., 0]) - 6.9) / 1.9) ** 2 + ((P[..., 1] - 19.9) / 1.2) ** 2)) * (P[..., 2] < -12)
    return sin_luz(tono(c, (255, 178, 188), rubor * 0.6), N)


#: La cola, punto a punto, con su grosor; y a qué parte de ella están las articulaciones.
COLA = np.array([(0, 15.6, 9.0), (0, 17.4, 13.4), (0, 22.6, 17.0), (0, 29.0, 18.0), (0, 35.2, 16.4), (0, 41.2, 11.8)], float)
GRUESA = np.array((2.2, 3.3, 4.5, 4.7, 3.5, 0.3))
TRAMOS = (0.0, 0.34, 0.64, 1.0)
LINEA = curva(np.column_stack((COLA, GRUESA)), 101)
RUMBO = np.gradient(LINEA[:, :3], axis=0)
RUMBO /= np.linalg.norm(RUMBO, axis=1, keepdims=True)


def cola(P, N):
    i = np.argmin(np.linalg.norm(P[..., None, :] - LINEA[:, :3], axis=-1), -1)
    q, va = P - LINEA[i, :3], RUMBO[i]
    lado = np.stack((np.zeros_like(va[..., 0]), -va[..., 2], va[..., 1]), -1)
    t, z = mechones(i * 0.36 + (q * va).sum(-1) + 0.8 * ruido(P, 5, 2, 4), np.arctan2(q[..., 0], (q * lado).sum(-1)) * 4.4, 5.6, 2.9, 9)
    # Cambia mucho de postura: la luz apenas se marca.
    return sin_luz(nieve(unitarios(N * 0.45 + (0, 0.5, -0.1)), rizo(t, z), 0.5), N)


def unitarios(v):
    return v / np.maximum(np.linalg.norm(v, axis=-1, keepdims=True), 1e-9)


OJO = np.array((3.95, 23.2, -18.0))
ABIERTO = np.radians(17)


def ojo(P, N):
    s = np.sign(P[..., 0])
    d = P - OJO * np.stack((s, np.ones_like(s), np.ones_like(s)), -1)
    u, v = -d[..., 0] * np.cos(ABIERTO) - s * d[..., 2] * np.sin(ABIERTO), d[..., 1]
    c = tonos(v, (-2.6, (160, 240, 255)), (-0.6, (74, 184, 250)), (1.2, (40, 110, 218)), (2.6, (30, 60, 146)))
    c = tono(c, (24, 20, 44), suave(1.02, 0.86, np.hypot(u / 1.3, (v - 0.1) / 1.9)))
    c = tono(c, (58, 44, 74), suave(0.80, 0.92, np.hypot(u / 2.6, (v + 0.12) / 2.8)))
    c = tono(c, (255, 255, 255), suave(1.1, 0.8, np.hypot((u + 0.95) / 0.98, (v - 1.0) / 0.98)))
    c = tono(c, (222, 246, 255), suave(1.1, 0.7, np.hypot((u - 1.0) / 0.52, (v + 1.25) / 0.52)))
    return sin_luz(c, N)


PALETA = {
    "pelo": dict(c=(1, 1, 1), pinta=pelo, hondo=0.45, filo=0.10),
    "pata": dict(c=(1, 1, 1), pinta=pata, hondo=0.45, filo=0.10),
    "cara": dict(c=(1, 1, 1), pinta=cara_, hondo=0.4, filo=0.10),
    "cola": dict(c=(1, 1, 1), pinta=cola, hondo=0.4, filo=0.10),
    "ojo": dict(c=(1, 1, 1), pinta=ojo, hondo=0.0, filo=0.0),
    "collar": dict(c=(184, 132, 226), pinta=lambda P, N: 0.9 + 0.25 * ruido(P, 0.8, 2, 4), brillo=0.2, filo=0.4),
    "oro": dict(c=(250, 196, 74), brillo=0.55, metal=0.45, hondo=0.6),
    "ranura": dict(c=(96, 58, 30)),
}

HUESOS = {
    "raiz": (None, (0, 0, 0)),
    "tronco": ("raiz", (0, 13.4, 1.5)),
    "pecho": ("tronco", (0, 13.4, 1.5)),
    "grupa": ("tronco", (0, 13.4, 1.5)),
    "cuello": ("pecho", (0, 18.6, -8.5)),  # endereza la cabeza cuando el cuerpo se levanta, para que mire a los lados y no se tuerza
    "cabeza": ("cuello", (0, 18.6, -8.5)),
    "parpados": ("cabeza", (0, 23.2, -15.9)),
    "oreja0": ("cabeza", (5.2, 28.0, -11.0)),
    "oreja1": ("cabeza", (-5.2, 28.0, -11.0)),
    **{f"cola{i}": (f"cola{i - 1}" if i else "grupa", tuple(LINEA[round(t * 100), :3])) for i, t in enumerate(TRAMOS[:3])},
    # De cada pata solo se dibuja del codo o la rodilla para abajo. Los dos tramos miden casi lo mismo: así se doblan sin dar la vuelta.
    **{f"{n}{k}": v for k, s in ((0, 1), (1, -1)) for n, v in {
        "hombro": ("pecho", (s * 3.6, 14.2, -7.0)), "brazo": (f"hombro{k}", (s * 3.6, 8.3, -3.9)), "mano": (f"brazo{k}", (s * 3.6, 2.0, -7.2)),
        "cadera": ("grupa", (s * 4.2, 14.0, 5.0)), "pata": (f"cadera{k}", (s * 4.4, 8.3, 2.4)), "pie": (f"pata{k}", (s * 4.4, 2.0, 6.0))}.items()},
}


# --- Lo que no envuelve molde.py ----------------------------------------------------------------------------------------------
def lamina(m, esquinas, pinta, mira, px=None, luz=False, recorta=None):
    """Una cara de tres o más esquinas pintada a mano, con los bordes que se quiera. @param pinta (puntos, hacia dónde miran) -> color @param mira hacia qué lado se ve @param recorta puntos -> cuáles se dibujan"""
    q = np.array(esquinas, float)
    px = px or m.px
    n = unitario(np.cross(q[2] - q[0], q[-1] - q[1]))  # de las diagonales: si no es plana del todo, el error se reparte por igual
    if n @ np.array(mira, float) < 0:
        n = -n
    u = max((b - a for a, b in zip(q, [*q[1:], q[0]])), key=np.linalg.norm)
    u = unitario(u - n * (u @ n))
    v = np.cross(u, n)
    c = q.mean(0)
    plano = np.stack(((q - c) @ u, (q - c) @ v), -1)
    margen = 0.6 / px
    (x0, y0), (x1, y1) = plano.min(0) - margen, plano.max(0) + margen
    w, h = max(1, round((x1 - x0) * px)), max(1, round((y1 - y0) * px))
    A, B = np.meshgrid(x0 + (np.arange(w) + 0.5) / w * (x1 - x0), y0 + (np.arange(h) + 0.5) / h * (y1 - y0))
    P = c + A[..., None] * u + B[..., None] * v
    dentro = np.ones(A.shape, bool)
    area = sum(a[0] * b[1] - b[0] * a[1] for a, b in zip(plano, [*plano[1:], plano[0]]))
    for a, b in zip(plano, [*plano[1:], plano[0]]):  # lo que queda a menos de un margen del polígono
        d = b - a
        dentro &= ((A - a[0]) * -d[1] + (B - a[1]) * d[0]) * np.sign(area) > -margen * np.linalg.norm(d)
    if recorta is not None:
        dentro &= recorta(P)
    if not dentro.any():
        return
    im = np.zeros((h, w, 4))
    color = np.asarray(pinta(P, np.broadcast_to(n, P.shape)), float)
    im[..., :3] = color[..., :3]
    im[..., 3] = np.where(dentro, color[..., 3] if color.shape[-1] == 4 else 255, 0)
    im[~dentro, :3] = im[dentro][:, :3].mean(0)
    f, k = np.flatnonzero(dentro.any(1)), np.flatnonzero(dentro.any(0))  # sin lo que sobra por los bordes
    (i0, i1), (j0, j1) = (f[0], f[-1] + 1), (k[0], k[-1] + 1)
    m.liso.caras.append(dict(c=c + u * (x0 + (j0 + j1) / 2 / w * (x1 - x0)) + v * (y0 + (i0 + i1) / 2 / h * (y1 - y0)) - m._eje, u=u, v=v, ancho=(j1 - j0) / w * (x1 - x0), alto=(i1 - i0) / h * (y1 - y0), im=np.clip(im[i0:i1, j0:j1], 0, 255), luz=luz))


def falda(m, raiz, punta, mechon=2.6, corte=0.5, cierra=False, semilla=1, claros=(0.1, 0.8), luz=None, px=None, tinta=None):
    """Pelo largo y suelto por encima de la malla: una franja entre dos líneas de puntos, recortada en mechones por abajo.
    @param corte desde dónde se separan, de 0 a 1 @param cierra si da la vuelta entera @param claros lo claro que es en la raíz y en la punta @param luz hacia dónde mira -> hacia dónde se pinta que mira @param tinta (hacia dónde mira, lo claro que es) -> color; de serie, nieve"""
    R, Q = np.array(raiz, float), np.array(punta, float)
    n = len(R)
    N = np.zeros_like(R)
    for i in range(n):  # hacia dónde mira en cada punto
        a, b = (i - 1) % n if cierra or i else 0, (i + 1) % n if cierra or i < n - 1 else n - 1
        N[i] = unitario(np.cross(R[b] - R[a] + Q[b] - Q[a], Q[i] - R[i]))
    if (N * (R - R.mean(0))).sum() < 0:
        N = -N
    M_ = (R + Q) / 2
    w0 = np.concatenate(([0], np.cumsum(np.linalg.norm(np.diff(np.concatenate((M_, M_[:1])), axis=0), axis=1))))
    vueltas = max(1, round(w0[-1] / mechon)) if cierra else None
    escala = vueltas * mechon / w0[-1] if cierra else 1.0

    def capas(t, w):
        """Dos capas de mechones, la de detrás corrida medio sitio. Devuelve cuál se ve (0, ninguna), por dónde va y su número."""
        cual, u_, z_ = np.zeros(t.shape, int), np.zeros(t.shape), np.zeros(t.shape)
        for capa, corre, largo in ((2, 0.5, 0.88), (1, 0.0, 1.0)):
            k = np.floor(w / mechon + corre)
            u = (w / mechon + corre - k - 0.5) * 2
            z = azar(k % vueltas if cierra else k, capa, semilla)
            tope = largo * (0.78 + 0.22 * z)
            hay = (t < corte * largo) | (np.abs(u + 0.25 * (z - 0.5)) < np.clip((tope - t) / (tope - corte * largo), 0, 1) ** 0.72)
            hay &= t < tope
            cual, u_, z_ = np.where(hay, capa, cual), np.where(hay, u, u_), np.where(hay, z, z_)
        return cual, u_, z_

    for i in range(n if cierra else n - 1):
        j = (i + 1) % n

        def sitio(P, i=i, j=j):
            a = np.linalg.norm(np.cross(P - R[i], unitario(R[j] - R[i])), axis=-1)
            b = np.linalg.norm(np.cross(P - Q[i], unitario(Q[j] - Q[i])), axis=-1)
            t = a / np.maximum(a + b, 1e-6)
            izq, der = R[i] + (Q[i] - R[i]) * t[..., None], R[j] + (Q[j] - R[j]) * t[..., None]
            f = ((P - izq) * (der - izq)).sum(-1) / np.maximum(((der - izq) ** 2).sum(-1), 1e-9)
            return t, (w0[i] + (w0[i + 1] - w0[i]) * f) * escala, np.clip(f, 0, 1)

        def pinta(P, _, i=i, j=j):
            t, w, f = sitio(P)
            cual, u, z = capas(t, w)
            g = unitarios(N[i] * (1 - f[..., None]) + N[j] * f[..., None])
            k = claros[0] + (claros[1] - claros[0]) * suave(0, 0.7, t) + 0.12 * (z - 0.5) - 0.20 * np.abs(u) ** 3 - 0.26 * (cual == 2)
            g = g if luz is None else luz(g)
            return nieve(g, k, 0.55) if tinta is None else tinta(g, k)

        lamina(m, (R[i], R[j], Q[j], Q[i]), pinta, N[i] + N[j], px, recorta=lambda P: capas(*sitio(P)[:2])[0] > 0)


def por_fuera(m, centro, hacia, sale, partes):
    """Desde dentro hacia fuera, el punto que queda a esa distancia de la superficie de esas partes."""
    t = np.linspace(0, 16, 321)
    d = m.distancia(np.array(centro, float) + t[:, None] * unitario(hacia), partes)
    return np.array(centro, float) + unitario(hacia) * t[np.flatnonzero(d < sale)[-1]]


def por_malla(m, centro, hacia, sale, caras):
    """Como por_fuera, pero contado desde las caras de la malla, que entre anillo y anillo van bastante más metidas que la forma."""
    o, d, lejos = np.array(centro, float) - m._eje, unitario(hacia), 0.0
    for q in caras:
        n = np.cross(q["u"], q["v"])
        if abs(d @ n) < 1e-6:
            continue
        t = (q["c"] - o) @ n / (d @ n)
        p, (h, w) = o + d * t - q["c"], q["im"].shape[:2]
        i, j = int(np.floor((p @ q["v"] / q["alto"] + 0.5) * h)), int(np.floor((p @ q["u"] / q["ancho"] + 0.5) * w))
        if t > lejos and 0 <= i < h and 0 <= j < w and q["im"][i, j, 3] > 0:
            lejos = t
    return np.array(centro, float) + d * (lejos + sale)


def oreja(m, s):
    """Una oreja grande y hueca, rosa por dentro: dos caras delante, hundidas en el centro, y dos detrás, por dos tramos."""
    base, alta = np.array((s * 5.3, 26.2, -11.6)), np.array((s * 8.9, 37.0, -10.4))
    sube = alta - base
    fuera = unitario(np.cross(sube, (0, 0, 1.0))) * s
    ancho, hondo = fuera * 4.7, np.array((s * 0.25, 0.0, 1.0))
    medio = base + sube * 0.55 + fuera * 0.55
    filas = [(base, 1.0, 1.5, 2.9), (medio, 0.74, 1.5 * 0.74, 2.9 * 0.74)]  # ancho y fondo menguan a la par: así cada cara es plana y las de delante casan con las de detrás

    def pinta(P, N, delante):
        h = np.clip((P - base) @ sube / (sube @ sube), 0, 1)
        r = ruido(P, (0.7, 2.6, 0.7), 2, 5)
        if not delante:
            return nieve(np.broadcast_to(unitario((0, 0.75, 0.3)), P.shape), 0.25 + 0.55 * suave(0, 0.6, h) + 0.7 * (r - 0.5), 0.5)
        c = nieve(np.broadcast_to(unitario((0, 0.6, -0.8)), P.shape), 0.62 + 0.5 * (r - 0.5))
        rosa = tonos(h + 0.25 * r, (0.0, (206, 108, 138)), (0.4, (242, 154, 174)), (1.0, (255, 206, 210)))
        x = (P - base) @ fuera
        borde = 4.7 * np.interp(h, (0, 0.55, 1), (1, 0.74, 0)) - np.abs(x - np.interp(h, (0, 0.55, 1), (0, 0.55, 0)))
        pelusa = 0.30 * (0.5 + 0.5 * np.sin(x * 2.6 + 0.8)) * suave(4.4, 2.0, borde)
        return tono(c, rosa, suave(0.45, 1.15, borde - 0.9 * (r - 0.5)) * suave(0.02, 0.12, h - pelusa))

    for (c0, a0, f0, t0), (c1, a1, f1, t1) in zip(filas, [*filas[1:], (alta, 0, 0, 0)]):
        for lado in (1, -1):
            for delante, h0, h1 in ((True, f0, f1), (False, t0, t1)):
                e = [c0 + ancho * a0 * lado, c0 + hondo * h0, c1 + hondo * h1, c1 + ancho * a1 * lado]
                lamina(m, e if a1 else e[:3], lambda P, N, d=delante: pinta(P, N, d), (0, 0, -1) if delante else (0, 0, 1))


def parpado(m, s):
    """Un trozo de barril alrededor de la línea de los ojos. Se hace cerrado, tapando el ojo; al girar en x unos 150 grados queda escondido bajo la ceja. La línea de abajo son las pestañas."""
    y0, z0, abre = 23.2, -15.9, 62
    columnas, filas = ((0.95, 2.2), (1.9, 3.5), (4.1, 3.85), (6.8, 1.6)), np.radians((-abre, -20, 20, abre - 4))  # a qué lado y con qué radio
    punto = lambda c, a: np.array((s * c[0], y0 + c[1] * np.sin(a), z0 - c[1] * np.cos(a)))

    def sitio(P):
        """De -1 a 1, de dentro afuera; y cuánto queda por encima del borde de abajo."""
        u = np.abs(P[..., 0]) - 3.93
        u = u / np.where(u > 0, 2.8, 2.95)
        return u, np.degrees(np.arctan2(P[..., 1] - y0, z0 - P[..., 2])) / abre + 0.97 * np.clip(1 - np.abs(u) ** 3, 0, 1) ** 0.42

    def pinta(P, _):
        u, v = sitio(P)
        c = tonos(v, (0.3, (252, 222, 226)), (0.9, (252, 244, 246)), (1.3, (246, 246, 252)), (1.75, (212, 216, 240)))  # arriba, en la sombra de la ceja
        return tono(c, (58, 44, 74), suave(0.36, 0.22, v) * suave(1.02, 0.94, np.abs(u)))

    for a, b in zip(columnas, columnas[1:]):
        for f, g in zip(filas, filas[1:]):
            e = [punto(a, f), punto(b, f), punto(b, g), punto(a, g)]
            lamina(m, e, pinta, sum(e) / 4 - (s * 3.6, y0, z0), recorta=lambda P: (sitio(P)[1] > 0) & (np.abs(sitio(P)[0]) < 1))


def hocico(m):
    """El morro: un tronco corto y, delante, la cara donde van la nariz y la boca."""
    vuelta = np.radians(np.arange(8) * 45 + 22.5)
    atras = [np.array((np.cos(a) * 4.0, 20.3 + np.sin(a) * 3.5, -16.2)) for a in vuelta]
    delante = [np.array((np.cos(a) * 2.75, 19.9 + np.sin(a) * 2.15, -19.7 - 0.14 * np.sin(a) * 2.15)) for a in vuelta]

    def piel(P, N):
        return nieve(unitarios(N * 0.6 + (0, 0.3, -0.5)), 0.7)

    def morro(P, N):
        x, y = P[..., 0], P[..., 1] - 21.05
        ax = np.abs(x)
        c = nieve(np.broadcast_to(unitario((0, 0.35, -0.9)), P.shape), 0.74 - 0.30 * suave(-1.6, -3.0, y) + 0.1 * np.exp(-((ax - 1.3) ** 2 + (y + 1.3) ** 2)))
        boca = np.minimum(np.where((y < -0.6) & (y > -1.35), ax, 9), np.where(y < -1.25, np.abs(np.hypot(ax - 0.92, y + 1.3) - 0.92), 9))
        c = tono(c, (158, 96, 120), suave(0.32, 0.12, boca) * (ax < 1.95))
        nariz = np.maximum(ax * 0.86 - 0.62 - 0.62 * (y + 0.55), np.maximum(y - 0.55, -y - 0.75))
        c = tono(c, tonos(y, (-0.8, (212, 92, 118)), (0.0, (244, 138, 156)), (0.5, (255, 186, 194))), suave(0.14, -0.08, nariz))
        return tono(c, (255, 232, 234), suave(0.3, 0.1, np.hypot(x + 0.35, (y - 0.22) * 1.4)) * 0.9)

    for i in range(8):
        j = (i + 1) % 8
        lamina(m, (atras[i], atras[j], delante[j], delante[i]), piel, (atras[i] + atras[j]) / 2 - (0, 20.3, -16.2), 3)
    lamina(m, delante, morro, (0, 0, -1), 5)


def cascabel(m, c, r):
    def oro(P, _):
        d = unitarios(P - c)
        c_ = tonos(claro(d), (0.40, (190, 118, 40)), (0.62, (240, 172, 52)), (0.86, (255, 212, 88)), (1.0, (255, 236, 150)))
        c_ = tono(c_, (132, 78, 34), suave(0.16, 0.08, np.abs(d[..., 1] + 0.02)))
        raja = np.minimum(np.abs(d[..., 0]) + 9 * (d[..., 1] > -0.1), np.hypot(d[..., 0], d[..., 1] + 0.72) - 0.10)
        c_ = tono(c_, (74, 42, 30), suave(0.16, 0.08, raja) * (d[..., 2] < 0))
        return tono(c_, (255, 255, 236), suave(0.24, 0.12, np.linalg.norm(d - unitario((0.5, 0.62, -0.75)), axis=-1)))

    filas = [[c + r * np.array((np.sin(a) * k, y, -np.cos(a) * k)) for a in np.radians(np.arange(6) * 60 + 30)] for y, k in ((0.86, 0.5), (0, 1.04), (-0.86, 0.5))]
    for a, b in zip(filas, filas[1:]):
        for i in range(6):
            e = (a[i], a[(i + 1) % 6], b[(i + 1) % 6], b[i])
            lamina(m, e, oro, sum(e) / 4 - c, 4.5)
    lamina(m, filas[0], oro, (0, 1, 0), 4.5)
    lamina(m, filas[2], oro, (0, -1, 0), 4.5)


def esculpir(px=2.35):
    m = Molde(PALETA, px)
    m.ajena = 0.2
    eje = {h: e for h, (_, e) in HUESOS.items()}
    lados = ((0, 1), (1, -1))
    # --- El cuerpo
    m.pon(m.bola((0, 13.4, 1.5), 6.4), "pelo", 0, "tronco")
    m.pon(m.bola((0, 13.6, -3.0), (6.4, 6.4, 6.6)), "pelo", 2, "tronco")
    m.pon(m.bola((0, 12.0, -7.2), (5.7, 6.2, 4.8)), "pelo", 3, "tronco")
    m.pon(m.bola((0, 10.6, -8.6), (4.9, 5.0, 4.6)), "pelo", 2.5, "tronco")  # la pechera
    m.pon(m.tubo([(0, 15.5, -5.5), (0, 18.6, -8.6)], (5.4, 4.9)), "pelo", 3, "tronco")
    m.pon(m.bola((0, 13.2, 5.0), (6.7, 6.6, 6.6)), "pelo", 2, "tronco")
    for s in (1, -1):
        m.pon(m.bola((s * 4.6, 11.0, 6.0), (3.3, 5.6, 5.0)), "pelo", 2.5, "tronco")
    for k, s in lados:
        m.pon(m.tubo([(s * 3.6, 9.0, -3.8), (s * 3.6, 3.0, -6.9)], (2.8, 2.0)), "pata", 0, f"brazo{k}")
        m.pon(m.bola((s * 3.6, 1.95, -7.5), (2.6, 1.95, 2.9)), "pata", 0.8, f"brazo{k}")
        m.pon(m.tubo([(s * 4.4, 9.0, 2.6), (s * 4.4, 3.4, 5.9)], (3.1, 2.0)), "pata", 0, f"pata{k}")
        m.pon(m.bola((s * 4.4, 1.95, 5.4), (2.7, 1.95, 3.2)), "pata", 0.8, f"pata{k}")
    # --- La cabeza
    m.pon(m.bola((0, 24.2, -11.8), (8.5, 7.2, 6.6)), "cara", 0, "cabeza")
    for s in (1, -1):
        m.pon(m.bola((s * 5.6, 21.0, -12.0), (4.4, 4.0, 4.6)), "cara", 2.5, "cabeza")
        m.pon(m.bola((s * 3.9, 26.8, -16.0), (2.9, 1.7, 2.0)), "cara", 1.5, "cabeza")  # las cejas, que tapan el ojo por arriba
    for s in (1, -1):
        m.pon(m.bola((s * 3.3, 23.2, -15.9), 2.75), "cara", 0.4, "cabeza")
        m.tinta(m.bola((s * OJO[0], OJO[1], OJO[2]), (2.6, 2.9, 3.0), giro(y=-s * np.degrees(ABIERTO))), "ojo", "cabeza")
    m.pon(m.bola((0, 20.2, -8.4), (5.9, 4.4, 4.6)), "cara", 3, "cabeza")  # la nuca, que tapa el cuello cuando se sienta
    # --- La cola, en tres tramos de puntas redondas: así, al doblarse, no se abre
    nudos = [round(t * 100) for t in TRAMOS]
    for i, (a, b) in enumerate(zip(nudos, nudos[1:])):
        m.pon(m.tubo(LINEA[a:b + 1:3, :3] if (b - a) % 3 == 0 else np.vstack((LINEA[a:b:3, :3], LINEA[b, :3])), LINEA[a:b + 1:3, 3] if (b - a) % 3 == 0 else np.append(LINEA[a:b:3, 3], LINEA[b, 3])), "cola", 0, f"cola{i}")
    # --- El collar y el cascabel
    centro, sube = np.array((0, 15.9, -6.9)), unitario((0, 0.64, -0.77))
    tuerce = giro(x=-np.degrees(np.arccos(sube[1])))
    vuelta = np.arange(10) * 2 * np.pi / 10
    hacia = [tuerce @ np.array((np.sin(a), 0, -np.cos(a))) for a in vuelta]
    aro = [por_fuera(m, centro, h, 0.35, {"tronco"}) for h in hacia]
    m.pon(m.tubo([*aro, aro[0]], 0.85), "collar", 0, "collar")
    m.sueltas = {"collar"}
    # --- Las mallas
    m.pieza("pecho", eje["pecho"])
    m.funda("tronco", [(0, 19.4, -10.4), (0, 15, -7.0), (0, 13.6, -3), (0, 13.4, 4)], 10, (0.0, 0.2, 0.45, 0.7, 1.0), puntas="a")
    malla = list(m.liso.caras)
    aro = [por_malla(m, centro, h, 0.95 + 0.25 * max(0, h @ hacia[0]), malla) for h in hacia]  # más pegado, asomarían las esquinas del tronco
    for i in range(10):  # el collar, solo por fuera
        j, alto = (i + 1) % 10, sube * 1.1

        def cuero(P, _, n0=hacia[i], n1=hacia[j], p0=aro[i], p1=aro[j]):
            f = np.clip((P - p0) @ unitario(p1 - p0) / np.linalg.norm(p1 - p0), 0, 1)[..., None]
            h = ((P - p0) @ sube) / 1.1
            c = tonos(h, (-1, (112, 76, 152)), (-0.55, (152, 108, 196)), (0.45, (178, 134, 220)), (0.8, (216, 182, 242)))
            return c * (0.74 + 0.32 * claro(unitarios(n0 * (1 - f) + n1 * f)))[..., None]

        lamina(m, [aro[i] + hacia[i] * 0.4 - alto, aro[j] + hacia[j] * 0.4 - alto, aro[j] + alto, aro[i] + alto], cuero, hacia[i] + hacia[j])
    # La pechera: nace bajo el collar y cuelga más por delante.
    t = vuelta + np.pi / 10  # sus esquinas, encima de las del tronco, que si no asoman
    frente = (0.5 + 0.5 * np.cos(t)) ** 1.6
    raiz = [por_malla(m, centro - sube * 1.65, tuerce @ np.array((np.sin(a), 0, -np.cos(a))), 0.45, malla) for a in t]
    punta = [por_fuera(m, centro - sube * (3.4 + 6.0 * f), tuerce @ np.array((np.sin(a), 0, -np.cos(a))), 1.5 + 0.5 * f, {"tronco"}) for a, f in zip(t, frente)]
    falda(m, raiz, punta, 5.2, 0.38, True, 3, (0.62, 1.2), lambda g: g @ SENTADO.T)
    cascabel(m, por_malla(m, centro - sube * 2.2, hacia[0], 1.9, malla), 1.85)
    m.pieza("grupa", eje["grupa"])
    m.funda("tronco", [(0, 13.4, -1), (0, 13.3, 5), (0, 13.4, 11.6)], 10, (0, 0.40, 0.76, 0.95), puntas="b")
    m.pieza("cabeza", eje["cabeza"])
    m.funda("cabeza", [(0, 16.6, -12), (0, 31.6, -12)], 12, (0.07, 0.25, 0.44, 0.66, 0.92), puntas="ab", arriba=(0, 0, -1), px=2.7)
    hocico(m)
    for s in (1, -1):  # un mechón en cada carrillo
        hacia_ = np.array((s * 0.985, -0.174, 0))
        raiz = por_fuera(m, (0, 23, -10.4), hacia_, -0.6, {"cabeza"})
        lado = np.array((-hacia_[1], hacia_[0], 0)) * 1.8
        punta = raiz + hacia_ * 3.0 + (0, -1.2, 1.2)

        def mechon(P, _, r=raiz, d=punta - raiz):
            return nieve(np.broadcast_to(unitario((0, 0.3, -0.8)), P.shape), 0.45 + 0.4 * ((P - r) @ d / (d @ d)))

        lamina(m, (raiz - lado, raiz + lado, punta), mechon, (0, 0, -1), 3.5)
    m.pieza("parpados", eje["parpados"])
    for s in (1, -1):
        parpado(m, s)
    for k, s in lados:
        m.pieza(f"brazo{k}", eje[f"brazo{k}"])
        m.funda(f"brazo{k}", [(s * 3.6, 11.6, -2.7), (s * 3.6, 7, -5.0), (s * 3.6, 0, -7.4)], 6, (0.06, 0.50, 0.80, 0.97), puntas="ab", arriba=(0, 0, -1))
        m.pieza(f"pata{k}", eje[f"pata{k}"])
        m.funda(f"pata{k}", [(s * 4.4, 11.8, 1.2), (s * 4.4, 6.5, 4.2), (s * 4.4, 0, 5.6)], 6, (0.06, 0.50, 0.80, 0.97), puntas="b", arriba=(0, 0, -1))
        m.pieza(f"oreja{k}", eje[f"oreja{k}"])
        oreja(m, s)
    for i, (a, b) in enumerate(zip(nudos, nudos[1:])):
        m.pieza(f"cola{i}", eje[f"cola{i}"])
        va, vb, ra, rb = RUMBO[a], RUMBO[b], LINEA[a, 3], LINEA[b, 3]
        linea = [LINEA[a, :3] - va * ra, *LINEA[a:b + 1:8, :3], LINEA[b, :3] + vb * rb]
        largo = (b - a) * 0.37 + ra + rb
        pa, pb = ra / largo, 1 - rb / largo
        m.funda(f"cola{i}", linea, 6, ((pa, pb, 1 - 0.38 * rb / largo), (pa * 0.38, pa, pb, 1 - 0.38 * rb / largo), (pa * 0.38, pa, 0.5, 0.80))[i], puntas=("b", "ab", "aB")[i], arriba=(1, 0, 0))
        if i:  # mechones sueltos a media altura
            k = a + (b - a) * (4 if i == 1 else 3) // 9
            vk, rk = RUMBO[k], LINEA[k, 3]
            x, y = np.array((1.0, 0, 0)), np.cross(vk, (1.0, 0, 0))
            t = np.arange(6) * np.pi / 3 + (np.pi / 6 if i else 0)
            falda(m, [LINEA[k, :3] - vk * 1.6 + (x * np.cos(q) + y * np.sin(q)) * (rk + 0.1) for q in t], [LINEA[k, :3] + vk * 3.6 + (x * np.cos(q) + y * np.sin(q)) * (rk + 1.5) for q in t], 3.4, 0.35, True, 11 + i, (0.5, 0.95), lambda g: unitarios(g * 0.45 + (0, 0.5, -0.1)))
    return m


def tumba(i, rumbo, s=1, z=0):
    """Cómo se gira un tramo de la cola para que quede tendido. @param rumbo hacia dónde va, en grados: 0, a su derecha; 90, atrás; -90, delante @param s -1, lo mismo hacia su izquierda"""
    a, b = (LINEA[round(TRAMOS[i + k] * 100), 1:3] for k in (0, 1))
    return M(0, s * (np.degrees(np.arctan2(*(b - a)[::-1])) - rumbo), -90 * s + z)


#: Los párpados, abiertos, entornados y cerrados.
ABRE, ENTORNA, CIERRA = ({"parpados": (g, 0, 0)} for g in (150, 46, 0))
#: Lo que dura un salto de saltaHasta, en Nube.java, y lo que sube: 0,45 bloques.
BRINCO, SUBE = np.pi / 0.32 / 20, 0.45 * 16 / 0.305


def teje(claves, dura=1.0):
    """Pone en orden claves de varias partes del cuerpo. Si dos dicen algo del mismo hueso a la vez, vale la última. @param dura en una marcha, los segundos del ciclo"""
    sale = {}
    for t, postura, *curva in sorted(claves, key=lambda c: c[0]):
        for h, v in postura.items():
            sale[round(t / dura, 5), h] = (v, *curva)
    return [(t, {h: v}, *curva) for (t, h), (v, *curva) in sale.items()]


def parpadeo(t, quieto=0.05):
    return [(t, ABRE), (t + 0.07, CIERRA, "golpe"), (t + 0.07 + quieto, CIERRA), (t + 0.20 + quieto, ABRE, "frena")]


def sacude(oreja, t, lado=1, cuanto=1.0):
    """Un tirón de oreja, como cuando se espanta una mosca."""
    return [(t + d, {oreja: (6 * k * cuanto, 0, 26 * k * lado * cuanto)}) for d, k in ((0, 0), (0.06, 1), (0.13, -0.25), (0.19, 0.55), (0.30, 0))]


def vaiven(hueso, de, hasta, dura, periodo, tarde=0.0):
    """Va y vuelve sin parar entre dos giros, con el final igual que el principio. @param tarde segundos que va por detrás"""
    a, b = np.array(de, float), np.array(hasta, float)
    n = round(dura / periodo * 8)
    return [(dura * i / n, {hueso: tuple((a + b) / 2 + (b - a) / 2 * np.sin(2 * np.pi * (dura * i / n - tarde) / periodo))}) for i in range(n + 1)]


def figura(molde):
    f = montar("nube", 0.305, 0.6, 0.75, HUESOS, molde)
    for k in "01":
        f.pata(f"mano{k}", f"hombro{k}", f"brazo{k}", dobla=(0, -0.5, 0.87))
        f.pata(f"pie{k}", f"cadera{k}", f"pata{k}", dobla=(0, 0.3, -1))
    f.mira("cabeza", 0.8, 24, 52)
    f.onda("pecho", "t", 0.012, 0.4)
    # Andando, la cola va alta, se echa atrás con la prisa y se retrasa en las curvas; las orejas, también.
    for i, (a, tarde) in enumerate(((5, 0), (8, 0.13), (12, 0.27))):
        f.onda(f"cola{i}", "gz", a, 1.3, -tarde, "anda").muelle(f"cola{i}", "gx", 46, 6, frente=(5, 3, 2)[i], sube=-5, tope=34)
    f.muelle("cola1", "gz", 40, 5, giro=9, tope=30).muelle("cola2", "gz", 30, 4, giro=12, tope=36)
    f.muelle("oreja0", "gx", 90, 8, frente=5, sube=5, tope=34).muelle("oreja1", "gx", 80, 7, frente=5.4, sube=5.4, tope=36)
    cuerpo = lambda y=0, x=0, z=0, g=(0, 0, 0): {"tronco": dict(sitio=(x, y, z), giro=g)}
    nada = {**cuerpo(), **{h: (0, 0, 0) for h in ("pecho", "grupa", "cuello", "cabeza", "oreja0", "oreja1", "cola0", "cola1", "cola2", "@mano0", "@mano1", "@pie0", "@pie1")}, **ABRE}

    # De pie: reparte el peso, oye algo, mira, ladea la cabeza y mueve la cola sin prisa.
    f.marcha("reposo", 6.0, rumbo="quieto", claves=teje([
        (0, nada), (1.5, cuerpo(-0.25, 0.5, 0, (0, 0, -1.4))), (3.0, cuerpo()), (4.5, cuerpo(-0.25, -0.5, 0, (0, 0, 1.4))),
        *vaiven("cola0", (2, 0, -5), (-2, 0, 5), 6, 3), *vaiven("cola1", (0, 0, -9), (0, 0, 9), 6, 3, 0.28), *vaiven("cola2", (-16, 0, -14), (-16, 0, 14), 6, 3, 0.6),
        *sacude("oreja0", 0.75), (1.0, {"cabeza": (0, 0, 0)}), (1.35, {"cabeza": (3, -24, 5)}, "rebota"), (2.2, {"cabeza": (4, -26, 6)}), (2.75, {"cabeza": (0, 3, 0)}), (3.4, {"cabeza": (-3, 9, -13)}), (4.4, {"cabeza": (-1, 11, -12)}), (5.2, {"cabeza": (2, 0, 0)}),
        *sacude("oreja1", 3.9, -1), *parpadeo(1.05), *parpadeo(2.5), *parpadeo(4.95, 0.03), *parpadeo(5.25), (6, {**cuerpo(), "cabeza": (0, 0, 0)})], 6))

    # A su paso, con las caderas de lado a lado; y el trote, en diagonal y a botes.
    centra = {"@mano0": (0, 0, 0.2), "@mano1": (0, 0, 0.2), "@pie0": (0, 0, -1.0), "@pie1": (0, 0, -1.0)}  # pisa por igual delante y detrás de cada hombro
    p = lambda s, y: {**cuerpo(y, 0.45 * s, 0, (0, 0, -2.2 * s)), "pecho": (0, 5 * s, 0), "grupa": (0, -6 * s, 3 * s), "cabeza": (-2 - 2 * y, -5 * s, 2 * s)}
    f.marcha("paso", 32, 1.9, {"pie0": 0.0, "mano0": 0.21, "pie1": 0.5, "mano1": 0.71}, [(0, {**p(1, -1.0), **ABRE, **centra}), (0.25, p(0, -0.2)), (0.5, p(-1, -1.0)), (0.75, p(0, -0.2)), (1, p(1, -1.0))],
             alto=3.2, apoyo=0.5, punta=26)
    q = lambda s, y, gx: {**cuerpo(y, 0, 0, (gx, 0, 0)), "pecho": (-gx, 4 * s, 0), "grupa": (0, -5 * s, 3 * s), "cabeza": (-3 - 1.5 * y, -4 * s, 0)}
    f.marcha("trote", 48, 3.5, {"pie0": 0.0, "mano1": 0.03, "pie1": 0.5, "mano0": 0.53}, [
        (0, {**q(1, -1.5, 2), **ABRE, **centra}), (0.15, q(0.6, -2.4, 0)), (0.41, q(-0.6, 1.0, -2)), (0.5, q(-1, -1.5, 2)), (0.65, q(-0.6, -2.4, 0)), (0.91, q(0.6, 1.0, -2)), (1, q(1, -1.5, 2))],
        alto=4.4, apoyo=0.33, punta=36)
    f.marcha("gira", 60, 130, {"pie0": 0.0, "mano0": 0.25, "pie1": 0.5, "mano1": 0.75}, [(0, {**cuerpo(-0.8), **ABRE}), (0.5, cuerpo(-0.5)), (1, cuerpo(-0.8))], rumbo="giro", alto=2.6)

    # Sentada, con la cola alrededor: mira, sacude una oreja, se lame una mano y se la pasa por la cara.
    sentado = {"tronco": dict(sitio=(0, -4.9, -2.3), giro=(51, 0, 0)), "pecho": (2, 0, 0), "grupa": (-2, 0, 0), "cuello": dict(giro=(-53, 0, 0), sitio=(0, 1.4, -0.6)), "cabeza": (0, 0, 0), "@mano0": dict(en=(2.7, 2.0, -6.6)), "@mano1": dict(en=(-2.7, 2.0, -6.6)),
               "@pie0": dict(en=(6.2, 2.0, -3.2)), "@pie1": dict(en=(-6.2, 2.0, -3.2)), **{f"cola{i}": tumba(i, h) for i, h in enumerate((21, -62, -117))}, **ABRE, "oreja0": (0, 0, 0), "oreja1": (0, 0, 0)}
    mano = lambda x, y, z: {"@mano0": dict(en=(x, y, z))}
    lame = [x for i in range(5) for x in ((4.75 + 0.34 * i, {"cabeza": (-27, -14, 8), **mano(2.9, 17.6, -13.0)}), (4.92 + 0.34 * i, {"cabeza": (-15, -13, 5), **mano(2.9, 16.4, -13.4)}))]
    f.gesto("sienta", teje([
        (0, sentado), *parpadeo(0.8), (1.3, {"cabeza": (0, 0, 0)}), (1.75, {"cabeza": (2, 26, -5)}), (2.6, {"cabeza": (4, 28, -6)}), (3.2, {"cabeza": (3, -4, 3)}), *parpadeo(1.45), *parpadeo(2.95),
        *sacude("oreja0", 2.2), *sacude("oreja1", 3.5, -1),
        (4.1, {"cabeza": (0, 0, 0), **ABRE, **sentado}), (4.4, {**mano(4.0, 11.5, -12.5), **ENTORNA}), (4.6, {"cabeza": (-20, -14, 7), **CIERRA}), *lame,
        (6.75, {"cabeza": (-10, -10, 16), **mano(6.0, 24.0, -10.5)}), (6.98, {"cabeza": (-20, -14, 12), **mano(4.2, 17.5, -14.0)}), (7.25, {"cabeza": (-10, -10, 18), **mano(6.2, 25.0, -10.0)}), (7.5, {"cabeza": (-20, -14, 12), **mano(4.2, 17.0, -14.0), **CIERRA}),
        (7.9, {**mano(2.7, 2.0, -6.6), "cabeza": (4, 0, -3), **ABRE}), (8.3, {"cabeza": (0, 0, 0)}), *parpadeo(8.45), (9, sentado)]), bucle=True, entra=0.35, ondas=0.8)

    # Hecha un ovillo, con la barbilla en las manos y la cola tapándole la nariz.
    ovillo = {"tronco": dict(sitio=(-1.5, -7.0, 0), giro=(0, 0, 0), talla=1.0), "pecho": (-14, -24, 0), "grupa": (-4, 24, 0), "cuello": dict(giro=(4, -38, 0), sitio=(0, 0, 0)), "cabeza": (-4, -26, 10),
              "@mano0": dict(en=(4.5, 1.6, -7.0)), "@mano1": dict(en=(1.0, 1.6, -8.0)), "@pie0": dict(en=(6.0, 2.0, 2.0)), "@pie1": dict(en=(-2.0, 2.0, 4.0)), **{f"cola{i}": tumba(i, h) for i, h in enumerate((25, -58, -118))}, **CIERRA, "oreja0": (14, 0, -8), "oreja1": (14, 0, 8)}
    f.gesto("duerme", teje([(0, ovillo), (1.7, {"tronco": dict(sitio=(-1.5, -6.7, 0), talla=1.035), "cabeza": (-2.5, -26, 10)}), (4.2, {k: ovillo[k] for k in ("tronco", "cabeza")}), (5.9, {"tronco": dict(sitio=(-1.5, -6.7, 0), talla=1.035), "cabeza": (-2.5, -26, 10)}),
                            (5.0, {"oreja0": (14, 0, -8)}), (5.07, {"oreja0": (18, 0, 16)}), (5.16, {"oreja0": (12, 0, -14)}), (5.3, {"oreja0": (14, 0, -8)}), (8.4, ovillo)]), bucle=True, entra=0.5, ondas=0, mirada=0)

    # Brincos de alegría: dos por vuelta, cada uno torcido hacia un lado; sale estirada, se encoge arriba y cae de manos.
    def brinco(t, s):
        u = np.linspace(0, 1, 13)  # el vuelo, muestra a muestra, para que las patas suban con el cuerpo
        alto = SUBE * 4 * u * (1 - u)
        lado, parte = {"mano": ((0, 0, 0), (3.5, -4.5, 0), (5.5, -2.0, 0), (1.5, -3.0, 0), (0, 0, 0)), "pie": ((0, 0, 0), (-1.5, 4.0, 0), (3.0, 1.0, 0), (4.5, -2.0, 0), (0, 0, 0))}, (0, 0.22, 0.5, 0.8, 1)
        vuelo = [(t + 0.05 + (BRINCO - 0.10) * a, {"raiz": dict(sitio=(0, h, 0)), **{f"@{n}{i}": (0, h + np.interp(a, parte, [q[0] for q in l]), np.interp(a, parte, [q[1] for q in l])) for n, l in lado.items() for i in "01"}}, "lineal") for a, h in zip(u, alto)]
        return [
            (t, {"raiz": dict(sitio=(0, 0, 0)), **cuerpo(-3.4, 0, 0, (1, 0, 0)), "pecho": (-2, 0, 0), "grupa": (4, 0, 0), "cabeza": (-9, 0, 0), "oreja0": (16, 0, -6), "oreja1": (16, 0, 6), "cola0": (20, 0, 0), "cola1": (14, 0, 0), "cola2": (10, 0, 0)}), *vuelo,
            (t + 0.13, {**cuerpo(0.2, 0, 0, (18, 5 * s, 0)), "pecho": (6, 0, 0), "grupa": (-9, 0, 0), "cabeza": (-8, 0, 0)}),
            (t + BRINCO / 2, {**cuerpo(0, 0, 0, (2, 10 * s, 8 * s)), "pecho": (-7, 6 * s, 0), "grupa": (9, -6 * s, 0), "cabeza": (10, 4 * s, 12 * s), "oreja0": (-8, 0, 8), "oreja1": (-8, 0, -8), "cola0": (-4, 0, 12 * s), "cola1": (-10, 0, 16 * s), "cola2": (-18, 0, 20 * s)}),
            (t + BRINCO * 0.76, {**cuerpo(0.5, 0, 0, (-14, 3 * s, 0)), "cabeza": (16, 0, 3 * s), "pecho": (-2, 0, 0), "grupa": (-4, 0, 0)})]

    f.gesto("salta", teje([*brinco(0, 1), *brinco(BRINCO, -1), (2 * BRINCO, {**brinco(0, 1)[0][1], **CIERRA}), (0, CIERRA), (BRINCO, CIERRA), *[(t * BRINCO, e, "frena") for t, e in ((0.3, ABRE), (0.85, ABRE), (1.3, ABRE), (1.85, ABRE))]]), bucle=True, entra=0.1, ondas=0, mirada=0.5)

    # Le hacen una caricia: arquea el lomo de puntillas, cierra los ojos y restriega la cabeza a un lado y a otro.
    f.gesto("caricia", teje([
        (0, nada), (0.12, {**cuerpo(-1.0), "cabeza": (-5, 0, 0)}),
        (0.38, {**cuerpo(1.5, 0.6, -0.8), "pecho": (-9, 4, 0), "grupa": (11, 4, 0), "cabeza": (16, -14, 26), **CIERRA, "oreja0": (18, 0, -14), "oreja1": (18, 0, 14), "cola0": (-10, 0, -4), "cola1": (-8, 0, -6), "cola2": (-4, 0, -10)}, "frena"),
        (0.62, {"cabeza": (10, 2, 4)}), (0.84, {**cuerpo(1.3, -0.7, -0.6), "pecho": (-8, -5, 0), "grupa": (10, -5, 0), "cabeza": (17, 15, -27), "cola0": (-9, 0, 5), "cola1": (-8, 0, 8), "cola2": (-6, 0, 14)}),
        (1.06, {"cabeza": (11, 0, 0), **CIERRA}), (1.26, {**cuerpo(0.6, 0.2), "cabeza": (14, -6, 12), **ENTORNA, "pecho": (-3, 0, 0), "grupa": (4, 0, 0)}), (1.6, nada)]), entra=0.16, ondas=0.6, mirada=0.25)

    # Se despereza: las manos lejos y el pecho en el suelo; después, todo hacia delante y una pata estirada atrás.
    estira = {**cuerpo(-3.4, 0, 3.2, (-17, 0, 0)), "pecho": (-4, 0, 0), "grupa": (-5, 0, 0), "cuello": (16, 0, 0), "cabeza": (16, 0, 0), "@mano0": (0.6, 0, -5.6), "@mano1": (-0.6, 0, -5.6), **CIERRA, "oreja0": (26, 0, -12), "oreja1": (26, 0, 12), "cola0": (-12, 0, 0), "cola1": (-22, 0, 0), "cola2": (-30, 0, 0)}
    f.gesto("bosteza", teje([
        (0, nada), (0.16, {**cuerpo(0.4, 0, -0.8), "cabeza": (5, 0, 0)}), (0.28, {"@mano0": (0.3, 1.6, -3.2), "@mano1": (0, 0, 0)}), (0.42, {"@mano0": (0.6, 0, -5.6), "@mano1": (-0.3, 1.6, -3.0)}), (0.60, estira), (0.95, {**estira, **cuerpo(-3.8, 0, 3.8, (-19, 0, 0)), "cabeza": (22, 0, 0)}),
        *[(0.72 + 0.05 * i, {"cola2": (-30, 0, 5 * (-1) ** i)}) for i in range(6)],
        (1.22, {**cuerpo(-0.4, 0, -2.6, (3, 0, 0)), "pecho": (4, 0, 0), "grupa": (-3, 0, 0), "cuello": (0, 0, 0), "cabeza": (10, 0, 0), "@mano0": (0, 0, -2.4), "@mano1": (0, 0, -2.4), "@pie1": (0, 0, 0), **ENTORNA, "cola0": (8, 0, 0), "cola1": (6, 0, 0), "cola2": (4, 0, 0)}),
        (1.42, {**cuerpo(-0.2, 0, -3.0, (4, 0, 0)), "@pie1": dict(sitio=(-0.5, 4.5, 7.5)), **ABRE, "oreja0": (0, 0, 0), "oreja1": (0, 0, 0)}), (1.58, {"@pie1": dict(sitio=(-0.5, 3.6, 8.0))}), (1.75, {"@mano0": (0, 0, -1.2), "@mano1": (0, 1.0, -1.0)}), (2.0, nada)]), entra=0.16, ondas=0.5, mirada=0.2)
    return f
