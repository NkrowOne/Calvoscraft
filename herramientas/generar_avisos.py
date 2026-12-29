"""La letra de lo que sale encima de la barra de objetos (juego/Avisos.java).

La de Minecraft mide allí unos 18 puntos en una pantalla normal; el dueño la quiere a 16. No se encoge la de Minecraft porque
está hecha de cuadros y pierde trazos; Fredoka, la de los menús, se dibuja a cualquier tamaño.
"""
import json
from pathlib import Path

FUENTES = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft/font"
# Con el tamaño 10, la mayúscula de Fredoka mide lo mismo que la de Minecraft: 7 píxeles.
ENTERA, ANTES, AHORA = 10, 18, 16

letra = {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": round(ENTERA * AHORA / ANTES, 1), "oversample": 6, "shift": [0, 0]}
# Lo que Fredoka no tiene (dibujos, otros alfabetos) sale con la letra del juego.
fuente = {"providers": [letra, {"type": "reference", "id": "minecraft:default"}]}
(FUENTES / "aviso.json").write_text(json.dumps(fuente, indent=1) + "\n")
