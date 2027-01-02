"""El motor de animación de las criaturas: se describen aquí una vez y de aquí sale lo que mueven Java, Bedrock y la vista previa.

Una `Figura` es un esqueleto: huesos con cualquier nombre, cada uno con su padre, su articulación y su giro en reposo. Sirve para dos patas, cuatro, ocho o ninguna.

    f = Figura("jabali", escala=1.4, ancho=2, alto=2)
    f.hueso("cuerpo", None, (0, 0, 0))                       # la raíz, a ras de suelo
    f.hueso("torso", "cuerpo", (0, 18, 0))                   # articulación, en píxeles, desde la del padre
    f.hueso("muslo0", "torso", (6, 0, -8)); f.hueso("caña0", "muslo0", (0, -8, 0)); f.hueso("pezuña0", "caña0", (0, -8, 0))
    f.pata("pezuña0", "muslo0", "caña0", dobla=(0, 0, 1))    # la rodilla se calcula sola y la pezuña se queda en el suelo
    f.pieza("torso", "jabali/torso", centro=(0, 0, 0))       # qué modelo cuelga de cada hueso y dónde cae su centro

Medidas y giros, los de escultor.py: en píxeles, con `y` hacia arriba y la cara hacia `z` negativa; grados (x, y, z), aplicados en el orden z, x, y.

**Gestos.** Posturas en momentos. Una postura dice lo que cambia cada hueso respecto al reposo: `(x, y, z)` en grados, `M(x, y, z)` si es la orientación respecto a la figura (un arma que apunta a un sitio)
o `dict(giro=, sitio=, talla=)`. En lo que cuelga, `peso=0` hace que siga su postura, como una bola que sale volando, y no la gravedad. `"@pezuña0"` mueve el sitio donde pisa esa pata (con `dict(en=)` se dice el punto exacto) y vale también para las manos; `dict(codo=(x, y, z))` dice hacia dónde se dobla el codo o la rodilla, respecto a lo que sujeta esa pata. Un hueso que no sale en una postura sigue de la anterior a la siguiente.

    f.gesto("embiste", [(0, {}), (0.35, {"torso": (-14, 0, 0)}), (0.48, {"torso": (22, 0, 0)}, "golpe"), (0.9, {"torso": (0, 0, 0)})], marcas={"golpe": 0.48})

La curva dice cómo se llega: `suave` (de serie: pasa de largo si sigue en la misma dirección), `golpe` (acelera), `frena`, `rebota` (se pasa y vuelve), `lineal` y `salta`.
Lo que cuelga (`cuelga=`) se mueve solo, por inercia. Las patas que no se mencionan se quedan plantadas.

**Marchas.** Un ciclo de 0 a 1 que avanza con la distancia recorrida: por eso los pies no patinan. Hay una por rumbo (`frente`, `lado` y `giro`) y por velocidad (paso, trote, galope).
La de rumbo `quieto` es lo que hace cuando no se mueve: avanza con el tiempo y su zancada son segundos.
**Ondas.** Respirar, orejas, alas: hueso, canal, amplitud, ciclos por segundo, fase y cuándo (`siempre`, `quieto` o `anda`).
**Valores.** Lo que el servidor gradúa de 0 a 1, como hincharse.
**Muelles.** Capas, colas y orejas que se retrasan al andar, al girar y al saltar.

`f.guardar()` escribe lo que lee el juego; `animador_bedrock.exportar(f, "jabali")`, la entidad del paquete; `f.ver(...)`, fotos y vídeo.
"""
import json
import math
from pathlib import Path

import numpy as np

from escultor import giro
from modelador import RES

CANALES = ("gx", "gy", "gz", "x", "y", "z", "t")
#: Muestras por segundo al preparar un gesto, y lo que puede separarse la línea guardada: grados, píxeles y tamaño.
MUESTRAS, TOLERANCIA = 60, (0.3, 0.3, 0.3, 0.04, 0.04, 0.04, 0.004)
CURVAS = ("suave", "golpe", "frena", "rebota", "lineal", "salta")


class M(tuple):
    """Cómo queda un hueso respecto a la figura, y no al que lo sujeta."""

    def __new__(cls, *a):
        return super().__new__(cls, a)


# --- Cuentas -------------------------------------------------------------------------------------------------------------
def sueltos(m, cerca=(0, 0, 0)):
    """Los grados x, y, z de un giro, como los entiende giro(), lo más cerca posible de otros para que no dé vueltas de más."""
    x = math.degrees(math.asin(min(1, max(-1, -m[1, 2]))))
    if abs(m[1, 2]) > 0.99999:  # mirando justo hacia arriba o hacia abajo: los otros dos giros son el mismo
        z = cerca[2]
        y = math.degrees(math.atan2(-m[2, 0], m[0, 0])) + (z if x > 0 else -z)
    else:
        y, z = math.degrees(math.atan2(m[0, 2], m[2, 2])), math.degrees(math.atan2(m[1, 0], m[1, 1]))
    otras = [[a + 360 * round((b - a) / 360) for a, b in zip(q, cerca)] for q in ((x, y, z), (180 - x, y + 180, z + 180))]
    return np.array(min(otras, key=lambda q: sum(abs(a - b) for a, b in zip(q, cerca))))


def _cuaternion(m):
    k = np.array(((m[0, 0] - m[1, 1] - m[2, 2], 0, 0, 0), (m[0, 1] + m[1, 0], m[1, 1] - m[0, 0] - m[2, 2], 0, 0), (m[0, 2] + m[2, 0], m[1, 2] + m[2, 1], m[2, 2] - m[0, 0] - m[1, 1], 0),
                  (m[2, 1] - m[1, 2], m[0, 2] - m[2, 0], m[1, 0] - m[0, 1], m[0, 0] + m[1, 1] + m[2, 2])))
    return np.linalg.eigh(k)[1][:, -1]


def _matriz(q):
    x, y, z, w = q / np.linalg.norm(q)
    return np.array(((1 - 2 * (y * y + z * z), 2 * (x * y - z * w), 2 * (x * z + y * w)), (2 * (x * y + z * w), 1 - 2 * (x * x + z * z), 2 * (y * z - x * w)), (2 * (x * z - y * w), 2 * (y * z + x * w), 1 - 2 * (x * x + y * y))))


def _entre(a, b, t):
    """De un giro a otro, por el camino corto. Con t fuera de 0 a 1 se pasa."""
    a, b = _cuaternion(a), _cuaternion(b)
    d = a @ b
    if d < 0:
        b, d = -b, -d
    if d > 0.9999:
        return _matriz(a + (b - a) * t)
    w = math.acos(min(1, d))
    return _matriz((math.sin((1 - t) * w) * a + math.sin(t * w) * b) / math.sin(w))


def _marco(d, polo):
    d = d / np.linalg.norm(d)
    p = polo - d * (polo @ d)
    n = np.linalg.norm(p)
    p = p / n if n > 1e-6 else np.cross(d, (1, 0, 0))
    return np.stack((np.cross(d, p), d, p), 1)


def _llega(u, curva):
    if curva == "golpe":
        return u ** 2.6
    if curva == "frena":
        return 1 - (1 - u) ** 2.6
    if curva == "rebota":
        return 1 + 2.7 * (u - 1) ** 3 + 1.7 * (u - 1) ** 2
    if curva == "salta":
        return float(u >= 1)
    return u * u * (3 - 2 * u) if curva == "suave" else u


def _numeros(claves, t, vuelve):
    """Una medida a lo largo del tiempo. @param claves (momento, valor, curva) @param vuelve si al acabar empieza otra vez"""
    T = [c[0] for c in claves]
    if t <= T[0]:
        return np.array(claves[0][1], float)
    if t >= T[-1]:
        return np.array(claves[-1][1], float)
    i = max(k for k in range(len(T)) if T[k] <= t)
    (t0, a, _), (t1, b, curva) = claves[i], claves[i + 1]
    a, b, u = np.array(a, float), np.array(b, float), (t - t0) / (t1 - t0)
    if curva != "suave":
        return a + (b - a) * _llega(u, curva)

    def pendiente(k):
        """Cero en las puntas y donde cambia de sentido; si no, la que lleva."""
        if k in (0, len(claves) - 1):
            if not vuelve or claves[1][2] != "suave" or claves[-1][2] != "suave":
                return 0 * a
            antes, aqui, luego = claves[-2], claves[0], claves[1]
            ta, tl = antes[0] - claves[-1][0], luego[0] - claves[0][0]
        else:
            if claves[k][2] != "suave" or claves[k + 1][2] != "suave":
                return 0 * a
            antes, aqui, luego = claves[k - 1], claves[k], claves[k + 1]
            ta, tl = antes[0] - aqui[0], luego[0] - aqui[0]
        d0, d1 = (np.array(aqui[1], float) - antes[1]) / -ta, (np.array(luego[1], float) - aqui[1]) / tl
        return np.where(d0 * d1 > 0, 2 * d0 * d1 / np.where(d0 + d1 == 0, 1, d0 + d1), 0)

    h = t1 - t0
    return (2 * u**3 - 3 * u**2 + 1) * a + (u**3 - 2 * u**2 + u) * h * pendiente(i) + (3 * u**2 - 2 * u**3) * b + (u**3 - u**2) * h * pendiente(i + 1)


def recorre(hueso, puntos, ritmo=40):
    """Un tramo de `agarra` en el que la mano pasa por varios sitios de un hueso sin pararse en los de en medio. @param puntos [(segundo, sitio)]"""
    claves = [(t, p, "suave") for t, p in puntos]
    a, b = puntos[0][0], puntos[-1][0]
    return [(float(t), hueso, tuple(_numeros(claves, t, False)), 1.0, "lineal") for t in np.linspace(a, b, round((b - a) * ritmo) + 1)]


def _aligera(t, v, tolerancia):
    """Solo los momentos que hacen falta para que la línea recta entre ellos no se separe más que eso."""
    deja, pila = {0, len(t) - 1}, [(0, len(t) - 1)]
    while pila:
        a, b = pila.pop()
        if b - a < 2:
            continue
        r = v[a] + (v[b] - v[a]) * (t[a : b + 1] - t[a]) / (t[b] - t[a])
        k = int(np.argmax(np.abs(v[a : b + 1] - r)))
        if abs(v[a + k] - r[k]) > tolerancia:
            deja.add(a + k)
            pila += [(a, a + k), (a + k, b)]
    return sorted(deja)


# --- La figura -------------------------------------------------------------------------------------------------------------
class Figura:
    def __init__(self, nombre, escala=1.0, ancho=1.0, alto=2.0):
        """@param escala cuánto se amplía en el juego @param ancho, alto lo que ocupa, en bloques"""
        self.nombre, self.escala, self.ancho, self.alto = nombre, escala, ancho, alto
        self.huesos, self.patas, self.piezas, self.gestos, self.marchas, self.ondas, self.muelles, self.mirada, self.valores = {}, {}, [], {}, [], [], [], [], {}
        self.lejos = {}

    def hueso(self, nombre, de, eje, reposo=(0, 0, 0), cuelga=None):
        """@param de el hueso que lo sujeta, ya puesto, o None @param reposo sus grados cuando no hace nada
        @param cuelga si se mueve por inercia: dict(largo=(0, -10, 0), fuerza=60, freno=7, peso=0.5). largo: hacia dónde cae; fuerza: cuánto tira hacia su postura; peso: de 0 a 1, cuánto lo endereza la gravedad; suelo: a qué altura se para;
        delante: ((hueso, grueso), …), las rodillas que empujan un faldón que cuelga por delante, con lo que abulta cada una; detras, lo mismo para uno que cuelga por detrás"""
        self.huesos[nombre] = dict(de=de, eje=np.array(eje, float), reposo=np.array(reposo, float), cuelga=cuelga)
        return self

    def pata(self, pie, muslo, pierna, dobla=(0, 0, -1), planta=True):
        """El muslo y la pierna se doblan solos para que el pie (o la mano) llegue a su sitio. @param dobla hacia dónde va la rodilla o el codo @param planta si se queda donde está mientras no se diga otra cosa"""
        self.patas[pie] = dict(muslo=muslo, pierna=pierna, dobla=np.array(dobla, float), planta=planta)
        return self

    def pieza(self, hueso, modelo, centro=(0, 0, 0)):
        self.piezas.append(dict(hueso=hueso, modelo=modelo, centro=np.array(centro, float)))
        return self

    def onda(self, hueso, canal, amplitud, hz, fase=0.0, cuando="siempre"):
        assert canal in CANALES and (cuando in ("siempre", "quieto", "anda") or cuando in self.valores), (canal, cuando)
        self.ondas.append(dict(hueso=hueso, canal=canal, amplitud=amplitud, hz=hz, fase=fase, cuando=cuando))
        return self

    def valor(self, nombre, claves):
        """Algo que el servidor gradúa de 0 a 1 mientras hace lo que sea, como hincharse. @param claves [(cuánto, postura, curva)]. Una onda puede llevar su nombre en `cuando`: entonces se nota tanto como él"""
        self.valores[nombre] = list(claves)
        return self

    def muelle(self, hueso, canal, fuerza=40, freno=6, frente=0, lado=0, giro=0, sube=0, tope=60):
        """@param frente, lado, sube grados por cada bloque por segundo @param giro grados por cada 100 grados por segundo"""
        self.muelles.append(dict(hueso=hueso, canal=canal, fuerza=fuerza, freno=freno, frente=frente, lado=lado, giro=giro, sube=sube, tope=tope))
        return self

    def mira(self, hueso, parte, tope_x=40, tope_y=60):
        """Ese hueso se vuelve hacia quien mira la criatura. @param parte de 0 a 1, cuánto pone él"""
        self.mirada.append(dict(hueso=hueso, parte=parte, tope=(tope_x, tope_y)))
        return self

    def gesto(self, nombre, claves, marcas=None, bucle=False, entra=0.12, anda=0.0, ondas=1.0, mirada=1.0, agarra=None, retraso=None, suma=False, planta=None):
        """@param claves [(segundo, postura, curva)], la curva, si no es «suave» @param marcas momentos que lee el servidor: {"golpe": 0.42} @param entra lo que tarda en llegar desde lo que estuviera haciendo
        @param anda de 0 a 1, cuánto se ve la marcha mientras tanto (las patas dejan de estar plantadas) @param ondas, mirada lo mismo con las ondas y la mirada
        @param agarra pie o mano -> (hueso, punto) o [(segundo, hueso, punto, cuánto[, curva])]: esa mano va cogida a ese punto y pasa de uno a otro (`recorre`, si no debe pararse en cada uno); con hueso None, el punto es de la figura @param retraso hueso -> segundos que llega tarde @param suma si se añade a lo que esté haciendo, como encajar un golpe
        @param planta si las patas que no se mencionan se quedan en el suelo; de serie, sí, salvo que se ande o se sume"""
        planta = not suma and anda < 0.5 if planta is None else planta
        self.gestos[nombre] = dict(claves=claves, marcas=marcas or {}, bucle=bucle, entra=entra, anda=anda, ondas=ondas, mirada=mirada, agarra=agarra or {}, retraso=retraso or {}, suma=suma, planta=planta)
        return self

    def marcha(self, nombre, zancada, velocidad=0, pies=None, claves=(), rumbo="frente", alto=3.0, apoyo=0.6, punta=18, retraso=None):
        """@param zancada lo que avanza en un ciclo, en píxeles del modelo (en «giro», grados) @param velocidad a cuántos bloques por segundo va así (en «giro», grados por segundo) @param pies pie -> en qué parte del ciclo pisa, de 0 a 1
        @param claves posturas del cuerpo a lo largo del ciclo, de 0 a 1 @param alto cuánto levanta el pie @param apoyo parte del ciclo que está en el suelo @param punta grados que levanta la puntera"""
        self.marchas.append(dict(nombre=nombre, zancada=zancada, velocidad=velocidad, pies=pies or {}, claves=list(claves) or [(0, {}), (1, {})], rumbo=rumbo, alto=alto, apoyo=apoyo, punta=punta, retraso=retraso or {}))
        return self

    # --- Colocar ---------------------------------------------------------------------------------------------------------
    def poner(self, grados=None, sitios=None, tallas=None):
        """hueso -> (articulación, giro, tamaño) respecto a la figura. @param grados, sitios, tallas lo que tiene cada hueso de verdad, reposo incluido"""
        salen = {}
        for n, h in self.huesos.items():
            o, m, k = salen[h["de"]] if h["de"] else (np.zeros(3), np.eye(3), 1.0)
            g = h["reposo"] if grados is None or n not in grados else grados[n]
            s = h["eje"] if sitios is None or n not in sitios else h["eje"] + sitios[n]
            salen[n] = o + m @ s * k, m @ giro(*g), k * (1.0 if tallas is None else tallas.get(n, 1.0))
        return salen

    def _pistas(self, claves, retraso):
        """Lo mismo, por hueso: hueso -> {"giro" | "mundo" | "sitio" | "talla": [(momento, valor, curva)]}."""
        pistas = {}
        for c in claves:
            t, postura, curva = c[0], c[1], c[2] if len(c) > 2 else "suave"
            assert curva in CURVAS, curva
            for n, p in postura.items():
                assert (n[1:] in self.patas if n[0] == "@" else n in self.huesos), f"{self.nombre}: no existe {n}"
                p = dict(p) if isinstance(p, dict) else {"sitio" if n[0] == "@" else "giro": p}
                if "en" in p:
                    p["sitio"] = np.array(p.pop("en"), float) - self.poner()[n[1:]][0]
                for que, v in p.items():
                    q = "mundo" if isinstance(v, M) else que
                    pistas.setdefault(n, {}).setdefault("giro" if q == "mundo" else q, []).append((t, v, curva))
        fin = claves[-1][0]
        for n, p in pistas.items():
            for que, l in p.items():
                nada = 1.0 if que == "talla" else self.huesos[n]["cuelga"]["peso"] if que == "peso" else self.patas[n[1:]]["dobla"] if que == "codo" else (0, 0, 0)
                # Antes de la primera vez que se menciona está en reposo; después de la última, como quedó.
                if l[0][0] > claves[0][0]:
                    l.insert(0, (claves[0][0], nada, "suave"))
                if l[-1][0] < fin:
                    l.append((fin, l[-1][1], "suave"))
                d = retraso.get(n, 0)
                if d:
                    p[que] = [l[0]] + [(min(t + d, fin) if t > l[0][0] else t, v, c) for t, v, c in l[1:]]
        return pistas

    def _preparar(self, claves, vuelve, agarra=None, retraso=None, planta=True, pasos=None):
        """Las muestras de un gesto o de una marcha: momentos y, por hueso, sus siete canales respecto al reposo."""
        pistas = self._pistas(claves, retraso or {})
        fin = claves[-1][0]
        n = max(2, round(fin * MUESTRAS) + 1)
        T = np.linspace(0, fin, n)
        reposo = self.poner()
        pies = {p: q for p, q in self.patas.items() if (planta and q["planta"]) or "@" + p in pistas or p in (agarra or {}) or p in (pasos or {})}
        cadena = {h for p, q in pies.items() for h in (q["muslo"], q["pierna"], p)}
        orden = list(self.huesos)
        antes = {h: self.huesos[h]["reposo"].copy() for h in orden}
        sale = {h: np.zeros((n, 7)) for h in orden}
        # Las orientaciones respecto a la figura, clave a clave.
        mundo = {}
        for h, p in pistas.items():
            if h[0] != "@" and any(isinstance(v, M) for _, v, _ in p.get("giro", ())):
                mundo[h] = [(t, v, c) for t, v, c in p["giro"]]
        pesos = {h: dict(p=None, v=np.zeros(3)) for h in orden if self.huesos[h]["cuelga"]}
        vueltas = 3 if vuelve and pesos else 1

        def coloca(t, hasta=None):
            """Todos los huesos en ese momento. hasta: para saber dónde queda uno sin resolver los que dependen de él."""
            locales, salen = {}, {}
            for h in orden:
                if h == hasta:
                    break
                d = self.huesos[h]
                o, m, k = salen[d["de"]] if d["de"] else (np.zeros(3), np.eye(3), 1.0)
                p = pistas.get(h, {})
                s = _numeros(p["sitio"], t, vuelve) if "sitio" in p else np.zeros(3)
                z = float(_numeros(p["talla"], t, vuelve)) if "talla" in p else 1.0
                donde = o + m @ (d["eje"] + s) * k
                if h in mundo:
                    l = m.T @ self._orienta(mundo[h], h, t, lambda q: coloca(q, h)[1][d["de"]][1] if d["de"] else np.eye(3))
                elif "giro" in p:
                    l = giro(*(d["reposo"] + _numeros(p["giro"], t, vuelve)))
                else:
                    l = giro(*d["reposo"])
                locales[h], salen[h] = [l, s, z], (donde, m @ l, k * z)
            return locales, salen

        for v in range(vueltas):
            for i, t in enumerate(T):
                locales, salen = coloca(t)
                for h in orden:
                    d = self.huesos[h]
                    o, m, k = salen[d["de"]] if d["de"] else (np.zeros(3), np.eye(3), 1.0)
                    if h in mundo:  # el que lo sujeta puede haberse doblado
                        locales[h][0] = m.T @ self._orienta(mundo[h], h, t, lambda q, m=m: m)
                    l, s, z = locales[h]
                    donde, g = o + m @ (d["eje"] + s) * k, m @ l
                    for p, q in pies.items():
                        if q["muslo"] == h:
                            self._dobla(p, q, t, pistas, agarra or {}, pasos or {}, reposo, salen, locales, donde, m, g, k, vuelve)
                            g = m @ locales[h][0]
                    if h in pesos:
                        c = d["cuelga"]
                        if "peso" in pistas.get(h, {}):
                            p = float(_numeros(pistas[h]["peso"], t, vuelve))
                            c = {**c, "peso": p, "fuerza": c["fuerza"] * (1 + 7 * max(0, c["peso"] - p))}
                        topes = [(salen[r][0], grueso * k) for r, grueso in c.get("detras", c.get("delante", ()))]
                        g = self._cae(pesos[h], c, donde, g, k, 1 / MUESTRAS, v == 0 and i == 0, m @ (0, 0, 1.0 if "detras" in c else -1.0), topes)
                        locales[h][0] = m.T @ g
                    salen[h] = donde, g, k * z
                if v == vueltas - 1:
                    for h in orden:
                        l, s, z = locales[h]
                        antes[h] = sueltos(l, antes[h])
                        sale[h][i, :3], sale[h][i, 3:6], sale[h][i, 6] = antes[h] - self.huesos[h]["reposo"], s, z - 1
        if vuelve:  # que el final case con el principio
            for h in orden:
                sale[h][:, :3] += np.linspace(0, 1, n)[:, None] * ((sale[h][0, :3] - sale[h][-1, :3] + 180) % 360 - 180)
                sale[h][:, 3:] += np.linspace(0, 1, n)[:, None] * (sale[h][0, 3:] - sale[h][-1, 3:])
        return T, sale

    def _orienta(self, claves, h, t, padre):
        """Entre orientaciones respecto a la figura. Las que se hayan dado respecto al padre se pasan antes a la figura."""
        i = max([k for k in range(len(claves)) if claves[k][0] <= t] or [0])
        j = min(i + 1, len(claves) - 1)

        def una(c):
            return giro(*c[1]) if isinstance(c[1], M) else padre(c[0]) @ giro(*(self.huesos[h]["reposo"] + np.array(c[1], float)))

        a, b = claves[i], claves[j]
        if i == j or b[0] == a[0]:
            return una(a)
        return _entre(una(a), una(b), _llega((t - a[0]) / (b[0] - a[0]), b[2]))

    def _dobla(self, pie, q, t, pistas, agarra, pasos, reposo, salen, locales, donde, m, g, k, vuelve):
        muslo, pierna = q["muslo"], q["pierna"]
        a, b = self.huesos[pierna]["eje"] * k, self.huesos[pie]["eje"] * k
        va, mira = reposo[pie][0].copy(), reposo[pie][1]
        p = pistas.get("@" + pie, {})
        if "sitio" in p:
            va = va + _numeros(p["sitio"], t, vuelve)
        if "giro" in p:
            mira = giro(*_numeros(p["giro"], t, vuelve)) @ mira
        if pie in pasos:
            s, punta = pasos[pie](t)
            va, mira = va + s, giro(punta) @ mira
        cuanto = 1.0
        if pie in agarra:
            l = agarra[pie] if isinstance(agarra[pie], list) else [(0, *agarra[pie], 1.0)]
            i = max([x for x in range(len(l)) if l[x][0] <= t] or [0])
            j = min(i + 1, len(l) - 1)

            def punto(c):
                o, r, e = salen[c[1]] if c[1] else (np.zeros(3), np.eye(3), 1.0)
                return o + r @ np.array(c[2], float) * e

            u = 0.0 if i == j else _llega(min(1.0, max(0.0, (t - l[i][0]) / (l[j][0] - l[i][0]))), l[j][4] if len(l[j]) > 4 else "suave")
            cuanto = l[i][3] + (l[j][3] - l[i][3]) * u
            va = punto(l[i]) * (1 - u) + punto(l[j]) * u
            mira = None
        # Dónde estaría sin doblar nada, por si solo va cogido a medias.
        suelto = donde + g @ (a + locales[pierna][0] @ b)
        va = suelto + (va - suelto) * cuanto
        la, lb = np.linalg.norm(a), np.linalg.norm(b)
        d = va - donde
        largo = min(max(np.linalg.norm(d), abs(la - lb) + 1e-3), (la + lb) * 0.9995)
        # Una mano que no llega se estira poco a poco, sin el tirón del brazo recto. Solo se avisa si suelta lo que agarra.
        blando = (la + lb) * 0.93
        if not q["planta"] and np.linalg.norm(d) > blando:
            r = (la + lb) * 0.9995 - blando
            largo = blando + r * (1 - math.exp((blando - np.linalg.norm(d)) / r))
        if q["planta"] or pie in agarra:
            self.lejos[pie] = max(self.lejos.get(pie, 0), np.linalg.norm(d) - la - lb)
        d = d / max(np.linalg.norm(d), 1e-9)
        polo = m @ (_numeros(p["codo"], t, vuelve) if "codo" in p else q["dobla"])
        polo = polo - d * (polo @ d)
        polo /= max(np.linalg.norm(polo), 1e-9)
        cos = (la * la + largo * largo - lb * lb) / (2 * la * largo)
        codo = donde + d * la * cos + polo * la * math.sqrt(max(0, 1 - cos * cos))
        final = donde + d * largo
        # El eje de la rodilla es el mismo para los dos huesos: si no, con el pie casi debajo de la cadera, darían media vuelta sobre sí mismos.
        eje = np.cross(d, polo)
        r1 = _marco(codo - donde, np.cross(eje, codo - donde)) @ _marco(a, q["dobla"]).T
        r2 = _marco(final - codo, np.cross(eje, final - codo)) @ _marco(b, q["dobla"]).T
        locales[muslo][0], locales[pierna][0] = m.T @ r1, r1.T @ r2
        if mira is not None:
            locales[pie][0] = r2.T @ mira

    @staticmethod
    def _cae(e, c, donde, g, k, dt, nace, frente, topes):
        """Un peso al final de lo que cuelga: tira hacia su postura y hacia abajo, y llega tarde. @param frente hacia dónde lo empujan las rodillas @param topes lo que lo empuja: (dónde está, cuánto abulta)"""
        largo = np.array(c["largo"], float) * k
        n = np.linalg.norm(largo)
        u = g @ largo / n
        peso = c.get("peso", 0.5)
        w = u * (1 - peso) + np.array((0, -1, 0)) * peso
        w = w / max(np.linalg.norm(w), 1e-6) * n
        if nace or e["p"] is None:
            e["p"], e["antes"] = donde + w, donde
        # Cuánto lo echan hacia delante las rodillas, desde la vertical.
        empuja = None
        if topes:
            frente = frente * (1, 0, 1)
            frente = frente / max(np.linalg.norm(frente), 1e-6)
            empuja = max(math.atan2((q - donde) @ frente + grueso, max(donde[1] - q[1], 1.0)) for q, grueso in topes)
        for _ in range(4):
            e["v"] += (c.get("fuerza", 60) * (donde + w - e["p"]) - c.get("freno", 7) * (e["v"] - (donde - e["antes"]) / dt * c.get("sigue", 0.35))) * dt / 4
            e["p"] = e["p"] + e["v"] * dt / 4
            d = e["p"] - donde
            r = np.linalg.norm(d)
            d = d / max(r, 1e-6)
            if empuja is not None and math.atan2(d @ frente, -d[1]) < empuja:
                lado = d - frente * (d @ frente) - np.array((0, d[1], 0))
                d = lado + math.hypot(d @ frente, d[1]) * (math.sin(empuja) * frente - np.array((0, math.cos(empuja), 0)))
                e["v"] = e["v"] - frente * min(0.0, e["v"] @ frente)
            e["p"] = donde + d * n
            e["v"] -= d * (e["v"] @ d)
            if "suelo" in c and e["p"][1] < c["suelo"]:  # se queda encima, tan lejos como le deja lo que lo sujeta
                hunde = min(1.0, max(-1.0, (c["suelo"] - donde[1]) / n))
                h = d * (1, 0, 1)
                h = h / np.linalg.norm(h) if np.linalg.norm(h) > 1e-3 else np.array((0, 0, -1.0))
                d = h * math.sqrt(1 - hunde * hunde) + np.array((0, hunde, 0))
                e["p"] = donde + d * n
                e["v"] = e["v"] * (0.8, -0.25, 0.8)
        e["antes"] = donde
        eje = np.cross(u, d)
        s = np.linalg.norm(eje)
        if s < 1e-6:
            return g
        a, x = math.atan2(s, u @ d), eje / s
        K = np.array(((0, -x[2], x[1]), (x[2], 0, -x[0]), (-x[1], x[0], 0)))
        return (np.eye(3) + math.sin(a) * K + (1 - math.cos(a)) * K @ K) @ g

    # --- Lo que se guarda ------------------------------------------------------------------------------------------------
    def _guardable(self, T, sale):
        """[hueso, canal, momentos, valores] de lo que se mueve, con las muestras justas."""
        l = []
        for i, h in enumerate(self.huesos):
            for c in range(7):
                v = sale[h][:, c]
                if np.abs(v).max() < TOLERANCIA[c] / 2:
                    continue
                k = _aligera(T, v, TOLERANCIA[c])
                l.append([i, c, [round(float(T[j]), 4) for j in k], [round(float(v[j]), 3 if c == 6 else 2) for j in k]])
        return l

    def _casa(self, sale, guia):
        """Un mismo giro se escribe de dos maneras y con vueltas de más. Las marchas se mezclan sumando grados: todas, de la manera más parecida a la de reposo."""
        for h, g in guia.items():
            r = self.huesos[h]["reposo"]
            a = sale[h][:, :3] + r
            formas = [q - 360 * np.round((q.mean(0) - g) / 360) for q in (a, a * (-1, 1, 1) + 180)]
            sale[h][:, :3] = min(formas, key=lambda q: np.abs(q.mean(0) - g).sum()) - r

    def _avisa(self, que):
        """Un pie que no llega a donde se le manda patina, y una mano suelta lo que agarra."""
        l = [f"{p}, {d:.1f}" for p, d in self.lejos.items() if d > 0.6]
        if l:
            print(f"  {self.nombre}, {que}: no llegan, en píxeles: {'; '.join(l)}")

    def _pasos(self, q):
        """Por dónde va cada pie en una marcha."""
        def uno(pie, fase):
            o = self.poner()[pie][0]
            largo, apoyo = q["zancada"] * q["apoyo"], q["apoyo"]

            def f(t):
                u = (t - fase) % 1
                if u < apoyo:
                    k, sube, punta = 0.5 - u / apoyo, 0, 0
                    w = u / apoyo
                    punta = q["punta"] * 0.6 * max(0, 1 - w * 6) - q["punta"] * max(0, w - 0.75) * 4
                else:
                    w = (u - apoyo) / (1 - apoyo)
                    s = w * w * (3 - 2 * w)
                    k, sube = s - 0.5, math.sin(math.pi * w ** 0.85) * q["alto"]
                    punta = -q["punta"] * (1 - w) ** 2 * 1.0 + q["punta"] * 0.6 * w * w
                if q["rumbo"] == "giro":
                    a = giro(0, k * largo) @ o
                    return a - o + (0, sube, 0), 0
                return (np.array((0, sube, -k * largo)), punta) if q["rumbo"] == "frente" else (np.array((-k * largo, sube, 0)), 0)

            return f

        return {p: uno(p, fase) for p, fase in q["pies"].items()}

    def datos(self):
        """Lo que leen el juego y la vista previa."""
        if getattr(self, "_datos", None):
            return self._datos
        nombres = list(self.huesos)
        gestos, marchas = {}, []
        for n, g in self.gestos.items():
            self.lejos = {}
            T, s = self._preparar(g["claves"], g["bucle"], g["agarra"], g["retraso"], planta=g["planta"])
            self._avisa(n)
            gestos[n] = dict(dura=round(float(T[-1]), 3), bucle=g["bucle"], entra=g["entra"], anda=g["anda"], ondas=g["ondas"], mirada=g["mirada"], suma=g["suma"], marcas=g["marcas"], pistas=self._guardable(T, s))
        guia = {h: q["reposo"] for h, q in self.huesos.items()}
        for q in sorted(self.marchas, key=lambda q: q["rumbo"] != "quieto"):
            self.lejos = {}
            # Con lo que dura de verdad, para que la inercia sea la que toca.
            dura = q["zancada"] if q["rumbo"] == "quieto" else q["zancada"] / q["velocidad"] * (1 if q["rumbo"] == "giro" else self.escala / 16)
            pasos = {p: (lambda t, f=f: f(t / dura)) for p, f in self._pasos(q).items()}
            T, s = self._preparar([(c[0] * dura, *c[1:]) for c in q["claves"]], True, retraso=q["retraso"], pasos=pasos)
            T = T / dura
            self._avisa(q["nombre"])
            self._casa(s, guia)
            if q["rumbo"] == "quieto":
                guia = {h: s[h][:, :3].mean(0) + d["reposo"] for h, d in self.huesos.items()}
            marchas.append(dict(nombre=q["nombre"], rumbo=q["rumbo"], zancada=round(q["zancada"] if q["rumbo"] in ("giro", "quieto") else q["zancada"] * self.escala / 16, 3), velocidad=q["velocidad"], pistas=self._guardable(T, s)))
        orden = [q["nombre"] for q in self.marchas]
        marchas.sort(key=lambda m: orden.index(m["nombre"]))
        valores = {n: self._guardable(*self._preparar(c, False, planta=False)) for n, c in self.valores.items()}
        r = lambda v: [round(float(x), 3) for x in v]
        self._datos = dict(
            escala=self.escala, ancho=self.ancho, alto=self.alto,
            huesos=[dict(nombre=n, de=nombres.index(h["de"]) if h["de"] else -1, eje=r(h["eje"]), reposo=r(h["reposo"])) for n, h in self.huesos.items()],
            piezas=[dict(modelo=p["modelo"], hueso=nombres.index(p["hueso"]), centro=r(p["centro"])) for p in self.piezas],
            gestos=gestos, marchas=marchas, valores=valores,
            ondas=[{**o, "hueso": nombres.index(o["hueso"]), "canal": CANALES.index(o["canal"])} for o in self.ondas],
            muelles=[{**o, "hueso": nombres.index(o["hueso"]), "canal": CANALES.index(o["canal"])} for o in self.muelles],
            mirada=[{**o, "hueso": nombres.index(o["hueso"])} for o in self.mirada])
        return self._datos

    def guardar(self):
        f = RES.parent.parent / f"calvoscraft/esqueletos/{self.nombre}.json"
        f.parent.mkdir(parents=True, exist_ok=True)
        f.write_text(json.dumps(self.datos(), separators=(",", ":"), ensure_ascii=False) + "\n")
        return f

    # --- Vista previa ----------------------------------------------------------------------------------------------------
    def ver(self, modelos, carpeta, escena=None, gestos=None, t=5.2, medida=(520, 500), centro=None, giro_y=28, fps=30, hojas=True):
        """Un vídeo y una hoja de fotogramas por gesto. @param modelos modelo -> lista de caras de un Liso ya tallado @param gestos cuáles; también valen «anda», «lado» y «giro»"""
        from PIL import Image

        from camara import Camara, Modelo, video

        carpeta = Path(carpeta)
        carpeta.mkdir(parents=True, exist_ok=True)
        cam = Camara({n: Modelo(c) for n, c in modelos.items()})
        centro = centro or (0, self.alto * 16 / self.escala / 2 * 1.08, 0)
        for g in gestos or [*self.gestos, *dict.fromkeys(m["rumbo"] for m in self.marchas)]:
            v, fotos = Viva(self), []
            marcha = next((m for m in self.marchas if m["rumbo"] == g), None)
            if marcha:
                v.velocidad = {"frente": (marcha["velocidad"], 0, 0), "lado": (0, marcha["velocidad"], 0), "giro": (0, 0, marcha["velocidad"]), "quieto": (0, 0, 0)}[g]
                dura = marcha["zancada"] if g == "quieto" else 2.4
                for _ in range(20):
                    v.avanza(1 / fps)
            else:
                dura = self.datos()["gestos"][g]["dura"] * (2 if self.gestos[g]["bucle"] else 1) + (0 if self.gestos[g]["bucle"] else 0.35)
                v.avanza(1 / fps)
                v.toca(g)
            suelo = np.zeros(2)
            for _ in range(round(dura * fps)):
                v.avanza(1 / fps)
                suelo += np.array((v.velocidad[1], v.velocidad[0])) / fps * 16 / self.escala
                fotos.append(cam.foto(v.piezas(), giro_y, 8, centro, t, medida, suelo))
            video(carpeta / f"{self.nombre}-{g}.mp4", fotos, fps)
            if hojas:
                k = np.linspace(0, len(fotos) - 1, 10).round().astype(int)
                h = Image.new("RGB", (medida[0] * 5, medida[1] * 2))
                for i, j in enumerate(k):
                    h.paste(fotos[j], (i % 5 * medida[0], i // 5 * medida[1]))
                h.resize((h.width * 2 // 3, h.height * 2 // 3), Image.LANCZOS).save(carpeta / f"{self.nombre}-{g}.jpg", quality=85)


class Viva:
    """Una figura en marcha, con las mismas cuentas que Esqueleto.java. velocidad: bloques por segundo hacia delante y hacia su izquierda, y grados por segundo."""

    def __init__(self, f):
        self.f, self.d = f, f.datos()
        self.n = len(self.d["huesos"])
        self.valores = dict.fromkeys(self.d["valores"], 0.0)
        self.velocidad, self.mirada, self.sube = (0.0, 0.0, 0.0), (0.0, 0.0), 0.0
        self.t, self.fase, self.peso = 0.0, {}, {}
        self.gesto, self.va, self.ritmo, self.antes, self.mezcla = None, 0.0, 1.0, None, 1.0
        self.sumas, self.anda, self.capas = [], 0.0, [0.0, 1.0, 1.0]
        self.muelles = [[0.0, 0.0] for _ in self.d["muelles"]]
        self.ultima = None

    def toca(self, gesto, ritmo=1.0):
        g = self.d["gestos"].get(gesto)
        if g and g["suma"]:
            self.sumas.append([g, 0.0])
            return
        self.antes, self.mezcla = self.ultima, 0.0
        self.gesto, self.va, self.ritmo = g, 0.0, ritmo

    @staticmethod
    def _lee(pistas, t, peso, sale):
        for h, c, T, V in pistas:
            sale[h, c] += np.interp(t, T, V) * peso

    def avanza(self, dt):
        """Pasa ese tiempo y calcula la postura."""
        self.t += dt
        v = dict(frente=self.velocidad[0], lado=self.velocidad[1], giro=self.velocidad[2])
        cuanto = {}
        for r, x in v.items():
            l = sorted((m for m in self.d["marchas"] if m["rumbo"] == r), key=lambda m: m["velocidad"])
            if not l:
                continue
            a = abs(x)
            pesos = [0.0] * len(l)
            if a <= l[0]["velocidad"]:
                pesos[0] = min(1, a / (l[0]["velocidad"] * 0.4))
            elif a >= l[-1]["velocidad"]:
                pesos[-1] = 1
            else:
                i = next(k for k in range(len(l)) if l[k]["velocidad"] >= a)
                u = (a - l[i - 1]["velocidad"]) / (l[i]["velocidad"] - l[i - 1]["velocidad"])
                pesos[i - 1], pesos[i] = 1 - u, u
            total = sum(pesos)
            zancada = sum(p * m["zancada"] for p, m in zip(pesos, l)) / total if total > 0 else l[0]["zancada"]
            self.fase[r] = (self.fase.get(r, 0) + x * dt / zancada) % 1
            for p, m in zip(pesos, l):
                cuanto[m["nombre"]] = p
        total = sum(cuanto.values())
        suave = 1 - math.exp(-9 * dt)
        for m in self.d["marchas"]:
            n = m["nombre"]
            if m["rumbo"] == "quieto":
                continue
            va = cuanto.get(n, 0) / max(1, total)
            self.peso[n] = self.peso.get(n, 0) + (va - self.peso.get(n, 0)) * suave
        self.anda = min(1, sum(self.peso[m["nombre"]] for m in self.d["marchas"] if m["rumbo"] != "quieto"))
        for m in self.d["marchas"]:
            if m["rumbo"] == "quieto":
                self.peso[m["nombre"]] = 1 - self.anda
                self.fase["quieto"] = (self.fase.get("quieto", 0) + dt / m["zancada"]) % 1
        g = self.gesto
        meta = (g["anda"], g["ondas"], g["mirada"]) if g else (1.0, 1.0, 1.0)
        entra = g["entra"] if g else 0.2
        rapido = 1 - math.exp(-dt * 3 / max(entra, 0.02))
        self.capas = [a + (b - a) * rapido for a, b in zip(self.capas, meta)]
        e = np.zeros((self.n, 7))
        if g:
            self.va += dt * self.ritmo
            self._lee(g["pistas"], self.va % g["dura"] if g["bucle"] else min(self.va, g["dura"]), 1, e)
        for m in self.d["marchas"]:
            p = self.peso[m["nombre"]] * self.capas[0]
            if p > 0.002:
                self._lee(m["pistas"], self.fase.get(m["rumbo"], 0), p, e)
        for s in list(self.sumas):
            s[1] += dt
            if s[1] >= s[0]["dura"]:
                self.sumas.remove(s)
            else:
                self._lee(s[0]["pistas"], s[1], 1, e)
        for n, pistas in self.d["valores"].items():
            if self.valores[n] > 0.002:
                self._lee(pistas, self.valores[n], 1, e)
        for o in self.d["ondas"]:
            p = {"siempre": 1, "quieto": 1 - self.anda, "anda": self.anda, **self.valores}[o["cuando"]] * self.capas[1]
            e[o["hueso"], o["canal"]] += p * o["amplitud"] * math.sin(2 * math.pi * (o["hz"] * self.t + o["fase"]))
        for q, s in zip(self.d["muelles"], self.muelles):
            meta = max(-q["tope"], min(q["tope"], q["frente"] * v["frente"] + q["lado"] * v["lado"] + q["giro"] * v["giro"] / 100 + q["sube"] * self.sube))
            pasos = max(2, math.ceil(dt / 0.02))
            for _ in range(pasos):
                s[1] += (q["fuerza"] * (meta - s[0]) - q["freno"] * s[1]) * dt / pasos
                s[0] += s[1] * dt / pasos
            e[q["hueso"], q["canal"]] += s[0]
        for q in self.d["mirada"]:
            e[q["hueso"], 0] += max(-q["tope"][0], min(q["tope"][0], self.mirada[1] * q["parte"])) * self.capas[2]
            e[q["hueso"], 1] += max(-q["tope"][1], min(q["tope"][1], self.mirada[0] * q["parte"])) * self.capas[2]
        locales = [(giro(*(np.array(h["reposo"]) + e[i, :3])), np.array(h["eje"]) + e[i, 3:6], 1 + e[i, 6]) for i, h in enumerate(self.d["huesos"])]
        if self.mezcla < 1 and self.antes:
            self.mezcla = min(1, self.mezcla + dt / max(entra, 0.02))
            u = self.mezcla * self.mezcla * (3 - 2 * self.mezcla)
            locales = [(_entre(a[0], b[0], u), a[1] + (b[1] - a[1]) * u, a[2] + (b[2] - a[2]) * u) for a, b in zip(self.antes, locales)]
        self.ultima = locales

    def huesos(self):
        salen = []
        for h, (r, o, k) in zip(self.d["huesos"], self.ultima):
            m = np.eye(4)
            m[:3, :3], m[:3, 3] = r * k, o
            salen.append(m if h["de"] < 0 else salen[h["de"]] @ m)
        return salen

    def piezas(self):
        h = self.huesos()
        salen = []
        for p in self.d["piezas"]:
            m = np.eye(4)
            m[:3, 3] = p["centro"]
            salen.append((p["modelo"], h[p["hueso"]] @ m))
        return salen
