# Pruebas con un cliente de verdad

`S` es una carpeta de trabajo fuera del repositorio con: `jdk/` (Java 25), `gr/gradle-9.9.4/`, `srv/` (servidor: `fabric.jar`, `mods/`, `config/` copiado de `servidor/config`, `eula.txt`) y `cli/` (copia de `cliente/`).

- `../comprobar_coherencia.py --todo` compara textos, cifras, comandos, menús y archivos entre sí, y pasa las comprobaciones que no necesitan el juego. Es lo primero después de unir ramas. No necesita `S`.
- `ivy.sh` comprueba, sin abrir el juego, que Ivy entiende las preguntas de `ivy/preguntas.tsv`; con una pregunta entre comillas, enseña qué contesta en Java y en Bedrock. Los temas están en `mod/src/main/resources/calvoscraft/saber_ivy.json`. Necesita Java 25.
- `servidor.sh` reinicia el servidor de pruebas y espera a que arranque (registro en `srv/out.log`).
- `despliegue.sh IMAGEN_ANTERIOR IMAGEN_NUEVA` comprueba con Docker que una versión nueva conserva los datos y que se pueden restaurar tanto su copia de seguridad como una periódica. No necesita `S`. Pásala antes de fusionar cambios de `despliegue/`, `Dockerfile`, `Copias.java` o `Parcelas.java`.
- `rcon.py "orden"` manda órdenes por RCON (contraseña de pruebas `x`).
- `cliente.sh NICK CARPETA` abre un cliente bajo Xvfb (hace falta `mesa-vulkan-drivers`; usa un nick que no exista en Mojang).
- `ordenes.sh CARPETA [segundos] <<< "orden"` maneja el cliente. Órdenes: agacha si/no, fps (los del último segundo), anda, arbol ARCHIVO (la lista de comandos que recibe el jugador), avisos (menú principal con todos los avisos de Realms), bloque, boton, chat, cierra, cmd, conecta, conectasin (sin los gráficos del servidor, como en Bedrock), donde, escala N, escribe, espera, fin, foto, hud, hueco, inv, mano, medidas (sitio y tamaño de cada botón), manten si/no (el botón derecho pulsado), mira, para, pega, rompe, serie NOMBRE CUANTAS CADA (una foto cada tantos ticks), sigue TICKS X,Y,Z (anota cada tick dónde están las piezas de adorno), sugiere TEXTO (lo que propone el juego al escribir), talla ANCHO ALTO, usa, ventana.
