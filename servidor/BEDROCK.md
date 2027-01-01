# Entrar desde Minecraft Bedrock (móvil, tablet y Windows)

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
- Los muebles de mods se ven con su forma, tanto en la ciudad como los que coloca un jugador, y también como objetos, con su nombre en español. Los postes de cartel salen como un bloque normal parecido (`Muebles.java`).
- La cocina (Farmer's Delight), las bebidas (Brewery) y el ajedrez (PolyChess) también tienen su forma, su icono y su nombre, y los platos y las bebidas se pueden tomar. Lo que se coloca sobre la tabla de cortar o en la sartén solo se ve en Java. Una bebida que aún hay que envejecer o destilar se llama «Mezcla sin terminar», sin decir cuál es.
- La tumba es la misma lápida que en Java, con corona, velas, flores y el texto flotando encima. Cuando deja de estar protegida y la puede abrir cualquiera, sale agrietada y con las velas apagadas. También se ven la cabeza del jugador y los objetos que la acompañan (`TumbaBedrock.java`).
- Los carteles de la ciudad son los mismos que en Java: flechas, pilares y planos.
- Los postes de viaje se ven con su cubo de cielo en movimiento y se tocan igual que en Java; el menú «Viajar» sale como una lista.
- La noria es la misma que en Java: gira a la vez, enciende sus luces de noche y se puede subir a ella.
- Las cabezas de criaturas se ven con su dibujo, también en el inventario. Las mazmorras están hechas con bloques normales: se ven igual que en Java.
- Ivy y los vecinos son los mismos que en Java, con sus gorros, gestos y nombre. Lo que dicen sale también sobre la barra de objetos.
- Los menús son los de Java: cada uno con el color y el paisaje de su tema, «Mi perfil» con sus pestañas, sus fotos y el mismo reparto en cada página, y las ventanas de objetos (cofres, yunque, horno, mesa de trabajo…), centradas, con su figura y su color. El logo de la bienvenida es el mismo dibujo. Cada botón lleva el objeto que tiene en Java (el de `Ventanas.boton(objeto, …)` o el del hueco), sin recuadro, y su nombre va en blanco; en rojo, solo lo que borra o sanciona. Con cinco botones o más, y todos con dibujo, salen como tarjetas; los demás, como una lista de botones grandes (`Formularios.lista`). Las tiendas, «Mi perfil» y la ruleta tienen su propia ventana (`Aspecto.java`). Quien crea un menú con `Botonera.mostrar`, una ventana con `Ventanas.abrir` o una tienda con `MenuEscaparate` ya tiene la versión de Bedrock, con el color y la figura de su tema (`POR_ORDEN` y `POR_NOMBRE`, en `Formularios.java`).
- Las estatuas de los premios, sus peanas, los arcos de las parcelas, los gorros y el baúl morado son los mismos que en Java. La tapa del baúl también se abre.
- Las mochilas se compran, se abren y se amplían igual que en Java, y se ven en la espalda de los demás. Allí van como un peto (`calvoscraft:mochila_puesta_…`, en `custom_mappings/gorros.json`): si el jugador lleva un peto, se ve el peto. Se abren usándolas con la mano o con `/mochila`, y se llevan puestas, sin ocupar un hueco, con el botón «Ponértela» de su ventana. Lo que solo tiene el modpack es verla junto al inventario y abrirla con una tecla.
- En Bedrock no hay teclas propias: la que hace de F6 y de C es **agacharse y abrir el inventario** (`AvisosBedrock.gesto`). Abre lo que haya pendiente (una petición, una votación, los botones del último mensaje del chat) y, si no hay nada, «Mi perfil». Repetido antes de tres segundos, abre el inventario de siempre; en combate, también.
- Las peticiones, las votaciones, los progresos y los lugares descubiertos salen en una tarjeta arriba, como las de Java: azul lo que se contesta y dorada lo que solo informa (`AvisosBedrock.java`).
- En el chat de Bedrock no se puede pulsar nada: los botones entre corchetes se eligen con ese gesto (`Bedrock.chat`). Quien escribe un mensaje no tiene que hacer nada.
- Los gestos de Emotecraft se ven en las dos versiones, los haga quien los haga. En Bedrock se eligen con `/gestos` (`Gestos.java`), porque allí no existe la tecla B. Los envía la extensión oficial de Emotecraft para Geyser, fijada en `despliegue/descargar.py`: al actualizar el mod, actualízala a la misma versión.
- La música de los discos (`/musica`) también suena en Bedrock: `Musica.java` convierte cada canción y `MusicaGeyser.java` la entrega al entrar, en un paquete por canción que el dispositivo guarda. Una canción nueva se oye a partir de la siguiente entrada, y quien llega con la música empezada la oye desde el principio. Se entregan 24 canciones y 16 MB como máximo: primero las del servidor y después las que han sonado hace menos.
- El Party Club Sahur tiene lo mismo que en Java: muebles, gente, música, asientos, bebidas, máquinas de baile y fotomatón. Las luces que barren la pista solo se ven en Java, porque aquí una figura gira pero no se inclina. La pista y el ecualizador, que en Java son dibujos animados, cambian de fotograma desde el servidor (`SalaFiestas.ANIMADAS`).
- La música del Party Club Sahur suena igual que en Java (`MusicaFiesta.java`): va en el paquete, en `sounds/fiesta`. Para callar la del juego hay que decir su nombre (`music.game`): Geyser entiende «calla la música» como «calla todo». Allí el volumen de un sonido no se puede cambiar mientras suena: la música sube y se abre al bajar porque cada parte tiene su distancia en `sound_definitions.json`, y el botón «sin graves» de quien pincha no se nota. El subidón, el humo, el confeti y la bocina, sí.
- Los instrumentos se compran, se prueban y suenan igual que en Java (`Instrumentos.java`). Sus sonidos van en `servidor/bedrock/sounds`. El piano de cola que se despliega quien lleva el modpack se ve también aquí (`arma/piano`, en `generar_bedrock.py`).
- El título elegido se ve sobre la cabeza, junto al nombre (`TituloVisible.java`).
- El chat de voz no funciona en Bedrock. Lo que solo está en Java se cuenta en un único sitio, `/java` (`Cuentas.java`): lleva allí el botón «La versión de Java» de `/perfil`, en Ajustes, y el aviso que recibe quien busca la voz (`Ordenes.VOZ`). No lo repitas en otros menús.
- `/recetas` busca con una casilla y enseña una lista (`RecetasBedrock.java`), porque el buscador de Polydex es un yunque. La receta se abre en su cofre de siempre.
- Con la cuenta de Bedrock no hay contraseña: ese botón solo sale si está unida a una de Java.

## Gráficos propios para Bedrock

- `servidor/bedrock/` es el paquete que Geyser reparte al entrar. Al construir la imagen, `despliegue/empaquetar_bedrock.py` lo comprime y le pone una versión que sale del contenido: si algo cambia, los móviles lo descargan de nuevo.
- La lápida se dibuja con `python3 herramientas/generar_tumba.py`, que también escribe `config/Geyser-Fabric/custom_mappings/tumbas.json` y, para Java, el modelo del mod y `config/universal-graves/models/calvoscraft.json` (colocación y texto flotante).
- El servidor le manda a Bedrock un bloque de órdenes, que nadie puede conseguir, y Geyser lo cambia por la lápida (`Tumbas.java`). Por eso un bloque de órdenes de verdad también se vería como una lápida desde Bedrock.
- Las cabezas de criaturas están en `config/Geyser-Fabric/custom_mappings/cabezas.json` y sus dibujos en `cache/player_skulls/`, en la misma carpeta. Los escribe `herramientas/generar_cabezas.py`. No borres los dibujos: sin ellos, Geyser los baja de uno en uno al arrancar y el servidor tarda minutos en abrir.
- La noria se dibuja con `python3 herramientas/generar_noria.py`, que escribe la versión de Java y la de Bedrock. En Bedrock es una sola entidad propia, `calvoscraft:noria`. El mod la registra al arrancar con una extensión de Geyser que instala él mismo (`PrepararGeyser.java` y `ExtensionGeyser.java`), y cada 2 segundos le manda por qué punto de la vuelta va (`NoriaBedrock.java`). Las entidades propias son una función experimental de Geyser: al cambiar de versión, comprueba que la noria y los carteles siguen saliendo.
- Los carteles se dibujan con `python3 herramientas/generar_senales.py`. También son una sola entidad, `calvoscraft:senal`: el servidor le dice a cada una qué cartel es, por su puesto en `senales.json`, y con ese número el móvil elige la forma y el dibujo (`Senales.java` y `ExtensionGeyser.java`).
- Ivy, los vecinos, su zona, los rótulos, el regalo y la avioneta se dibujan con `python3 herramientas/generar_bedrock.py`. Ejecútalo después de cambiar un neón, un vecino, los muebles de `Ivy.java` o la avioneta de `Vida.java`. El servidor los coloca con `FigurasBedrock.java`. Los avisos y nombres que siempre dicen lo mismo («Nube», «Toca la cabeza», el premio de la Calvomática) están en `globos()`: si se cambia el texto en Java y no ahí, en Bedrock vuelve a salir un letrero con el fondo negro.
- Un farol, el farol del mar y otros bloques animados son tiras de fotogramas: como imagen de un botón salen aplastados. Usa el dibujo de `items/` o uno quieto (`generar_iconos_bedrock.py`).
- Los dibujos de los botones salen de `herramientas/generar_iconos_bedrock.py`, que relaciona cada objeto de Java con su textura de Bedrock.
- Los gorros, las estatuas, los arcos y el baúl también salen de `generar_bedrock.py`, a partir de los modelos de Java. Los gorros son objetos propios (`custom_mappings/gorros.json`); lo demás, una sola entidad, `calvoscraft:obra`.
- Las piezas de los escenarios de `/juegos` son también `calvoscraft:obra`: salen de `esculpir_juegos.py` y `esculpir_salas.py`, y las coloca `Utileria.java`.
- Los muebles, la cocina, las bebidas y el ajedrez se generan con `python3 herramientas/generar_muebles_bedrock.py muebles.tsv resource_pack.zip client.jar terrain_texture.json`, después de `generar_bedrock.py`, `generar_casa.py` y `generar_bebidas.py`. Repítelo al actualizar TSA Decorations, PolyDecorations, Farmer's Delight, Brewery o PolyChess. La lista `muebles.tsv` la escribe un servidor de pruebas arrancado con la variable `CALVOS_MUEBLES=ruta` cuando entra alguien desde Bedrock; `resource_pack.zip` es el de la carpeta `polymer/` de ese servidor; `client.jar`, el juego de Java, y `terrain_texture.json`, el de github.com/Mojang/bedrock-samples, que no se guarda aquí porque es de Mojang.
- Lo que se come o se bebe lleva en `custom_mappings/objetos_muebles.json` cuánto alimenta y cuánto se tarda (`components`): sin eso, desde Bedrock no se puede tomar.
- Los muebles de la ciudad son bloques propios (`muebles_geyser.json`, que registra `BloquesGeyser.java`) sobre estados de bloque de notas y de cuerda que no existen en una partida normal. También lo son la tierra fértil, el compost y las cajas de cosecha, para que un huerto no pese; quedan unos 20 estados libres. Los que coloca un jugador son la entidad `calvoscraft:mueble`, porque los bloques propios no llegan para todos.
- Los objetos de los mods se llamaban `item.tsa.…` en Bedrock. Al arrancar, `PrepararGeyser.java` escribe sus nombres en español en `Geyser-Fabric/locales/overrides/`.
- El aspecto de los menús, el logo y los iconos del chat salen de `python3 herramientas/generar_menus_bedrock.py`, que se ejecuta después de los demás. Escribe `ui/server_form.json` y las hojas de letras `font/glyph_E5.png` y `glyph_E6.png`; `letras_bedrock.json` le dice al servidor qué letra es cada dibujo. Los iconos del chat están dibujados a nueve puntos en ese mismo archivo (`ICONOS`): si se añade uno en Java, hay que dibujar aquí el suyo.
- Las ventanas (`tienda`, `perfil`, `ruleta`, `naipes`, la mesa de Veintiuna, `fichas`, `listas`, `cortas`, que es la lista baja de los menús con poco, `partes`, que es una lista con su texto al lado, y `campos`, la de escribir) se dibujan en `herramientas/ventanas_bedrock.py`, que usa el generador anterior. Un formulario de Bedrock solo trae un título, un texto y botones, así que `Aspecto.java` pone delante del título, en campos de ancho fijo, la ventana (6 letras), el color (6), las monedas (24), el paisaje (1), la página de «Mi perfil» (1) y el dibujo (45), y delante de cada botón, su papel (1) y su precio o su estado (24). Las tarjetas de «Mi perfil» llevan además su foto (33), su nombre (40) y lo que va a la derecha (16): cada página tiene sus puestos fijos (`DENTRO`), y `Perfil.enTarjetas` los rellena en ese orden. Las medidas están en los dos archivos: han de ser iguales. El nombre de un dibujo no puede llevar `_`, porque es lo que rellena los huecos. En la tienda se elige sin preguntar al servidor: la ficha de cada artículo ya ha llegado, oculta.
- El inventario, los cofres, los hornos y las demás ventanas de Minecraft salen de `python3 herramientas/generar_contenedores_bedrock.py`, con los colores de `cliente/Tinte.java`, que `tintes.py` lee de allí: si cambian en Java, basta con ejecutarlo otra vez. Las casillas son más oscuras por abajo, donde va la cantidad, para que el número blanco se lea en todos los colores (`ARRIBA` y `ABAJO`). En un móvil, cada ventana está hecha entera: los cofres, en `cofres_bedrock.py`, y las mesas, en `mesas_bedrock.py`, con el reparto de `cliente/Estacion.java`. En la interfaz clásica de un ordenador solo cambian el marco y los colores, menos en los cofres, que son los mismos. El baúl, la mochila y los paquetes (`CAJAS`), el cofre de ender y el barril se reconocen por su título: si cambia ese texto en `Baul.java`, `Mochila.java` o `MenuEnvio.java`, hay que cambiarlo allí.
- Las tarjetas de aviso salen de `herramientas/generar_avisos_bedrock.py`, que llama el generador del mapa y lee los campos de `AvisosBedrock.java`. El servidor las manda como un mensaje de tipo «tip» que empieza por `calvos:`.
- `herramientas/visor_bedrock.py` dibuja un menú o la pantalla de juego sin abrir Minecraft, a partir del formulario que manda el servidor y del paquete. No es el juego: sirve para el diseño, y un cambio en `ui/*.json` hay que verlo además en un Bedrock de verdad.
- Al escribir `ui/*.json`: una expresión que no se entiende congela el juego; una pieza no puede consultar un dato que recibe ella misma (`source_control_name`), y `resolve_sibling_scope` solo busca entre sus hermanas directas; lo que decide si algo se ve va en otra pieza que siempre se ve; `collection_index` lleva el número escrito, sin variables; restar una letra a un texto la quita de todas partes, y restarle un trozo que empieza igual quita ese trozo; un `stack_panel` recoge el hueco de lo oculto, y un `grid` no.
- El rótulo de los juegos y las barras de jefe salen de `herramientas/generar_rotulo_bedrock.py`, que llama el generador del mapa. El servidor empieza cada título de un juego con una marca que no se ve (`§5§r`, `Juegos.MARCAS`); el paquete la reconoce y dibuja el rótulo con el dibujo y el nombre de ese juego. Bedrock ignora un `not` delante de varias condiciones unidas: se niegan una a una. Tampoco enseña un título que solo tenga la marca: se le añade un espacio. Los demás títulos conservan la forma original, copiada de Minecraft 1.26: si cambia en otra versión, hay que copiarla de nuevo. Está dentro de `data/resource_packs/vanilla/__brarchive/ui.brarchive`.
- El chat (`chat_panel`, en `generar_mapa_bedrock.py`) termina encima de la barra de objetos y, durante una partida, encima del rótulo. El paquete sabe que hay partida porque `MapaBedrock.java` quita las coordenadas en el escenario. El de serie llega a media pantalla desde donde empieza y se monta en el rótulo. Si está lleno, los mensajes antiguos desaparecen por arriba.
- El mapa pequeño de la ciudad sale de `python3 herramientas/generar_mapa_bedrock.py`, después de los menús. Ocupa la esquina superior izquierda y, fuera de la ciudad, siguen las coordenadas. Bedrock no deja al servidor dibujar en la pantalla: el paquete cambia el texto de las coordenadas (`texts/*.lang`), saca de él los números y mueve el plano. Si se está en la ciudad lo dice `MapaBedrock.java` con la regla `showdaysplayed`, que el servidor no usa para nada más. Repítelo cuando cambien las calles o las parcelas.
- El atril y las torretas de las bases son `calvoscraft:obra` (`herramientas/generar_atril.py` y después `generar_bedrock.py`); las coloca `PiezaBase.java`. En un cliente simulado hay que mandar `player_auth_input` en cada paso: sin él, Polymer solo atiende el primer clic en un bloque propio.
- El Rey Creeper de `/juegos` es la entidad `calvoscraft:creeper`. La dibuja `python3 herramientas/generar_creeper.py`, que escribe la versión de Java y la de Bedrock; el servidor la mueve con `ReyCreeper.java`. Las criaturas de las oleadas son las normales de Minecraft.
- Los tres esbirros son las entidades `calvoscraft:esbirro_alcaide`, `esbirro_saetera` y `esbirro_verdugo`. Las dibuja `python3 herramientas/generar_esbirros.py`, para Java y para Bedrock; las mueve `Esbirro.java`, que manda el gesto como propiedad de la criatura.
- El anillo de la Calvomática es la entidad `calvoscraft:ruleta`, con una forma por tarjeta, por icono y por juego de luces. Las cifras del giro están repetidas en `Ruleta.java` y en `generar_bedrock.py`: cámbialas en los dos sitios.
- `herramientas/ver_bedrock.py` tiene las funciones para dibujar un modelo de Bedrock en una imagen y revisarlo sin abrir el juego.

## Límites que ya nos han dado problemas

- **Juguetes de Gus que salen de la mano** (`Suelto.java`): cada pieza es una criatura `obra_juguete`, con las propiedades `cual`, `giro`, `abierto` y `cabeceo` (hasta 90 grados, solo en esta). Bedrock no puede cambiar el tamaño ni inclinar hacia los lados: la talla es la de `EN_BEDROCK` en `generar_juguetes.py`. El rayo del platillo mide siempre tres bloques, la nata de la cara llega como un casco y el nombre del detonador se escribe con luces.
- El paquete se descarga entero y el móvil tiene en la memoria todos los dibujos sin comprimir, se vean o no: cuatro bytes por punto, también los vacíos. Por eso las esculturas se recortan por donde acaba lo que se usa y los carteles van en una imagen justa (`imagenes(justa=True)`, en `generar_senales.py`), no en potencias de dos. Las esculturas y los gorros llevan además una paleta de 256 colores (`en_paleta`).
- Los dibujos animados de una entidad van con un archivo o una forma por fotograma (`fotogramas`, en `generar_bedrock.py`). `uv_anim` no hace nada con los materiales de serie: el juego dibuja la tira entera, aplastada en rayas. `despliegue/comprobar_bedrock.py` lo busca al empaquetar, y la imagen no se construye si queda alguno.
- Un bloque propio admite como mucho 16 valores por propiedad: por eso los muebles van en grupos de 16 (`mueble_0`, `mueble_1`...).
- Una propiedad de criatura que pasa de su máximo se queda en el máximo, sin avisar. El número de mueble (`mueble` en `ExtensionGeyser.java`) admite hasta 4095.
- La forma de un bloque no puede llegar a 22 píxeles hacia los lados ni a 30 hacia arriba, y tampoco puede estar vacía. Si se pasa, el juego no dibuja el bloque y no avisa en el servidor. El generador se queda en 21,9 y 29,9.
- Bedrock dibuja las dos caras de una lámina, se mire por donde se mire. Dos caras en el mismo plano salen a rayas: `separar`, en `generar_bedrock.py`, las aparta una décima de píxel. Un texto que gira hacia quien lo lee lleva solo la cara de delante.
- El color que se le pone a una entidad desde el paquete no se aplica con los materiales `entity_alphatest` y `entity_alphablend`: los colores van ya en el dibujo.
- La chispa de la cera de serie necesita un dato que Geyser no manda y llenaba de errores el registro del jugador. `particles/wax.json` la sustituye por una nuestra; la dibuja `chispa`, en `generar_bedrock.py`.
- Un objeto que se pinta con `controller.render.item_default` lleva siempre material y dibujo `enchanted`, aunque nunca se encante: sin ellos, Bedrock apunta dos errores por objeto al entrar. Lo busca `despliegue/comprobar_bedrock.py`. Y una casilla suelta (`common.container_item`) lleva solo `$item_collection_name`: con `collection_name` también, otro error.
- Con los gráficos «Vibrant Visuals», lo que brilla necesita su `.texture_set.json`.
- En las expresiones de `ui/*.json`, visto en un Bedrock real (1.26) y distinto de lo que parece: lo que parece un número no se escribe en una etiqueta ni se puede componer con ello, aunque salga de un texto, así que las cifras llevan delante un relleno que no se ve (`AvisosBedrock.campo`); restar un texto quita todas las veces que aparece; el recorte `'%.9s'` cuenta bytes, no letras; una medida con decimales no vale a través de una variable («20.00%»); una imagen con `texture` fija no hace caso a su `#texture`; `(A = 'x') and (B = 'y')` no es de fiar: mejor una letra distinta para cada caso; y una pieza a la que otra busca por su nombre (`source_control_name`) necesita el nombre escrito, no una variable.
- Más cosas de las expresiones de `ui/*.json` vistas allí: `(not …)` tampoco es de fiar sobre un campo sacado con varios recortes encajados, y actúa como si no estuviera (dejó la ruleta sin números): una letra para cada caso y solo igualdades; «offset» no admite variables, ni dentro de la lista; con `$container_title` no se puede operar, porque el resultado sale vacío, pero sí con una copia suya (`"$titulo": "$container_title"`) puesta en la pieza de fuera, y sirve para decidir qué piezas se crean (`ignored`); `collection_index` solo vale en una pieza que esté justo dentro de la que lleva `collection_name`: un piso más abajo, la casilla sale vacía y marcada; y `ScrollRail`, la barra de desplazamiento y el botón clásico no cambian al sustituir su dibujo, así que se les da otro con nombre propio (`PROPIOS`, en `generar_contenedores_bedrock.py`).
- También visto allí, en los textos: un texto que empieza por una cifra no se escribe en una etiqueta (`Aspecto.boton` le pone delante `§r`); `→ ← ✔ ✖ • ★ ♪ ⚔ ▶ €` hacen que el texto entero cambie a otra letra, más fina y más pequeña, y `… ■ × —`, no; para que `¤` y su número no se separen al final de una línea, entre los dos va un espacio de no separación (U+00A0). Una pieza de una lista no debe llamarse igual que otra de la ventana que la contiene: quien la busca por su nombre puede encontrar la otra.
- Bedrock solo tiene cofres de 27 y de 54 casillas. Las que no se usan y los botones lo dicen con unas marcas que no se ven al final de su nombre (`Botonera.cerrada` y `Botonera.enCofre`), que el paquete lee en `#hover_text`: no dibuja las primeras y pone los botones a un lado, con su nombre (`caja`, en `cofres_bedrock.py`). Ese nombre ocupa siempre 30 bytes, porque detrás el juego añade cosas suyas del objeto («Almacenamiento»). Los botones van siempre en las seis últimas casillas (`Botonera.plaza`). El dibujo de un bloque no sirve para tapar una casilla: sale como un cubo.
- Una figura recibe la luz del bloque en el que está su punto de apoyo. Si ese punto cae dentro de un muro o de la copa de un árbol, sale negra entera aunque lo que se ve esté al aire: hay que mover el punto a un bloque vacío y bajar el modelo lo mismo (`SUBE`, en `generar_bedrock.py`, y `enBedrock`, en `Comercios.java`, como en la casita de los pomelos).
- Bedrock no lee de la dimensión ni la altura del sol (`sun_angle`) ni su luz de ambiente (`ambient_light`), y Geyser le da a esos mundos la hora del End, que avanza. `HoraGeyser.java` les fija la hora: un mundo nuevo con el sol quieto se añade a su lista `HORAS` (el mediodía es 6000, y cada 15 grados, 1000 más).
- Los fallos del paquete solo se ven en el juego: Ajustes, Creador, «Activar el archivo de registro de contenido». En Windows se guarda en `%APPDATA%\Minecraft Bedrock\logs`.

## Versiones

Si cambias la versión de Floodgate o de EasyAuth, comprueba que `/vincular` sigue funcionando: con las cuentas unidas, desde Bedrock se entra sin contraseña, y desde Java se sigue pidiendo.

Geyser 2.12.2-b1352 es la última para Java 26.3 y admite Bedrock 26.40 a 26.71. Geyser ya solo saca versiones para
Java 26.4.1: cuando Bedrock se actualice más allá, habrá que subir el servidor de versión para que sigan entrando.
En consola no se puede escribir una dirección: hace falta un truco como BedrockConnect o una app que lo muestre como partida local. Por eso la guía y Ivy dicen que desde ahí no se puede entrar.
