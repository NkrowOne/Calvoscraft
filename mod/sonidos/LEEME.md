# Sonidos con licencia

Son los que están hechos con ElevenLabs. Su licencia permite usarlos dentro del juego, pero no repartirlos sueltos, y este repositorio es público: por eso solo se guardan cifrados.

- **Añadir o cambiar uno:** `python3 herramientas/sonidos_aparte.py guardar CARPETA`, con los audios en `CARPETA/<grupo>/<nombre>.ogg`. Hace falta la variable `CALVOSCRAFT_SONIDOS`.
- **Escucharlos:** `python3 herramientas/sonidos_aparte.py abrir CARPETA`.
- **En el juego:** al montar el mod, cada uno ocupa el sitio del que haya en `sounds/<grupo>/<nombre>.ogg`, en Java y en Bedrock. Sus entradas en `sounds.json` y `sound_definitions.json` son las de siempre.
- **Las canciones para tocar** (`temas/`) van a `assets/calvoscraft/temas`, en lugar de `sounds`, y solo en Java. Sin la clave, no salen en la lista de canciones.
- **Las mismas canciones en Bedrock** (`trozos/`) van cortadas, porque su juego solo sabe empezar un sonido por el principio. Al añadir o cambiar una de `temas/`, hay que volver a cortarlas: abrirlas con `abrir`, pasar `herramientas/trocear_temas.py` y guardar lo que salga.
- **Sin la clave**, la construcción no falla: suenan los del repositorio, si los hay, y sale un aviso en el registro.
- **Con las imágenes:** `docker build --build-arg CALVOSCRAFT_SONIDOS=…`. En Skyway, la variable está en «Variables compartidas» del proyecto y llega sola a las dos.
- **Después de publicar:** `python3 herramientas/sonidos_aparte.py comprobar ARCHIVO`, con el `.jar`, el `.mrpack` o el `.mcpack`.
