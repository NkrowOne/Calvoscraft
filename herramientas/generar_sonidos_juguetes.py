#!/usr/bin/env python3
"""Los sonidos de los juguetes del bazar (Suelto.java), calculados desde cero: sin muestras ni grabaciones de nadie, y con melodías propias.

  python3 herramientas/generar_sonidos_juguetes.py               escribe los .ogg y sus entradas en las listas de Java y de Bedrock (hace falta ffmpeg)
  python3 herramientas/generar_sonidos_juguetes.py --oir a.wav   todos seguidos, para escucharlos

En las listas solo toca lo que empieza por «juguete.».
«tiovivo», «disco» y «platillo» se repiten sin corte: duran lo que dice VUELTAS, y el servidor los vuelve a empezar con esa misma cuenta.
"""
import json
import re
import subprocess
import sys
import wave

import numpy as np

from generar_sonidos_suerte import BEDROCK, HZ, JAVA, RAIZ, apaga, campana, filtra, hz, onda, t

AZAR = np.random.default_rng(12)
#: Hasta dónde se oye cada uno, en bloques. Sin decir nada, 16.
LEJOS = {"tiovivo": 24, "disco": 24, "platillo": 20}
_codigo = (RAIZ / "mod/src/main/java/gg/calvos/craft/juego/Suelto.java")
#: En tics. Las lee del servidor, para que no se puedan separar.
VUELTAS = {n: int(v) for n, v in re.findall(r'"(\w+)", (\d+)', re.search(r"VUELTAS = Map\.of\((.+?)\);", _codigo.read_text())[1])} if _codigo.exists() else {"tiovivo": 480, "disco": 320, "platillo": 80}


def ruido(s, bajo=0, alto=20000):
    return filtra(AZAR.uniform(-1, 1, int(HZ * s)), bajo, alto)


class Pista:
    """Una mezcla. En las que se repiten, lo que sobra por el final suena al principio."""
    def __init__(self, s, vuelve=False):
        self.x, self.vuelve = np.zeros(int(round(HZ * s))), vuelve

    def pon(self, cuando, x, k=1.0):
        i = np.arange(len(x)) + int(round(cuando * HZ))
        if self.vuelve:
            np.add.at(self.x, i % len(self.x), x * k)
        else:
            i = i[i < len(self.x)]
            self.x[i] += x[: len(i)] * k
        return self


def fase(f):
    return 2 * np.pi * np.cumsum(f) / HZ


def sube(q, a, b):
    """Entra en a segundos y se apaga en los últimos b."""
    return np.clip(q / a, 0, 1) * np.clip((q[-1] - q) / b, 0, 1)


# --- Efectos -------------------------------------------------------------------------------------------------------------

def pedo(toma):
    """Goma que aletea: golpes de aire muy seguidos, que tiemblan y cambian de altura."""
    dura, grave, agudo, cae = ((.75, 92, 128, -.5), (1.35, 70, 104, .35), (.62, 128, 210, .9))[toma]
    q = t(dura); u = q / dura
    f = grave + (agudo - grave) * np.clip(np.sin(u * np.pi * 1.15 + .25), 0, 1) + cae * 60 * (u - .5)
    f *= 1 + .10 * np.interp(q, np.arange(0, dura + .05, .035), AZAR.normal(size=len(np.arange(0, dura + .05, .035))))
    p = (fase(f) / (2 * np.pi)) % 1
    golpe = np.where(p < .38, np.clip(np.sin(p / .38 * np.pi), 0, 1) ** 1.6, -.32 * np.sin((p - .38) / .62 * np.pi))
    x = golpe * (1 + .45 * filtra(AZAR.uniform(-1, 1, len(q)), 0, 60) * 6) + golpe.clip(0) * AZAR.uniform(-1, 1, len(q)) * .5
    x = filtra(x, 60, 2600) + 1.2 * filtra(x, 330, 620) + .7 * filtra(x, 1000, 1500)
    # Al final se le escapa el aire a trompicones.
    tartamudea = np.where(u > .72, .35 + .65 * (np.sin(2 * np.pi * 13 * q) > -.1), 1)
    return x * filtra(tartamudea, 0, 120) * sube(q, .012, .06)


def cajita():
    """Una caja de música con su manivela, que se para justo antes de la última nota."""
    p = Pista(2.5)
    for k in range(12):
        p.pon(k * .2, apaga(ruido(.02, 1800, 7000) * np.exp(-t(.02) * 260)), .16)
    for k, n in enumerate((79, 76, 72, 76, 81, 79, 74, 77, 83, 81, 79)):
        p.pon(.02 + k * .2, campana(n, 1.1), .5)
    return p.x


def guante():
    q = t(.8)
    f = 150 + 260 * np.clip(q / .12, 0, 1) + 105 * np.sin(2 * np.pi * 15 * q) * np.exp(-q * 4.2)
    muelle = sum(np.sin(fase(f * k)) * a for k, a in ((1, 1), (2.02, .5), (3.98, .28))) * np.exp(-q * 5) * np.clip(q / .004, 0, 1)
    p = Pista(.8).pon(0, muelle, .55)
    r = t(.22)
    p.pon(.09, np.sin(fase(150 * np.exp(-r * 13) + 52)) * np.exp(-r * 20) * np.clip(r / .003, 0, 1), 1.3).pon(.09, ruido(.05, 200, 1800) * np.exp(-t(.05) * 80), .8)
    return p.x


def tartazo():
    q = t(.7)
    chof = ruido(.7, 90, 1300) * np.exp(-q * 15) * 1.6 + ruido(.7, 900, 5200) * np.exp(-q * 34) * .7
    p = Pista(.7).pon(0, chof).pon(0, np.sin(fase(120 * np.exp(-q * 16) + 48)) * np.exp(-q * 17), .8)
    # Los pegotes que van cayendo.
    for k, a in ((.16, .5), (.25, .34), (.31, .4), (.42, .26), (.52, .2)):
        r = t(.07); p.pon(k, np.sin(fase(420 + 900 * r / .07 * AZAR.uniform(.5, 1))) * np.sin(np.pi * r / .07) ** 2, a * .4).pon(k, ruido(.05, 500, 3000) * np.exp(-t(.05) * 90), a * .5)
    return p.x


def balon():
    q = t(.3)
    x = np.sin(fase(118 + 95 * np.exp(-q * 38))) * np.exp(-q * 19) + .45 * np.sin(fase(392 + 60 * np.exp(-q * 40))) * np.exp(-q * 30) + .18 * np.sin(fase(np.full(len(q), 930.))) * np.exp(-q * 42)
    return (x + ruido(.3, 500, 3500) * np.exp(-q * 120) * .6) * np.clip(q / .0015, 0, 1)


def hinchar():
    q = t(1.5); u = q / 1.5
    aire = ruido(1.5, 250, 3800) * (.25 + .75 * u) * .8
    motor = sum(np.sin(fase(k * (95 + 75 * np.clip(u * 1.6, 0, 1)))) / k for k in (1, 2, 3, 5)) * .28
    p = Pista(1.5).pon(0, (aire + motor) * sube(q, .08, .18))
    for k in (.55, .82, 1.05, 1.22):
        # La goma, que cruje al estirarse.
        r = t(.09); p.pon(k, np.sin(fase(620 + 520 * r / .09 + 60 * np.sin(2 * np.pi * 55 * r))) * np.sin(np.pi * r / .09), .16)
    r = t(.12); p.pon(1.36, np.sin(fase(190 * np.exp(-r * 9) + 60)) * np.exp(-r * 24), .8)
    return p.x


def rugido():
    q = t(1.2); u = q / 1.2
    f = (118 + 95 * np.sin(np.clip(u * 1.25, 0, 1) * np.pi) - 42 * u) * (1 + .03 * np.sin(2 * np.pi * 27 * q))
    p = fase(f)
    voz = sum(np.sin(n * p + n) / n ** .75 for n in range(1, 34)) * (1 + .55 * np.sin(p / 2)) + ruido(1.2, 200, 4000) * 1.4
    # Abre y cierra la boca.
    abre = np.sin(np.clip(u * 1.1, 0, 1) * np.pi)
    x = filtra(voz, 60, 420) + abre * 1.5 * filtra(voz, 480, 900) + abre * .7 * filtra(voz, 1400, 2300)
    return x * sube(q, .07, .28)


def palanca():
    p = Pista(.5)
    for k in range(5):
        p.pon(.02 + k * .035, apaga(ruido(.03, 900, 6000) * np.exp(-t(.03) * 190)), .5)
        r = t(.05); p.pon(.02 + k * .035, np.sin(fase(np.full(len(r), 1150. + 130 * k))) * np.exp(-r * 95), .22)
    r = t(.28)
    return p.pon(.2, (np.sin(fase(68 + 120 * np.exp(-r * 45))) + .4 * np.sin(fase(np.full(len(r), 243.)))) * np.exp(-r * 17), 1.4).pon(.2, ruido(.06, 300, 4200) * np.exp(-t(.06) * 85), 1).x


def platillo():
    """Un zumbido que va y viene y encaja consigo mismo al repetirse."""
    s = VUELTAS["platillo"] / 20; q = t(s)
    v = lambda n, a: a * np.sin(2 * np.pi * n / s * q)
    x = np.zeros(len(q))
    for f, k in ((220, 1), (221.5, .7), (330, .5), (440.5, .28)):
        # Vueltas enteras en cada repetición; lo que sube y baja lo hace también un número entero de veces.
        vueltas = round(f * s)
        x += k * np.sin(2 * np.pi * vueltas * q / s + v(22, .9) + v(3, 9 * f / 220))
    motor = sum(np.sin(2 * np.pi * round(55 * s) * n * q / s) / n for n in (1, 2, 3)) * (1 + v(36, .5)) * .5
    return x + motor


# --- Música ----------------------------------------------------------------------------------------------------------------

def tubo(n, s, brillo=.4):
    """Un tubo de organillo: entra con un soplido y tiembla un poco."""
    q = t(s + .06); f = hz(n)
    p = fase(f * (1 + .0035 * np.sin(2 * np.pi * 6.2 * q)))
    x = np.sin(p) + .42 * np.sin(2 * p) + brillo * (.5 * np.sin(3 * p) + .24 * np.sin(4 * p) + .15 * np.sin(6 * p))
    return (x + ruido(s + .06, f, 3 * f) * (.10 + 1.1 * np.exp(-q * 55))) * np.clip(q / .014, 0, 1) * np.clip((q[-1] - q) / .06, 0, 1)


def tiovivo():
    """Un vals de feria de veinte compases, para organillo, campanillas y caja."""
    TIEMPO = VUELTAS["tiovivo"] / 20 / 60
    DO, DO7, SOL, FA, FAM = (48, 64, 67, 72), (48, 64, 67, 70), (43, 65, 67, 71), (41, 65, 69, 72), (41, 65, 68, 72)
    acordes = [DO, DO, SOL, SOL, SOL, SOL, DO, DO, DO, DO7, FA, FAM, DO, SOL, DO, DO, FA, DO, SOL, SOL]
    voz = [(76, .5, 77, .5, 79, 1, 84, 1), (83, 1, 81, 1, 79, 1), (77, .5, 79, .5, 81, 1, 86, 1), (84, 1, 83, 1.6), (86, .5, 84, .5, 83, 1, 77, 1), (81, 1, 79, 1, 74, 1), (76, .5, 79, .5, 84, 1, 88, 1), (84, 2.4),
           (88, .5, 86, .5, 84, 1, 79, 1), (82, 1, 81, 1, 79, 1), (81, .5, 84, .5, 89, 1, 84, 1), (80, 1, 84, 1, 89, 1), (88, 1, 84, 1, 79, 1), (77, .5, 81, .5, 83, 1, 86, 1), (84, 1, 79, 1, 76, 1), (72, 2.4),
           (81, 1, 77, .5, 79, .5, 81, 1), (79, 1, 76, .5, 77, .5, 79, 1), (86, 1, 83, 1, 79, 1), (81, .5, 83, .5, 84, .5, 86, .5, 89, .5, 86, .5)]
    p = Pista(VUELTAS["tiovivo"] / 20, True)
    for c, (a, v) in enumerate(zip(acordes, voz)):
        z = c * 3 * TIEMPO
        p.pon(z, tubo(a[0], TIEMPO * .9, .7), .62).pon(z, tubo(a[0] - 12 if a[0] > 46 else a[0], TIEMPO * .8, .5), .3)
        b = t(.16); p.pon(z, np.sin(fase(70 + 60 * np.exp(-b * 40))) * np.exp(-b * 22), .55)
        for k in (1, 2):
            for n in a[1:]:
                p.pon(z + k * TIEMPO, tubo(n, TIEMPO * .42), .17)
            p.pon(z + k * TIEMPO, apaga(ruido(.09, 1400, 9000) * np.exp(-t(.09) * 48)), .20)
        x = 0
        for n, d in zip(v[::2], v[1::2]):
            p.pon(z + x * TIEMPO, tubo(n, d * TIEMPO * .92), .42).pon(z + x * TIEMPO, tubo(n + 12, d * TIEMPO * .92, .2), .12)
            if c % 4 != 3:
                p.pon(z + x * TIEMPO, campana(n + 12, .7), .12)
            x += d
    return p.x


def disco():
    """Ocho compases de discoteca: bombo en cada tiempo, bajo en octavas, cuerdas y un piano que responde."""
    N = VUELTAS["disco"] / 20 / 32
    p = Pista(VUELTAS["disco"] / 20, True)
    diente = lambda f, q, tiembla=0: sum(np.sin(2 * np.pi * f * n * q + n * tiembla) / n for n in range(1, int(min(24, 9000 / f)) + 1))
    b = t(.3); bombo = np.sin(fase(47 + 150 * np.exp(-b * 38))) * np.exp(-b * 11) + ruido(.3, 1500, 6000) * np.exp(-b * 260) * .5
    palma = Pista(.19)
    for d, w in ((0, 160), (.011, 160), (.023, 26)):
        palma.pon(d, ruido(.16, 900, 5200) * np.exp(-t(.16) * w))
    abierto, cerrado = ruido(.2, 7000, 15000) * np.exp(-t(.2) * 17), ruido(.05, 8000, 16000) * np.exp(-t(.05) * 85)
    for k in range(32):
        p.pon(k * N, bombo, .95).pon((k + .5) * N, abierto, .20)
        if k % 2:
            p.pon(k * N, palma.x, .42)
        for h in (.25, .75):
            p.pon((k + h) * N, cerrado, .12)
    tonos = [(33, (69, 72, 76)), (29, (69, 72, 77)), (36, (67, 72, 76)), (31, (67, 71, 74))] * 2
    for c, (raiz, notas) in enumerate(tonos):
        z = c * 4 * N
        for k in range(8):
            q = t(N * .46); f = hz(raiz + (12 if k % 2 else 0) + (7 if k == 7 else 0))
            p.pon(z + k * N / 2, filtra(diente(f, q), 30, 620) * np.exp(-q * 3.5) * np.clip(q / .004, 0, 1) * np.clip((q[-1] - q) / .02, 0, 1), .62)
        q = t(4 * N)
        cuerda = sum(diente(hz(n) * d, q) for n in notas for d in (.997, 1.004)) / 6
        # Las cuerdas se apartan con cada bombo.
        p.pon(z, filtra(cuerda, 300, 3000) * sube(q, .05, .08) * (.35 + .65 * ((q / N) % 1)), .34)
        for a in ((1.5, 2.25, 3.5) if c % 2 else (.75, 1.5, 3.25)):
            q = t(.3); p.pon(z + a * N, sum(diente(hz(n + 12) if n < 72 else hz(n), q) for n in notas) * np.exp(-q * 12) * np.clip(q / .003, 0, 1), .07)
    for k, (cuando, n, d) in enumerate(((0, 81, .75), (.75, 84, .75), (1.5, 83, .5), (2, 81, 1), (3, 79, .5), (3.5, 76, .5), (4, 77, .75), (4.75, 81, .75), (5.5, 84, 1.5), (8, 84, .75), (8.75, 83, .75), (9.5, 79, .5), (10, 76, 1.5), (12, 79, .5), (12.5, 81, .5), (13, 83, 1), (14, 86, 1.5))):
        for vuelta in (0, 16):
            q = t(d * N * .95); p.pon((cuando + vuelta) * N, filtra(diente(hz(n), q, .16 * np.sin(2 * np.pi * 5.5 * q)), 200, 4200) * sube(q, .01, .05) * np.exp(-q * .8), .20 if vuelta else .13)
    return p.x


def todos():
    return {**{f"pedo_{k}": pedo(k) for k in range(3)}, "cajita": cajita(), "guante": guante(), "tartazo": tartazo(), "balon": balon(), "platillo": platillo(), "hinchar": hinchar(), "rugido": rugido(), "palanca": palanca(), "tiovivo": tiovivo(), "disco": disco()}


#: Lo fuerte que suena cada uno. Lo que no está, .22.
FUERZA = {"platillo": .07, "tiovivo": .15, "disco": .17, "cajita": .13, "hinchar": .14}


def ajusta(n, x):
    x = x - x.mean()
    if n not in VUELTAS:
        x = apaga(x, .012)
    x = x * FUERZA.get(n, .22) / np.sqrt((x ** 2).mean())
    # Los picos se redondean en vez de cortarse.
    return np.tanh(x * 1.1) / 1.1 * min(1, .97 / np.abs(np.tanh(x * 1.1) / 1.1).max())


def lista(ruta, abre, nuevas):
    d = json.loads(ruta.read_text())
    q = d[abre] if abre else d
    for k in [k for k in q if k.removeprefix("calvoscraft:").startswith("juguete.") and ".pollo_" not in k]:  # Esos son de generar_sonidos_pollo.py.
        del q[k]
    q |= nuevas
    ruta.write_text(json.dumps(d, ensure_ascii=False, indent="\t") + "\n")


if __name__ == "__main__":
    hechos = {n: ajusta(n, x) for n, x in todos().items()}
    if "--oir" in sys.argv:
        with wave.open(sys.argv[-1], "wb") as w:
            w.setparams((1, 2, HZ, 0, "NONE", ""))
            w.writeframes(onda(np.concatenate([np.pad(np.tile(x, 1 + (n == "platillo")), (0, HZ // 3)) for n, x in hechos.items()])))
        sys.exit()
    for destino in (JAVA / "sounds/juguete", BEDROCK / "juguete"):
        destino.mkdir(parents=True, exist_ok=True)
        for f in destino.glob("*.ogg"):
            if not f.stem.startswith("pollo_"):
                f.unlink()
    for n, x in hechos.items():
        ogg = subprocess.run(["ffmpeg", "-loglevel", "error", "-f", "s16le", "-ar", str(HZ), "-ac", "1", "-i", "-", "-c:a", "libvorbis", "-q:a", "3" if n in VUELTAS else "2", "-map_metadata", "-1", "-fflags", "+bitexact", "-flags:a", "+bitexact", "-f", "ogg", "-"], input=onda(x), capture_output=True, check=True).stdout
        for destino in (JAVA / "sounds/juguete", BEDROCK / "juguete"):
            (destino / f"{n}.ogg").write_bytes(ogg)
        print(f"{n:10} {len(x) / HZ:6.2f} s  {len(ogg) / 1024:6.1f} KB  pico {np.abs(x).max():.2f}")
    lista(JAVA / "sounds.json", None, {f"juguete.{n}": {"sounds": [{"name": f"calvoscraft:juguete/{n}", "attenuation_distance": LEJOS.get(n, 16)}]} for n in hechos})
    lista(BEDROCK / "sound_definitions.json", "sound_definitions", {f"calvoscraft:juguete.{n}": {"category": "record", "min_distance": 2, "max_distance": LEJOS.get(n, 16), "sounds": [f"sounds/juguete/{n}"]} for n in hechos})
