# Paquete para jugadores

Es opcional: se puede entrar a `minecraft.calvos.gg` con Minecraft normal. Añade voz, gestos, mapa, recetas y mejor rendimiento.

## Crearlo

    cd mod && ./gradlew build && cd ..
    python3 modpack/crear_mrpack.py

Sale en `modpack/dist/`. Se importa en Modrinth App, Prism Launcher o ATLauncher. En Windows, el [instalador](../instalador/LEEME.md) lo pone en el lanzador oficial.

- Los mods salen de `mods/mods.lock.json`; el lanzador los baja de Modrinth. En el repositorio no hay jars de terceros.
- `ajustes/` son las opciones de serie. Solo se copian si el jugador no las tiene, así que actualizar no le cambia nada.
- El servidor ya viene en la lista.

## Teclas

| Tecla | Qué hace |
|---|---|
| X | Hablar (mantener) |
| V | Menú de voz |
| N | Silenciar el micrófono |
| B | Gestos |
| M | Mapa |
| Z | Agrandar el minimapa |
| H | Marcar un punto |
| U | Puntos marcados |
| J | Litematica |
| K | Sombras sí o no |
| R / U sobre un objeto | Receta / para qué sirve |
