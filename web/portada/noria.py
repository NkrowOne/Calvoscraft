"""La noria dentro del visor. En el juego son figuras giradas y el visor solo dibuja cajas rectas: se rehace en cajitas de 1/8 de bloque."""
import sys
from pathlib import Path

import numpy as np

RAIZ = Path(__file__).resolve().parents[2]
sys.path.insert(0, str(RAIZ / "herramientas"))
from generar_noria import CABINAS, DIBUJOS, PINTURA, RADIO, cabina, pintura, polar, rueda, soporte  # noqa: E402

EJE = -84.5, 98.5, 44.5
FASE = 9  # grados que ha girado la rueda
FINO, GRUESO = 16, 8  # cajitas por bloque: en los rótulos y en lo demás
LUZ = {"dia": (255, 236, 170), "noche": (255, 208, 128)}
BRILLO = {"dia": 1.0, "noche": 3.4}  # de noche las bombillas dan más luz de la que reciben


def _girar(gx, gy, gz):
    (a, b, c), (d, e, f) = np.cos(np.radians([gx, gy, gz])), np.sin(np.radians([gx, gy, gz]))
    return np.array([[c, -f, 0], [f, c, 0], [0, 0, 1]]) @ np.array([[b, 0, e], [0, 1, 0], [-e, 0, b]]) @ np.array([[1, 0, 0], [0, a, -d], [0, d, a]])


def _cajas():
    """Todas las cajas con su sitio en el mundo: centro, medidas, giro, pintura, si es luz y qué dibujo lleva en cada cara."""
    for c in soporte().cajas:
        yield c, np.array(c["p"], float), _girar(*c["giro"])
    vuelta = _girar(0, 0, FASE)
    for c in rueda().cajas:
        yield c, vuelta @ c["p"], vuelta @ _girar(*c["giro"])
    for i in range(CABINAS):
        for c in cabina(i).cajas:
            yield c, np.array(polar(RADIO, i * 360 / CABINAS + FASE)) + c["p"], _girar(*c["giro"])


def _cubitos(hora):
    """{resolución: {(x, y, z): color}}, con las luces por encima de lo demás. El vidrio se deja fuera."""
    sal, dibujo = {FINO: {}, GRUESO: {}}, np.asarray(pintura().convert("RGB"), float)
    luces = {}
    for c, p, R in _cajas():
        if c["pinta"] == "vidrio":
            continue
        n = FINO if c["dibujo"] else GRUESO
        p = p + EJE
        if len(c["dibujo"]) == 1:  # una placa: por delante de lo que la sujeta
            p[2] += 0.12 if "south" in c["dibujo"] else -0.12
        medio = np.maximum(np.array(c["t"]) / 2, 0.52 / n)
        alcance = np.abs(R) @ medio
        a, b = np.floor((p - alcance) * n).astype(int), np.ceil((p + alcance) * n).astype(int)
        q = np.stack(np.meshgrid(*(np.arange(i, j) for i, j in zip(a, b)), indexing="ij"), -1).reshape(-1, 3)
        dentro = ((q + 0.5) / n - p) @ R
        vale = (np.abs(dentro) <= medio).all(-1)
        q, dentro = q[vale], dentro[vale]
        if c["luz"]:
            color = np.tile(np.array(LUZ[hora], float) * BRILLO[hora], (len(q), 1))
        else:
            color = np.tile(np.array(PINTURA[c["pinta"]], float), (len(q), 1))
        for cara, nombre in c["dibujo"].items():
            x0, y0, w, h = DIBUJOS[nombre]
            lado = 1 if cara == "south" else -1
            u = (lado * dentro[:, 0] / c["t"][0] + 0.5).clip(0, 0.999)
            v = (0.5 - dentro[:, 1] / c["t"][1]).clip(0, 0.999)
            suya = dentro[:, 2] * lado >= (0 if len(c["dibujo"]) > 1 else -9)
            color[suya] = dibujo[(y0 + v * h).astype(int), (x0 + u * w).astype(int)][suya]
            if hora == "noche":
                color[suya] *= 1.5
        (luces if c["luz"] else sal[n]).update(zip(map(tuple, q.tolist()), map(tuple, color.round().tolist())))
    sal[GRUESO].update(luces)
    return sal


def _juntar(cubos):
    """Une en barras los cubitos seguidos del mismo color. cubos: {(x, y, z): color} dentro de un bloque."""
    queda = dict(cubos)
    for q in sorted(cubos):
        if q not in queda:
            continue
        color, mejor = queda[q], [q]
        for eje in range(3):
            tira, s = [q], list(q)
            while True:
                s[eje] += 1
                if queda.get(tuple(s)) != color:
                    break
                tira.append(tuple(s))
            if len(tira) > len(mejor):
                mejor = tira
        for s in mejor:
            del queda[s]
        yield mejor[0], mejor[-1], color


def montar(W, paleta, datos, origen, hora):
    """Devuelve W, la paleta y los modelos con la noria puesta. Donde ya hay un bloque, se conserva dentro."""
    W, paleta = W.copy(), list(paleta)
    B, T, C, K, ini, tipo, tex = datos
    blanca = len(tex)
    tex = np.concatenate([tex, np.full((1, *tex.shape[1:]), 255, tex.dtype)])
    bloques, alumbran = {}, set()
    for n, cubos in _cubitos(hora).items():
        for q, color in cubos.items():
            b = tuple(v // n for v in q)
            bloques.setdefault(b, {}).setdefault(n, {})[tuple(v % n for v in q)] = color
            if hora == "noche" and max(color) > 510:
                alumbran.add(b)
    cajas, colores, viejas, fin, total = [], [], [], list(ini), len(B)
    for b, partes in bloques.items():
        i = tuple(np.array(b) - origen)
        for n, cubos in partes.items():
            for p, q, color in _juntar(cubos):
                cajas.append([v / n for v in p] + [(v + 1) / n for v in q])
                colores.append([v / 255 for v in color])
                viejas.append(-1)
        for k in range(ini[W[i]], ini[W[i] + 1]) if tipo[W[i]] == 1 else ():
            cajas.append(B[k])
            colores.append(C[k])
            viejas.append(k)
        W[i] = len(paleta)
        # Los nombres le dicen a «iluminar» que dejan pasar la luz, y cuáles la dan.
        paleta.append(f"calvoscraft:noria_{len(paleta)}_fence" + ("_torch" if b in alumbran else ""))
        fin.append(total + len(cajas))
    viejas = np.array(viejas)
    suyas = np.where(viejas[:, None] >= 0, T[viejas], blanca)
    datos = (
        np.concatenate([B, np.array(cajas, B.dtype)]), np.concatenate([T, suyas.astype(T.dtype)]), np.concatenate([C, np.array(colores, C.dtype)]),
        np.concatenate([K, np.where(viejas >= 0, K[viejas], 0).astype(K.dtype)]), np.array(fin, ini.dtype), np.concatenate([tipo, np.ones(len(bloques), tipo.dtype)]), tex,
    )
    return W, paleta, datos
