#!/usr/bin/env python3
"""Los iconos de los objetos en Bedrock, con el borde limpio.

En una casilla, Bedrock no mezcla lo translúcido con el fondo: cada punto se ve entero o no se ve. Con un borde suave, el icono sale rodeado de puntos sucios.
Las ventanas (ui/*.json) sí lo mezclan, y ahí se queda el dibujo suave. Por eso hay dos: el de las ventanas, donde siempre, y el de la casilla, recortado, en textures/objeto.

    iconos_bedrock.py    rehace los de las casillas a partir de los otros. Lo llaman también los generadores que escriben iconos
"""

import json
import shutil
from pathlib import Path

import numpy as np
from PIL import Image

BEDROCK = Path(__file__).resolve().parent.parent / "servidor/bedrock"
HOJA = BEDROCK / "textures/item_texture.json"
#: Dónde está el suave y dónde va el recortado.
SITIOS = (("textures/items/", "textures/objeto/"), ("textures/calvoscraft/", "textures/objeto/propio/"))


def recortado(im, veces=2):
    """Sin nada a medias: fuera lo más tenue del borde, entero lo demás. Los huecos translúcidos de dentro (un cristal) se conservan enteros."""
    p = np.array(im.convert("RGBA"))
    a = p[..., 3]
    for _ in range(veces):
        fuera = np.pad(a < 8, 1, constant_values=True)
        borde = fuera[:-2, 1:-1] | fuera[2:, 1:-1] | fuera[1:-1, :-2] | fuera[1:-1, 2:]
        a = np.where((a < 128) & borde, 0, a)
    p[..., 3] = np.where(a < 8, 0, 255)
    p[p[..., 3] == 0] = 0
    return Image.fromarray(p)


def principal():
    from generar_bedrock import guardar

    datos = json.loads(HOJA.read_text())
    shutil.rmtree(BEDROCK / "textures/objeto", ignore_errors=True)
    n = 0
    for q in datos["texture_data"].values():
        suave = q["textures"]
        for de, a in SITIOS[::-1]:
            suave = suave.replace(a, de) if suave.startswith(a) else suave
        im = Image.open(BEDROCK / f"{suave}.png").convert("RGBA")
        translucido = np.asarray(im)[..., 3]
        q["textures"] = suave
        if ((translucido > 0) & (translucido < 255)).any():
            de, a = next(s for s in SITIOS if suave.startswith(s[0]))
            q["textures"] = suave.replace(de, a, 1)
            guardar(BEDROCK / f"{q['textures']}.png", recortado(im))
            n += 1
    guardar(HOJA, datos)
    print(n, "iconos recortados para las casillas")


if __name__ == "__main__":
    principal()
