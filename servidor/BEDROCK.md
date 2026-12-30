# Entrar desde Minecraft Bedrock (móvil, consola, Windows)

Lo hacen dos mods: **Geyser** (traduce entre Bedrock y Java) y **Floodgate** (comprueba la cuenta de Xbox).
No hace falta tener Minecraft de Java ni registrarse. Los nombres de Bedrock llevan un punto delante: `.Pepe`.

## Unir la cuenta de Java y la de Bedrock

Cada jugador lo decide con `/vincular` (`Cuentas.java`). El código se recibe en Java y se escribe en Bedrock. Desde entonces, en las dos se usa la partida de Java, con su nombre, su skin y su rango; la de Bedrock se queda guardada y vuelve al separar las cuentas con `/vincular separar`.

- Las uniones están en `calvoscraft/datos.json`, dentro del mundo. `player-link`, de Floodgate, sigue apagado y no hace falta.
- Una cuenta unida entra con el identificador de Java, que ya no empieza por ceros. Para saber si alguien juega desde Bedrock, usa siempre `Bedrock.es(...)`, que mira la conexión.

## Qué hay que abrir

Desde la versión 26.60 (octubre de 2026), Bedrock **ya no entra solo por UDP**. Hace falta el puerto 19132 en:

- **TCP**: el móvil encuentra el servidor.
- **UDP**: se juega.

En TCP no puede ser el mismo número que el puerto de Java.

## Cambiar puerto o dirección sin tocar archivos

La dirección pública se pone con la variable `IP_PUBLICA`. Lo demás son opciones de arranque de Java y van en la variable `OPCIONES_JAVA`:

| Opción | Para qué |
|---|---|
| `-DgeyserUdpPort=19132` | Puerto de Bedrock dentro del servidor (TCP y UDP) |
| `-DgeyserWebrtcPort=19150` | Solo si el UDP va por otro puerto |
| `-DgeyserAdvertiseAddresses=ip:puerto` | Dirección UDP pública. Es lo que pone `IP_PUBLICA`; solo hace falta aquí si el puerto cambia |
| `-DgeyserSignalingMode=nxs` | Si no hay TCP: usa un servicio externo gratuito (Warden) y basta el UDP. Sin probar |

Con el modo `nxs` los jugadores entran con la dirección que Geyser escribe en el registro al arrancar.

## Que no se pierda ni se publique

`config/floodgate/key.pem` y `config/Geyser-Fabric/nethernet/` se crean solos al arrancar.
Son secretos: no van al repositorio. Tienen que conservarse entre despliegues; si se borra el segundo,
los móviles vuelven a preguntar si confían en el servidor.

## Seguridad

- No cambies `validate-bedrock-login` ni quites el punto de `username-prefix`: se podría entrar con el nombre de otro.
- Si el alojamiento hace que todos lleguen con la misma IP, EasyAuth solo deja 10 a la vez
  (`max-concurrent-sessions-per-ip` en `EasyAuth/extended.conf`).

## Qué se ve distinto

- La avioneta con la pancarta, los rótulos de los comercios y de los portales y la zona de juego de Ivy son los mismos dibujos que en Java, con cuerpo propio.
- Los textos flotantes se verían a través de las paredes: el servidor solo manda los que cada jugador tiene a la vista (`TextosBedrock.java`).
- Los muebles de mods se ven con su forma, tanto en la ciudad como los que coloca un jugador, y también como objetos, con su nombre en español. Las excepciones salen como un bloque normal parecido (`Muebles.java`): los 24 estantes de pared de TSA Decorations y, cuando los coloca un jugador, los muebles de PolyDecorations que no son mesas. Los sacos de dormir y los postes de cartel no tienen icono.
- La tumba es la misma lápida que en Java, con corona, velas, flores y el texto flotando encima. Cuando deja de estar protegida y la puede abrir cualquiera, sale agrietada y con las velas apagadas. La cabeza del jugador y los dos objetos que la acompañan solo se ven en Java.
- Los carteles de la ciudad son los mismos que en Java: flechas, pilares y planos.
- La noria es la misma que en Java: gira a la vez, enciende sus luces de noche y se puede subir a ella.
- Las cabezas de criaturas se ven con su dibujo, también en el inventario. Las mazmorras están hechas con bloques normales: se ven igual que en Java.
- Ivy y los vecinos son los mismos que en Java, con sus gorros, gestos y nombre. Lo que dicen sale también sobre la barra de objetos.
- El logo sale en letras. Los menús son listas de botones grandes, para tocarlas con el dedo (`Formularios.java`): quien crea un menú con `Botonera.mostrar` o una ventana con `Ventanas.abrir` ya tiene la versión de Bedrock.
- Las estatuas de los premios, sus peanas, los arcos de las parcelas, los gorros y el baúl morado son los mismos que en Java. La tapa del baúl también se abre.
- En el chat de Bedrock no se puede pulsar nada: cada botón entre corchetes se cambia por el comando que hay que escribir (`Bedrock.chat`). Quien escribe un mensaje no tiene que hacer nada.
- El chat de voz y los gestos de los mods no funcionan en Bedrock.

## Gráficos propios para Bedrock

- `servidor/bedrock/` es el paquete que Geyser reparte al entrar. Al construir la imagen, `despliegue/empaquetar_bedrock.py` lo comprime y le pone una versión que sale del contenido: si algo cambia, los móviles lo descargan de nuevo.
- La lápida se dibuja con `python3 herramientas/generar_tumba.py`, que también escribe `config/Geyser-Fabric/custom_mappings/tumbas.json` y, para Java, el modelo del mod y `config/universal-graves/models/calvoscraft.json` (colocación y texto flotante).
- El servidor le manda a Bedrock un bloque de órdenes, que nadie puede conseguir, y Geyser lo cambia por la lápida (`Tumbas.java`). Por eso un bloque de órdenes de verdad también se vería como una lápida desde Bedrock.
- Las cabezas de criaturas están en `config/Geyser-Fabric/custom_mappings/cabezas.json` y sus dibujos en `cache/player_skulls/`, en la misma carpeta. Los escribe `herramientas/generar_cabezas.py`. No borres los dibujos: sin ellos, Geyser los baja de uno en uno al arrancar y el servidor tarda minutos en abrir.
- La noria se dibuja con `python3 herramientas/generar_noria.py`, que escribe la versión de Java y la de Bedrock. En Bedrock es una sola entidad propia, `calvoscraft:noria`. El mod la registra al arrancar con una extensión de Geyser que instala él mismo (`PrepararGeyser.java` y `ExtensionGeyser.java`), y cada 2 segundos le manda por qué punto de la vuelta va (`NoriaBedrock.java`). Las entidades propias son una función experimental de Geyser: al cambiar de versión, comprueba que la noria y los carteles siguen saliendo.
- Los carteles se dibujan con `python3 herramientas/generar_senales.py`. También son una sola entidad, `calvoscraft:senal`: el servidor le dice a cada una qué cartel es, por su puesto en `senales.json`, y con ese número el móvil elige la forma y el dibujo (`Senales.java` y `ExtensionGeyser.java`).
- Ivy, los vecinos, su zona, los rótulos, el regalo y la avioneta se dibujan con `python3 herramientas/generar_bedrock.py`. Ejecútalo después de cambiar un neón, un vecino, los muebles de `Ivy.java` o la avioneta de `Vida.java`. El servidor los coloca con `FigurasBedrock.java`.
- Los dibujos de los botones salen de `herramientas/generar_iconos_bedrock.py`, que relaciona cada objeto de Java con su textura de Bedrock.
- Los gorros, las estatuas, los arcos y el baúl también salen de `generar_bedrock.py`, a partir de los modelos de Java. Los gorros son objetos propios (`custom_mappings/gorros.json`); lo demás, una sola entidad, `calvoscraft:obra`.
- Los muebles se generan con `python3 herramientas/generar_muebles_bedrock.py muebles.tsv resource_pack.zip client.jar`, después de `generar_bedrock.py`. Repítelo al actualizar TSA Decorations o PolyDecorations. La lista `muebles.tsv` la escribe un servidor de pruebas arrancado con la variable `CALVOS_MUEBLES=ruta` cuando entra alguien desde Bedrock; `resource_pack.zip` es el de la carpeta `polymer/` de ese servidor, y `client.jar`, el juego de Java.
- Los muebles de la ciudad son bloques propios (`custom_mappings/muebles.json`) sobre estados de bloque de notas y de cuerda que no existen en una partida normal. Los que coloca un jugador son la entidad `calvoscraft:mueble`, porque los bloques propios no llegan para todos.
- Los objetos de los mods se llamaban `item.tsa.…` en Bedrock. Al arrancar, `PrepararGeyser.java` escribe sus nombres en español en `Geyser-Fabric/locales/overrides/`.
- El Rey Creeper de `/juegos` es la entidad `calvoscraft:creeper`. La dibuja `python3 herramientas/generar_creeper.py`, que escribe la versión de Java y la de Bedrock; el servidor la mueve con `ReyCreeper.java`. Las criaturas de las oleadas son las normales de Minecraft.
- `herramientas/ver_bedrock.py` tiene las funciones para dibujar un modelo de Bedrock en una imagen y revisarlo sin abrir el juego.

## Versiones

Si cambias la versión de Floodgate o de EasyAuth, comprueba que `/vincular` sigue funcionando: con las cuentas unidas, desde Bedrock se entra sin contraseña, y desde Java se sigue pidiendo.

Geyser 2.12.2-b1352 es la última para Java 26.3 y admite Bedrock 26.40 a 26.71. Geyser ya solo saca versiones para
Java 26.4.1: cuando Bedrock se actualice más allá, habrá que subir el servidor de versión para que sigan entrando.
En consola no se puede escribir una dirección: hace falta un truco como BedrockConnect o una app que lo muestre como partida local.
