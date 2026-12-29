"""Las dos letras de lo que sale encima de la barra de objetos (juego/Avisos.java).

La letra de Minecraft mide allí unos 18 puntos en una pantalla normal. «alerta» se queda en 16 y «aviso», en 13. No se usa la de
Minecraft encogida porque está hecha de cuadros y a esos tamaños pierde trazos; Fredoka, la de los menús, se dibuja a cualquiera.
"""
import json
from pathlib import Path

FUENTES = Path(__file__).resolve().parent.parent / "mod/src/main/resources/assets/calvoscraft/font"
# Con el tamaño 10, la mayúscula de Fredoka mide lo mismo que la de Minecraft: 7 píxeles.
ENTERA, PUNTOS = 10, 18

for nombre, puntos in (("alerta", 16), ("aviso", 13)):
    letra = {"type": "ttf", "file": "calvoscraft:fredoka.ttf", "size": round(ENTERA * puntos / PUNTOS, 1), "oversample": 6, "shift": [0, 0]}
    # Lo que Fredoka no tiene (dibujos, otros alfabetos) sale con la letra del juego.
    fuente = {"providers": [letra, {"type": "reference", "id": "minecraft:default"}]}
    (FUENTES / f"{nombre}.json").write_text(json.dumps(fuente, indent=1) + "\n")
