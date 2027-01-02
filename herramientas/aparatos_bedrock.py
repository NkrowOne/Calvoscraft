"""Los aparatos desde los que se juega en Minecraft Bedrock, para la lista de jugadores: un móvil, un mando, un ordenador y, si no se sabe cuál, un bloque de hierba.

Son objetos de dieciséis puntos de lado, como los de Minecraft: contorno oscuro, la luz desde arriba a la izquierda y sin recuadro. Cada letra es un color de COLORES.
"""
from PIL import Image

COLORES = {
    "B": (106, 70, 46),
    "C": (92, 158, 232),
    "G": (84, 152, 48),
    "U": (128, 118, 110),
    "a": (64, 132, 232),
    "b": (146, 100, 66),
    "c": (120, 186, 250),
    "d": (70, 79, 104),
    "g": (122, 196, 72),
    "h": (196, 206, 226),
    "k": (24, 27, 40),
    "l": (150, 162, 188),
    "m": (108, 120, 148),
    "n": (44, 49, 68),
    "o": (250, 196, 58),
    "r": (226, 66, 62),
    "s": (228, 233, 243),
    "t": (188, 197, 216),
    "u": (146, 156, 180),
    "v": (92, 190, 84),
    "w": (246, 250, 255),
    "y": (255, 214, 82),
}

MOVIL = """
....kkkkkkkk....
...khhhhhhhlk...
...khnnkknnmk...
...khccccccmk...
...khcwwcccmk...
...khwwwcyymk...
...khccccyymk...
...khcCCCCCmk...
...khCCCggCmk...
...khggCgGgmk...
...khgGgggGmk...
...khGbbGbbmk...
...khbbBbbBmk...
...khnnuunnmk...
...klmmmmmmdk...
....kkkkkkkk....
"""
CONSOLA = """
................
................
...kkk....kkk...
..ksstkkkksstk..
.kssssssssssstk.
.kssnsssssosstk.
kssnnnsssasrstuk
ksssnssssssvstuk
ksssssknnkssstuk
ksssttuuuuttstuk
kssttukkkkuttstk
kstttuk..kkutttk
kttuuk....kkuuuk
.kuuk......kuuk.
..kk........kk..
................
"""
ORDENADOR = """
.kkkkkkkkkkkkkk.
khhhhhhhhhhhhhlk
khcccccccccccCmk
khccwwwccccyyCmk
khcwwwwwcccyyCmk
khcccccccccccCmk
khCCCCCggCCCCCmk
khCggggGggCCggmk
khgGgggggGggGgmk
khbbGbbbGbbGbbmk
klmmmmmmmmmmmmdk
.kkkkkkkkkkkkkk.
.....klmmdk.....
...kkkllmmkkk...
..khhhllmmmmdk..
...kkkkkkkkkk...
"""
OTRO = """
................
......kkkk......
....kkgggGkk....
..kkggGgggggkk..
.kggggggGggGggk.
.kGggGgggggggGk.
.kbGgggggGggGBk.
.kbbGGgggggGBBk.
.kbUbbGggGGBBBk.
.kbbbbbGGBBBUBk.
.kbbbUbbBBBBBBk.
.kBbbbbbBBUBBBk.
..kkbbUbBBBBkk..
....kkbbBBkk....
......kkkk......
................
"""
#: En el orden de Bedrock.Aparato, en el mod.
TODOS = {"bedrock": OTRO, "bedrock_movil": MOVIL, "bedrock_consola": CONSOLA, "bedrock_ordenador": ORDENADOR}


def dibujar(cual, veces):
    """@param veces los puntos de imagen que ocupa cada punto del dibujo"""
    filas = TODOS[cual].strip("\n").split("\n")
    assert len(filas) == 16 and all(len(f) == 16 for f in filas), cual
    im = Image.new("RGBA", (16, 16))
    for y, fila in enumerate(filas):
        for x, c in enumerate(fila):
            if c != ".":
                im.putpixel((x, y), (*COLORES[c], 255))
    return im.resize((16 * veces, 16 * veces), Image.Resampling.NEAREST)
