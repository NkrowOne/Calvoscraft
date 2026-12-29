# Tráiler: rodaje

- `rodaje/`: mod para Fabric 26.3 que rueda planos dentro del juego, fotograma a fotograma. Va en el servidor de pruebas y en el cliente. Nunca en el servidor de verdad.
- `planos/planos.py`: todos los planos. `python planos.py CARPETA` escribe un JSON por plano (ya están generados al lado).
- `casas/`: construcciones que se levantan solas. Van en `rodaje/casas/` de la carpeta del servidor.

## Uso

1. Compilar: `gradlew build` en `rodaje/`. El jar sale en `build/libs/`.
2. Copiarlo a `mods/` del servidor y del cliente; `casas/*.json` a `servidor/rodaje/casas/`; `planos/*.json` a la carpeta del juego, en `planos/`.
3. El cliente lee órdenes de `ordenes.txt` (carpeta del juego) y contesta en `salida.txt`:

| Orden | Qué hace |
|---|---|
| `conecta 127.0.0.1:25565` y `dentro` | Entra en el servidor y espera a estar en el mundo |
| `tam 1920 1080` | Tamaño de la imagen, aunque la ventana sea menor |
| `distancia 32` | Distancia de dibujado |
| `shader ARCHIVO.zip` o `shader no` | Cambia el sombreador |
| `foto PLANO SEGUNDO NOMBRE` | Una imagen de un plano, en `screenshots/` |
| `mira X Y Z YAW PITCH FOV NOMBRE` | Una imagen desde un punto |
| `rueda PLANO fps=60 muestras=1 obturador=0.5` | Rueda un plano en `tomas/PLANO.mp4`, con sus sonidos y su cámara |
| `fin` | Cierra el juego |
