# Relevo: cómo seguir con CalvosCraft

Para quien continúe el trabajo. Ya está fusionado en `main` y desplegado en producción en **`minecraft.calvos.gg`** (juego + web en Skyway).

## Prompt para copiar y pegar

```text
Continúas el servidor de Minecraft CalvosCraft, de la comunidad Calvos Inc. (calvos.gg / minecraft.calvos.gg).
Repositorio: NkrowOne/Calvoscraft, rama main (crea una rama nueva de trabajo y abre PR hacia main).

Antes de tocar nada lee RELEVO.md, README.md, servidor/BEDROCK.md y web/LEEME.md.
Es Minecraft Java 26.3 con Fabric, Java 25 y nombres de Mojang. No pases a 26.4.1: faltan 9 mods por actualizar.

Cómo quiero que trabajes:
- Háblame en español de España, corto y sin tecnicismos. Lo hecho, hecho y probado.
- Todo lo que ve el jugador va en español, con menús claros y pocos textos, paso a paso: nunca varias ventanas o avisos a la vez.
- Sin menciones a IA en ningún sitio (juego, web, instalador, commits). Lenguaje formal y cuidado, tuteando: frases completas y sin expresiones coloquiales («se paga», «te sobra», «a por ello»). Los vecinos e Ivy son la excepción, por decisión del dueño: humor gamberro de barrio, con tacos, pullas entre vecinos, chistes de bar y dobles sentidos, cada uno con su personalidad y no todos malhablados (quién es quién, en «Dónde se toca»). El chiste se entiende a la primera y la frase nombra aquello de lo que habla, porque se lee suelta en un bocadillo. Los objetivos, botones, avisos y errores siguen siendo neutros y precisos.
- Cuida muchísimo la interfaz de usuario (tamaños, centrado, contraste, también en ventana pequeña sin pantalla completa).
- Ciudad moderna y con vegetación, colorida sin pasarse, poco ladrillo. El rótulo «Calvos.gg» no se cambia: amarillo y blanco, borde negro y la Tierra a la izquierda.
- Las parcelas van vacías y en ellas se construye en modo creativo. Fuera de la ciudad hay PvP y no hay protección, y no se construye ni se rompe a menos de 4 chunks de la muralla.
- Mándame capturas reales del juego de lo que cambies (incluyendo pruebas en ventana pequeña 854×480 y pantalla normal) y propón ideas.
- No borres datos del servidor, no subas secretos y pregúntame antes de tocar los repositorios Skyway o IA-Calva-Ivy.

Empieza por la sección «Qué falta» de RELEVO.md. Prueba cada cambio dentro del juego antes de darlo por bueno y actualiza RELEVO.md al terminar.
```

## Qué está hecho y probado en el juego

- **Entrada**: con cuenta oficial, directo; sin ella, contraseña en una ventana en español (con CalvosCraft Launcher no hace falta escribirla). Al llegar sale el logo y luego una sola cosa: la bienvenida (la primera vez), el aviso del modpack o el del regalo. En las 10 primeras entradas, Ivy recuerda además en el chat que se le puede preguntar.
- **Ciudad** moderna generada por código. Entradas a ras de suelo, salidas del agua, interiores amueblados. **Se actualiza sola en mundos ya creados** (`Obras.java`): solo cambia los bloques que cambian en el dibujo y nunca toca las parcelas. Probado con un mundo viejo: 130.000 bloques en 9 segundos y las construcciones intactas.
- **Ivy** en la plaza, con medidas de jugador de Minecraft (aspecto aprobado por el dueño) y Nube, su gato blanco. Tiene menú propio: regalo diario con racha, encargo del día (150 monedas); al cobrar cualquiera de los dos se abre un recibo con cada premio, la racha y el saldo, y queda una línea en el chat, parcelas, cura y ayuda. `/menu` ya no lo abre a distancia: hay que ir a verla.
- **Mercado** en la plaza, atendido por Candela (clic en ella o en su puesto; `/mercado` te lleva, no lo abre a distancia). Tres pestañas: **Comprar** (muebles de una madera distinta cada día, materiales y caprichos), **Vender** (24 lotes de cosechas, caza y mina; cada día uno paga el doble) y **Jugadores** (pones algo tuyo con tu precio y te lo compran aunque no estés). Su sitio está en `ciudad.json`, clave `mercado`.
- **Armería** en la plaza, enfrente del mercado, atendida por Casilda Mandoble (`/armeria`; su sitio está en `ciudad.json`, clave `armeria`; si falta, la orden abre el menú donde esté el jugador). Cuatro pestañas: **Básico**, **Kits**, **Armas** y **Provisiones**. Lo básico (pan, manzanas, equipo de piedra y cuero) no se agota y su precio se mueve 4 monedas como máximo entre el más bajo y el más alto. Lo demás va de un 25 % menos a un 80 % más según lo que se compra y lo que queda, se repone solo en 24 horas, puede agotarse y tiene un límite diario por jugador (un tercio de las existencias). Los metales, el trigo, la ternera y el pescado que se venden a Candela reponen lo suyo. Los precios y las existencias se guardan en `world/calvoscraft/armeria.json`; si se borra, vuelven a los de partida.
- **Inmobiliaria**, atendida por Amparo Solares: parcelas en venta con su sitio en el plano de la ciudad. `/inmobiliaria` te lleva. Su puesto está en `ciudad.json`, clave `inmobiliaria`.
- **Misiones de los vecinos**: 14 historias de 5 capítulos. El vecino que necesita ayuda lleva un «!»; el clic abre su misión y, al terminarla, un recibo con la historia y el premio. Una línea arriba de la pantalla dice qué falta, con flecha y distancia. `/misiones` abre la libreta con los 14 vecinos: el clic en uno lleva hasta él y el ojo elige cuánto se ve la línea. Probados todos los tipos de tarea menos pescar, a 1600×900, a 854×480 y sin los gráficos del servidor.
- **Primeros pasos** de quien llega nuevo: Ivy, parcela, baúl morado, mercado y mundo salvaje, con la misma línea. Al acabar, una tirada gratis.
- **Vecinos** con nombre, historia y frases, que pasean solo por suelo firme (`comprobar.py` recorre las rutas de los 14). Ni ellos ni Ivy dicen nada si no se les hace clic derecho, por decisión del dueño. La frase sale delante de quien habla, bajo la cara, y se dibuja por encima de los bloques (`Bocadillo.java`): sobre la cabeza la tapaban los toldos, y a la altura del pecho, los mostradores. En Bedrock sale también encima de la barra de objetos; **noria** con luces, a la que se sube; **Calvomática** con tarjetas que pasan y frenan en el premio, y botón de ayuda.
- **Barrio norte** (`Ampliacion.java` y `Obras.java`): la ciudad crece 120 bloques hacia el norte, con 17 parcelas nuevas (15 medianas y 2 grandes), la plaza del Gran Cerezo, un ajedrez gigante, un jardín japonés, un invernadero, un lago con auditorio y calles arboladas en toda la ciudad. En un mundo ya creado se construye solo al arrancar: mira antes si hay construcciones de jugadores en ese terreno y, si las hay, no toca nada y avisa a los administradores. `/ampliacion` dice cómo va y qué ha encontrado; `/ampliacion aceptar` construye encima. Antes de empezar guarda una copia de esa zona en `world/calvoscraft/antes-del-barrio-norte`. Probado con un mundo nuevo y con uno antiguo: 1,2 millones de bloques en unos 40 segundos, las parcelas con dueño intactas y, si se corta a medias, continúa al volver a arrancar.
- **Caminos y desniveles** (`paseos.py` y `nivelar.py`): todas las calles tienen la misma altura de lado a lado, van en tramos llanos con escalones de media losa cada pocos bloques y conservan el dibujo del suelo; los patios de los chalés acaban en muros de piedra con seto; el paseo de la muralla va llano; los seis puentes del canal dejan paso a la orilla y los cortes de tierra se cubren de musgo o de piedra. Las parcelas conservan su altura.
- **Gran túnel de Calvos.gg** (`tunel.py`): cruza la colina del sur en línea recta (z 74 a 137). Portada con la cabeza calva del logotipo, arcos de luz, cúpula con un cristal colgado y dos guardianes con escudo.
- **Túnel del norte, bajo «CALVOSCRAFT»** (`tunel_norte.py`, z -123 a -62): más sobrio que el del sur, a petición de Edgar. Arcos de piedra clara cada cinco bloques, nichos con luz cálida y techo con casetones. El relieve se excava en la roca: el paso conserva sus diez bloques de ancho.
- **Puestos de la plaza** (`puestos.py`): la Armería (armas y comida) y la Inmobiliaria (compra y venta de parcelas), con toldo, mostrador, estantes con género y un tablón de anuncios. Solo es el sitio: el vendedor y el menú los pone cada tienda. Su lugar está en `ciudad.json`, claves `armeria` e `inmobiliaria`. Lo que se ve en los estantes lo coloca `Estantes.java`.
- **Paseos del río** (`ciudad.py` y `detalles.py`): a los dos lados del río, entre la ronda y la plaza, rectos, llanos y con cuatro bloques libres junto a las fachadas; los árboles, las mesas y los bancos quedan del lado del agua. Los puentes del este y del oeste son rectos. Las líneas blancas de la plaza deben quedar siempre despejadas.
- **Carteles** (`Senales.java`): 56 indicadores de flechas en los cruces, un pilar con el número junto a la entrada de cada parcela y seis planos con «Estás aquí». Cada barrio tiene su color. Lo que dice cada flecha no está escrito a mano: se mide a pie cuál es el camino más corto. Diseño elegido por el dueño entre dos variantes. En Bedrock se ven los mismos; probado con un jugador simulado, no con un móvil.
- **Sitios para tres esculturas más** (`salidas.py`), con el centro en x 36, z 67 (Barrio Este) y x −36, z 67 (Barrio Oeste), con el suelo a la altura 75, a los lados del lago del sur, y en x −80, z 201 (Barrio Sur), con el suelo a la altura 74, en un jardín con amapolas. Las tres miran al norte y en cada una cabe una obra de 12 × 12 y 18 de alto. Son para el kraken, el dragón y el gólem, en ese orden; mientras tanto, tres plazas con la corona en el suelo.
- **93 parcelas** (48 pequeñas, 35 medianas y 10 grandes), economía, gorros, auras, tumbas, marcador de calvas, chat con Ivy y puente con Discord.
- **Modpack**: instalador de Windows con ventana, Prism y Modrinth. Quien no lo lleva, o lo lleva viejo, ve al entrar una línea en el chat con un botón, como mucho una vez por semana y por versión.
- **CalvosCraft Launcher** (repositorio `NkrowOne/CalvosCraft-Launcher`): instala el modpack que anuncia la web en `/api/launcher/manifest.json`, crea la cuenta y entra sin escribir la contraseña y con la skin elegida. El mod lee la sesión de `.calvoscraft-launcher/launch-session.json`, la borra en el acto y solo manda la contraseña a `minecraft.calvos.gg`. Si la contraseña no es correcta, el servidor avisa al mod, que no la repite en esa partida y deja escrito `launch-result.json` para que el launcher pida otra. El launcher dice también si el jugador ha elegido «Iniciar sesión» o «Registrarse» (`account_action`): con lo primero, un nombre sin cuenta no crea ninguna, y con lo segundo, un nombre ocupado se explica. Los dos motivos llegan en el mismo archivo (`no_account` y `name_taken`). No hay ninguna consulta de cuentas fuera del juego, a propósito: serviría para averiguar nombres y probar contraseñas. Las skins solo se aceptan de `textures.minecraft.net`, una cada 30 segundos, y no se vuelven a pedir si el jugador ya la lleva; si fallan, se le dice. Probado de principio a fin en Linux: cuenta nueva, volver a entrar, contraseña incorrecta y otra dirección (allí no la manda).
- **Los gráficos del servidor son obligatorios** en Java (3 MB, se cargan solos; decisión del dueño). En Bedrock no: `AbstractProviderMixin` se los manda como opcionales, porque Geyser contesta «ya los tengo» si son obligatorios y les saldrían los menús dibujados, rotos. Allí salen menús sencillos.
- **Persistencia**: antes de cada versión nueva se guarda una copia del volumen en `/data/copias` (`despliegue/arrancar.sh`), y `restaurar` vuelve a ella. Además, `Copias.java` hace una cada hora con el juego en marcha, en `/data/copias/horas`: copia desde otro hilo y a 40 MB/s, aprovecha el autoguardado del juego y enlaza lo que no ha cambiado (nunca un archivo vivo). `herramientas/pruebas/despliegue.sh` repite lo que hace Skyway y comprueba que siguen el dueño, lo construido, el cofre y las monedas. Al arrancar, el registro dice cuántas parcelas con dueño ha leído («Datos conservados»).
- **Comprobar un despliegue**: que el servidor responda no basta, porque si falla la construcción sigue en marcha la versión anterior (pasó el 30 de diciembre). `https://minecraft.calvos.gg/api/estado` dice en `version` la que lleva el juego: la primera parte tiene que ser la de `calvoscraft/modpack.txt` del mod que sirve la web; la segunda es la huella de `/servidor/version`, que el registro repite en «Arrancando la versión…». Antes de fusionar cambios en `Dockerfile` o `mod/build.gradle`, construir la imagen entera con `docker build --no-cache`: el primer paso compila sin `src`, así que `build.gradle` no puede dar por hecho que exista ningún archivo de ahí.
- **Muebles de casa**: 228 piezas propias (`casa:…`) para salón, cocina, baño y jardín, en 16 colores. Se fabrican o se compran a Candela en `Mercado`, páginas 2 y 3 de «Comprar».
- **Cocina** (Farmer's Delight), **bebidas** (Brewery) y **ajedrez** (PolyChess): solo en el servidor; quien entra no instala nada. Los cultivos nuevos crecen silvestres en las zonas del mundo que se generen a partir de ahora. El libro de bebidas explica cómo prepararlas; el caldero se remueve con una pala, además de con un palo (con un palo en la mano, Litematica muestra sus textos). Un aldeano granjero cambia los cultivos nuevos por esmeraldas al mismo ritmo que los de siempre.
- **Bedrock** con Geyser y Floodgate. Menús sencillos y muebles, platos y bebidas de los mods con su forma; probado con un jugador simulado, no con un móvil.

## Reglas del juego

**Parcelas**
- Cada jugador puede reclamar hasta 3 parcelas gratuitas al día (`Parcelas.RECLAMOS_AL_DIA`). Al dejar la tercera, la confirmación avisa de que hay que esperar a mañana.
- Pequeña (14×14) gratis, mediana (32×32) 3000 monedas (antes 1500), grande (72×72) 15 000 (antes 6000); quien ya las tiene las conserva. Una de cada, en ese orden.
- La **entrada** es un arco de piedra con faroles sobre el camino, con una placa que dice de quién es. Al hacer clic en la placa, o en el baúl morado si no es tuya, se abre su menú, que solo invita a comprar a quien le toca ese tamaño y tiene las monedas.
- Al dejar una se vacía y no se devuelve el dinero. Quien deja la pequeña teniendo otra puede coger otra pequeña gratis.
- **Inmobiliaria** (`/inmobiliaria`, Amparo en la plaza o la placa de la entrada): los jugadores se venden entre ellos las medianas y las grandes.
  - Precio entre la mitad y el triple del oficial. Al precio de la ciudad no hay límite de pagos; si es otro, la diferencia cuenta para quien la entrega (`Traspasos.impideVenta`), y quien no tiene margen no puede ponerla tan barata. Quien vende recibe el 90 %; el resto desaparece del juego («Comisión de las parcelas» en `/monedas semana`).
  - Las dos partes necesitan 3 horas de juego activo, y quien compra, que le toque ese tamaño.
  - Se entrega siempre vacía: las personas y las mascotas salen a la puerta, se borra todo y, hasta que termina, nadie construye en ella (`Titulo.porVaciar`; si el servidor se corta, sigue al arrancar). Los amigos de quien vende pierden el permiso.
  - Al poner algo en venta se avisa en el chat, una vez al día por jugador. Si quien vende no está, lo lee al volver (`Cuenta.avisos`).
- Los amigos construyen y abren cofres también cuando el dueño no está. Se añaden y se retiran en `/amigos`, en la placa de la entrada o en `/ayuda`; la ventana ofrece con un botón a los jugadores conectados más cercanos.
- De visita no se recibe daño, no se rompe nada y no se pisan los cultivos.
- **Modo creativo**: se activa al abrir el **baúl morado** de la entrada de tu parcela, o de la de un amigo (también con `/creativo`, desde la placa o, con el inventario vacío, solo con entrar). El baúl solo hace eso (decisión del dueño): la parcela se gestiona en la placa de la entrada. El baúl guarda el inventario completo, con la armadura y la otra mano. Al abrirlo otra vez, al salir o al desconectarte, lo creado desaparece y recuperas todo en su sitio, además de vida, hambre y experiencia. Se vuela con dos saltos. Al salir volando se cae a velocidad normal, porque en la ciudad no hay daño. Solo quien cruza la muralla en vuelo baja con caída lenta, que termina al tocar el suelo o el agua.
- **Margen**: puedes asomarte 5 bloques fuera de la parcela, aunque solo se construye dentro. Más lejos, una línea discreta sobre la barra de objetos cuenta 4 segundos para volver antes de pasar a supervivencia. Al teletransportarte o cruzar la muralla, pasas en el acto. En la ciudad no hay daño por caída.
- Lo guardado va en el archivo de cada jugador, no en el bloque: si el servidor se corta, al volver a entrar se devuelve sin perder ni duplicar nada. `/baul` es otra cosa: el cofre personal.
- Nada creado puede salir: ni objetos, ni animales, ni por dispensadores, ni con un apagón.
- **Cofres de las parcelas**: se usan en modo creativo. En supervivencia son decorativos: al abrirlos, un aviso remite al baúl de la ciudad (`/baul`). Las baldas y el cofre del mod de muebles siguen la misma regla (`MuebleQueGuardaMixin`).
- **Criaturas**: 3 en la parcela pequeña, 5 en la mediana y 7 en la grande (`Obra.criaturas`), sin contar vehículos ni soportes. No dejan nada en el suelo: ni botín, ni lana, ni huevos, ni experiencia, y vencerlas no cuenta para misiones ni progresos.
- **Vencer criaturas en la ciudad**: solo las que están dentro de tu parcela o de la de un amigo, también en supervivencia. En las calles y en las demás parcelas no se les hace daño (`Proteccion.puedeGolpear`).
- **Soportes de armadura, estatuas, monturas y alforjas** creados en una parcela: solo se usan en modo creativo. Un animal o un vehículo traído de fuera sigue siendo de supervivencia: en su parcela, su dueño lo monta, lo recoge y conserva lo que suelte (`Obra.deFuera`). Fuera de la ciudad no hay límites.
- **Tirar objetos al suelo**: permitido en supervivencia en toda la ciudad y se pueden volver a recoger. Vaciar así el inventario no activa el modo creativo.
- **Vendedor ambulante**: comercia con cualquiera, también en la calle, y siempre se le ve: no bebe pociones ni se queda invisible (`WanderingTraderMixin`). En la ciudad no hay invasiones ni fantasmas.
- **Baúl** (`/baul` o el menú de ayuda): 54 huecos personales, o 108 en tres páginas para quien lo amplía por 2500 monedas, accesible desde cualquier punto de la ciudad. Es donde se guardan las cosas de supervivencia. En modo creativo no se abre: un aviso en el chat ofrece salir y abrirlo con un clic.
- Las parcelas de antes del modo creativo se convierten solas la primera vez que entra su dueño: lo que había en los cofres pasa a su baúl y los bloques se quedan (`Mudanza.java`).
- Quien se desconecta en parcela ajena vuelve ahí mismo; como no puede tocar nada, no pasa nada.

**Comandos**
- Un jugador solo ve y solo puede usar los comandos que le sirven, tanto los nuestros como los de Minecraft y los de los mods (de 94 a 33). Los demás contestan que ese comando no existe o no está disponible y remiten a `/ayuda` y a Ivy. Los administradores conservan todos.
- La lista está en `Ordenes.VISIBLES`. **Un comando nuevo, nuestro o de un mod, queda oculto para los jugadores hasta que se añade ahí.** Todo comando que ejecute un botón de una ventana o del chat debe estar en la lista: si no, el juego pide confirmación antes de ejecutarlo.
- **Nombres en español** (`Nombres.java`): `/casa`, `/ir`, `/traer`, `/aceptar`, `/rechazar`, `/mensaje`, `/responder`, `/correo`, `/ignorar`, `/pagar`, `/skin`, `/contrasena`, `/recetas`, `/muebles`, `/sentarse` y `/clasificacion`. Los anteriores (`/home`, `/tpa`, `/msg`, `/calvas`…) funcionan sin salir en la lista. Los botones de Solstice pasan por `Nombres.boton`, para que ejecuten los nuevos. Los nombres van sin tildes ni eñes, por Bedrock.
- `Ordenes.COSTUMBRES` entiende lo que se escribe por intuición: `/tp`, `/plaza`, `/tienda`, `/dinero`… A los administradores solo les afecta si el comando no existe. Si hay una errata, el aviso propone el más parecido.
- `Ordenes.OCULTOS` son los que funcionan sin aparecer en la lista: alias (`/p`, `/w`, `/tell`, `/spawn`, `/menu`, `/help`) y los de EasyAuth.
- **Unir las cuentas de Java y de Bedrock** (`Cuentas.java`, `/vincular`): código de seis cifras que da Java y se escribe en Bedrock. En las dos se juega con la partida de Java; la de Bedrock se queda guardada, sin mezclarse. `/vincular separar` lo deshace. Para saber si alguien juega desde Bedrock hay que usar `Bedrock.es(...)`, nunca mirar el identificador ni el punto del nombre (detalles en `servidor/BEDROCK.md`).
- No hay que registrar variantes con tilde: `Ordenes.corregir` ignora tildes y mayúsculas (`/Baúl` es `/baul`), también en Bedrock.

**Viajes**
- `/parcela`, `/noria`, `/salvaje` y `/calvomatica` solo desde la ciudad.
- `/ciudad` y `/home` desde fuera: 5 segundos sin moverse. En combate, ninguno.
- `/sethome` solo en tu parcela o fuera de la ciudad.
- **Franja protegida**: 4 chunks (64 bloques) alrededor de la muralla, que por el norte llega ahora 120 bloques más lejos. No se puede construir ni romper, salvo tumbas y fuego (`Proteccion.FRANJA`). El límite queda en x −289 y 288, z 288 por el sur y z −409 por el norte (−289 mientras no se construya el barrio norte).
- **`/gamemode creative`** (solo administradores, también en `/admin` → Mi modo): vale en todo el servidor y se mantiene hasta que se cambie, aunque se cruce una parcela. Si se construía en una, antes se recupera el inventario. Mientras dura, el mercado no está disponible.
- **Avisos de protección** («Esta zona es común…», «Parcela de…», «Zona protegida…»): solo al ir a colocar algo (bloques, cubos llenos, cuadros, soportes, barcas, vagonetas o huevos), y el mismo no se repite hasta pasados 5 segundos. Con la mano vacía, con una herramienta o al romper se impide sin decir nada (`Proteccion.coloca` y `Proteccion.decir`).
- **`/construir`** (solo administradores): activa y desactiva el permiso de construir y romper en cualquier lugar. Un texto en la parte superior lo recuerda y se apaga al salir del servidor (`Construir.java`). Es una barra de jefe azul, que el paquete de recursos hace transparente: no usar ese color para una barra que deba verse.
- `/salvaje` lleva a sitios ya generados por adelantado (hasta 12 en reserva) para no dar tirones.

**Muerte y combate**
- La tumba guarda las cosas 8 minutos. `/tumba` acerca una vez por muerte. Su contenido se ve de lejos con la brújula, pero solo se saca allí.
- Al vencer a una criatura puede caer su cabeza (entre el 2 % y el 20 %, según cuál). Las crías de animales no sueltan nada.
- Las mazmorras (Roguelike Dungeons) solo aparecen en terreno que se genere después de instalarlas, a más de 636 bloques del centro de la ciudad por el este, el sur o el oeste, y a más de 756 por el norte, donde está el barrio nuevo.
- Desconectarse en combate es morir.

**Los Juegos del Calvo (`/juegos`)**
- Partidas cortas en grupo, en un mundo aparte (`calvoscraft:juegos`): la ciudad no se toca. Seis juegos: **La calva resbaladiza** (se empuja a los demás con un bacalao, y la calva estornuda y se llena de champú), **El menú del día** (el suelo son platos que desaparecen al pisarlos), **La patata caliente** (quien la tiene al explotar queda fuera), **Simón dice** (se obedece solo si lo dice Simón: hay trampas, y cada vez queda menos tiempo), **Brocha gorda** (dos equipos pintan un retrato gigante; gana el que más lienzo cubre) y **El Rey Creeper**, entre todos contra un ejército y su jefe. Sin compañía se puede jugar a El menú del día y a Simón dice, por el récord, y a El Rey Creeper.
- El Rey Creeper: en el patio de una fortaleza en ruinas, cinco oleadas de criaturas normales de Minecraft (zombis; arqueros; arañas; creepers y momias; la guardia real, con su capitán) que entran por tres puertas, y después el rey, que sale por el portón y sigue pidiendo refuerzos. Es el único juego donde se pierde salud: se juega con espada, arco, escudo y armadura prestados. Quien cae vuelve cuando los demás acaban la oleada; sin compañía hay una segunda oportunidad. Lo que hace el rey lo avisa: se hincha y explota, embiste (rompe lo que pilla; si se estampa, se marea y recibe el doble), ilumina la corona (deslumbra a quien lo mira) y lanza dinamita. A dos tercios y a un tercio de su vida llama a la guardia y no recibe daño hasta que caiga.
- El escenario del Rey Creeper no lleva figuras ni dibujos hechos con bloques, por decisión de Edgar, y vale para los siguientes: solo arquitectura y paisaje. El patio se coloca antes de cada partida; las montañas, el río y las ruinas de alrededor (`structure/juegos/entorno`), una vez por arranque.
- La dificultad crece con cada oleada y con los que juegan: número de criaturas, salud, daño y refuerzos. Los números están al principio de `Fortaleza.java` y en `empezarOleada`, `nacer` y `dano`.
- Premio del Rey Creeper, para todos los que han jugado: si cae, 30 monedas más 5 por participante, hasta 80; sin compañía, 20. Si no cae, 5 por oleada superada, o la mitad sin compañía. La primera victoria da la **Corona del Rey Creeper**, para ponérsela.
- Cada media hora se anuncia una partida si hay dos jugadores o más; si nadie se apunta, el siguiente aviso tarda el doble, hasta dos horas. Cualquiera puede convocar la suya. Empieza al minuto, o en 8 segundos si ya se han apuntado todos.
- Al entrar se guardan inventario, armadura, experiencia, efectos y posición, y se devuelven al salir, al desconectarse o si el servidor se corta. Dentro no se pierde nada, y solo hay daño contra el Rey Creeper. Los eliminados y los que llegan tarde miran desde la grada y tiran tomates.
- Premios: 40, 25 y 15 monedas (la mitad si son dos jugadores), con un máximo de 120 al día. Cada partida da 3, 2 y 1 puntos. El título se ve también en «Mi colección». El lunes, quien más tenga recibe 300 monedas y el título **Máquina** hasta el lunes siguiente, siempre que hayan puntuado tres jugadores.
- **Asalto del fin de semana**: los sábados y los domingos, a las 12:00, a las 18:00 y a las 22:00 (hora peninsular), se convoca al Rey Creeper para todos los conectados, con un aviso diez minutos antes. La primera victoria de cada fin de semana da 200 monedas y una tirada gratis en la Calvomática, aparte del máximo diario. Las horas y el premio están al principio de `Asalto.java`. Para probarlo sin esperar al sábado, arrancar el servidor con `-Dcalvoscraft.asalto=5` (minutos que faltan).
- Los administradores los activan y desactivan en `/admin` → Servidor, o con `/juegos activar` y `/juegos desactivar`. `/juegos terminar` corta la partida en curso.

**Globo de carga (`/globo`)**
- Con alguien conectado, cada 45 minutos aterriza un globo en el mundo salvaje, a entre 170 y 400 bloques de la muralla, y se avisa en el chat. `/globo` pone en la línea de arriba la flecha y la distancia. Lo guardan tres saqueadores y un vindicador: el cofre no se abre hasta vencerlos. Quien lo abre primero cobra 50 monedas, dentro del máximo diario de los juegos. Despega 2 minutos después de abrirse, o a los 25 si nadie lo abre.
- Solo aterriza en un llano seco, sin construcciones ni árboles altos y donde apenas ha estado nadie. No quita ningún bloque: solo hierba y flores, que quedan apuntadas en `world/calvoscraft/globo.json` y se reponen al irse o en el arranque siguiente. Mientras está, nadie puede romper ni colocar nada junto a él.
- Para probarlo sin esperar, arrancar el servidor con `-Dcalvoscraft.globo=1` (minutos hasta el primero).

**Monedas**
- Se ganan con el regalo de Ivy, el encargo del día, el de la semana, las misiones de los vecinos, los logros de Minecraft (20, 50 o 150) y las ventas a Candela. Las calvas de otros jugadores no dan monedas.
- **Encargo de la semana** (`Semana.java`): cada lunes un vecino distinto propone tres tareas (once semanas diferentes, que después se repiten). Cada una paga 100 monedas y completar las tres añade otras 100: 400 en total. Se cobran solas, con aviso en el chat, y se ven en `/perfil encargos`, junto al encargo del día. Con cuatro semanas completas se consigue el título «Currante». Para probar otras semanas, `-Dcalvoscraft.semana=N` adelanta N.
- **Se busca** (`/sebusca`, `SeBusca.java`): cualquiera ofrece monedas a quien derrote a un jugador fuera de la ciudad. De 50 a 1000 por persona, con los mismos límites que `/pagar` y tres horas de juego activo para quien paga y para quien es buscado. Quien gana el combate cobra el 90 %; el 10 % desaparece. Nadie cobra lo que ha puesto él mismo, y lo que no se cobra en siete días se devuelve.
- Candela compra hasta 300 monedas al día por jugador. Así una granja automática no rompe los precios.
- Entre jugadores: 5 cosas a la vez cada uno, 14 días a la vista y luego solo las ve su dueño para recogerlas. El 10 % del precio desaparece. Vender y comprar pide 3 horas de juego activo.
- Lo que cuesta 200 o más pide un segundo clic.
- El vuelo de pago ya no existe: es parte del modo creativo. A quien le quedaba tiempo se le devuelven 300 monedas por hora.
- Enviar monedas pide 3 horas de juego activo y no pasa de 500 al día; cada jugador recibe como mucho 1000 al día.
- **Juego activo** (`Economia.tick`): los minutos en los que el jugador ha hecho algo en los dos últimos. Conectado sin hacer nada no suma. A quien ya jugaba le vale todo su tiempo anterior.
- **Pagos entre jugadores** (`Traspasos.java`): cada hora de juego activo permite entregar 500 monedas a otros, y lo que se recibe de ellos se descuenta. Cuentan los envíos, las compras en el mercado de jugadores, las parcelas y «Se busca». Todo pago nuevo entre jugadores debe pasar por `impide`, `sale` y `entra`. Lo que tiene un precio en la ciudad, como una parcela, usa `impideVenta`: solo cuenta la diferencia con ese precio, que `Parcelas.vender` apunta al cobrar.
- **Encargos** (`Rehechos.java`): no cuentan los bloques puestos por jugadores, los brotes arrancados o replantados en el mismo sitio ni las plantas sin crecer. Se guarda en cada chunk, así que se conserva tras un reinicio.
- **Si el servidor se corta**: los progresos se guardan al pagarlos y una tirada de la Calvomática sin entregar se devuelve al volver a entrar.
- `/monedas` abre **Mis monedas**: baúl ampliado (2500), «Mi colección», la estatua que se esté levantando (`/monedas estatua`) y «Se busca». Las seis entradas de parcela (de 800 a 2500, valen para todas las del jugador) y los seis títulos para el chat (500) se compran desde ahí en «Mi perfil». Desde 200 monedas pide un segundo clic. Nada de esto da ventaja en los combates (el equipo se compra en la armería).
- **Las obras de la ciudad** (`Monumento.java`, una detrás de otra): **la Gran Calva**, un moái con la calva y el bigote de oro, en el Barrio Norte, junto a la plaza del Gran Cerezo; **el kraken**, con un barco pirata en un tentáculo, en el Barrio Este; **el dragón**, enroscado en una torre, en el Barrio Oeste; y **el gólem**, que ofrece una amapola con la gata Nube en la cabeza, en el Barrio Sur. Las cuatro y su orden los ha elegido el dueño. Se levantan en cinco fases, que se pagan entre todos. Cada fase pide 1000 monedas por jugador activo esa semana (mínimo 3000), fijadas al empezarla. La placa muestra a los cinco que más han aportado.
- **Premios por aportar** (`Recompensas.java`, `Miniaturas.java`; se ven en `/perfil estatuas`): los mismos seis en cada obra. Con 500 monedas aportadas, un título («Pelón»; «Lobo de mar»; «Domadragones»; «Guardián») y algo para la cabeza (casco de obra; parche; cuernos; corona de flores); con 1500, algo más vistoso (bigote de oro; tricornio; casco del dragón; casco del gólem). Al terminar la obra, los tres primeros reciben la estatua en miniatura para su parcela, y los cinco primeros, una corona (laurel; pulpo, cría de dragón o gata de oro) y su figura en la plaza (el primero, de pie sobre la estatua). Son personales: no se venden, nadie más puede llevarlos y, si se pierden, se recogen otra vez. Los dibujos salen de `herramientas/generar_recompensas.py`.
- **Al terminar una obra**, el regalo diario de Ivy es doble durante los tres días siguientes, y en el sitio de la obra que viene aparece el solar con la fecha en que empieza: una semana después (decidido por el dueño). Ese día se anuncia en el chat y en Discord. Las obras que aún no tocan no se ven ni se anuncian.
- **Para añadir una obra**: la escultura en `herramientas/` (como `kraken.py`); su clave en `OBRAS` de `generar_monumento.py` y de `generar_menu_monedas.py`, en `PIEZAS` y `MINIATURAS` de `generar_recompensas.py` y en `OTRAS` de `generar_bedrock.py`; su sitio en `obras.json`; una constante en `Monumento.java`; su bloque en `Miniaturas.disfraz`, y su título en `generar_chat.py`. Después se pasan esos guiones y `generar_menu_coleccion.py`. Para las miniaturas de Bedrock ya no quedan estados libres ni en el bloque de ensamblaje ni en el de estructuras: la quinta obra necesitará otro. La clave no se puede cambiar después: con ella se guarda lo aportado.
- **Mi perfil** (`/perfil`, o la tecla C con el modpack): el único menú de lo que es del jugador. Reúne misiones pendientes, encargos, regalo, progresos y «Mi colección» (títulos, gorros, auras, entradas y premios de las estatuas), donde se compra, se pone y se quita. También abre una sección: `/perfil misiones, encargos, progresos, coleccion, titulos, gorros, auras, entradas o estatuas`. Reparto: el baúl morado guarda objetos, la placa de la entrada gestiona la parcela y lo personal va aquí. Lo nuevo que se gane o se compre se añade en `Coleccion.java`, no en otro menú.
- **Diseño de los menús** (elegido por el dueño: panel con cabecera azul marino, a juego con la lista de jugadores). Con el modpack, toda ventana abierta con `Ventanas.abrir` la dibuja `cliente/VentanaPropia.java`; sin él sale la de Minecraft, con los mismos botones, y en Bedrock, una lista. Un menú nuevo no necesita nada más. Para enriquecerlo, en `Ventanas`: `boton(objeto, …)` pone un objeto de Minecraft como icono, `deJugador` su cara, `principal` lo rellena de azul, y `tabla`, `cifras`, `barra` y `despues` colocan los datos. Un nombre en `&c` sale en rojo: solo para lo que borra o sanciona. Los iconos van sin recuadro de color. En los cofres dibujados (`Botonera`), `boton` admite el rectángulo exacto de su dibujo, que es lo que se ilumina y se hunde al pulsarlo; el recuadro blanco de Minecraft queda para el inventario y los objetos que se eligen de un hueco. En los menús de cofre, el icono de una línea se pone con `iconoDeLinea` (a tres cuartos, para que no toque los bordes); si es un objeto nuevo, hay que repetir `herramientas/generar_iconos_menu.py`.
- `/monedas semana [hace]` (administradores): monedas creadas y gastadas por motivos, hasta 12 semanas. Sirve para ver si sobran monedas.

**Misiones**
- Una a la vez y dos capítulos al día. Cada historia paga 40, 50, 60, 70 y 80 monedas, y al final el gorro del vecino, que no se vende en ningún sitio.
- Dejar una misión no tiene coste. El capítulo se repite desde el principio.
- Las tareas con tiempo empiezan al hablar con el vecino. Se repiten sin límite, y los viajes rápidos no cuentan.
- Los primeros pasos no se enseñan a quien ya jugaba antes.

**Lo que no se puede hacer** (probado): sacar agua, lava, arena, pistones o dispensadores de una parcela a la calle o a la de al lado; romper cuadros, soportes o vagonetas a flechazos; abrir un portal del Nether que salga en la ciudad; cobrar dos veces el encargo o el regalo.

**Dentro de la muralla** (probado)
- Lo que crece (árboles, musgo, sculk) se queda en la parcela donde empezó. Lo limita `Crecer.java`.
- Los rayos no prenden. En las calles y en las parcelas libres solo arde el fuego del dibujo y el que está sobre netherrack o un bloque de magma.
- Un mueble o una cama tiene que caber entero en la parcela.
- `/audioplayer`: los jugadores solo suben sonidos con `filebin`; las demás formas son de administradores.

## Qué falta

1. **Probar en el mundo real**: un móvil con Bedrock, la voz entre dos personas, el instalador en un Windows de verdad, el modpack en Prism y Modrinth, el puente con Discord y 30 jugadores a la vez.
2. **Firma del instalador**: el dueño ha elegido SignPath y falta abrir la cuenta y enviar la solicitud (`instalador/LEEME.md`). Mientras tanto, no toques `instalador/`. No quiere publicar el modpack en Modrinth.
3. **CalvosCraft Launcher**: la 1.1.0 está preparada y sin publicar. Se publica al crear la etiqueta `v1.1.0` en su `main`, y desde ese momento los launchers instalados se actualizan. Falta probarlo en Windows y Mac y con una cuenta de Microsoft real, y registrar un identificador propio en Microsoft (los pasos están en su `README.md`).
4. **Pendiente de permiso del dueño**: enlace a `minecraft.calvos.gg` desde `calvos.gg`, que está en el repositorio `IA-Calva-Ivy`.
5. **Ideas sin empezar**: concurso de construcción y circuito de parkour.

## Dónde se toca cada cosa

| Quiero cambiar | Está en |
|---|---|
| La ciudad | `herramientas/ciudad/`; `python3 ciudad.py` escribe `ciudad.bin` y `python3 comprobar.py` la recorre como un jugador y avisa si algo estorba o atrapa |
| Los muebles de cada local | `herramientas/ciudad/interiores.py` (mods PolyDecorations y Toms Server Additions, que deben estar en el servidor) |
| La noria: dibujo; movimiento y paseo; versión de Bedrock; andén y taquilla | `herramientas/generar_noria.py` (escribe los modelos de Java y de Bedrock); `mod/.../ciudad/Noria.java`; `NoriaBedrock.java` y `mod/.../red/ExtensionGeyser.java`; `noria_base` en `herramientas/ciudad/moderno.py` |
| El fondo redondeado de nombres, frases y avisos flotantes (todo letrero nuevo debe usarlo) | `mod/.../ciudad/Globo.java` y `herramientas/generar_globos.py` (comparten medidas) |
| La Calvomática: turnos, sonidos y avisos; tira de tarjetas; ventanas; dibujos | `mod/.../juego/Calvomatica.java`, `Ruleta.java`, `VentanaCalvomatica.java` y `herramientas/generar_tarjetas.py` (hay que pasarlo al añadir un premio en `Premios.java`) |
| Los muebles de casa: piezas, colores, recetas y nombres | `herramientas/generar_casa.py`; precios, en `CASA` de `mod/.../juego/Mercado.java` |
| Dibujos de las bebidas | `herramientas/generar_bebidas.py` |
| Textos en español de la cocina, las bebidas y el ajedrez | `mod/src/main/resources/resourcepacks/servidor/data/{farmersdelight,farmers-delight-patch,brewery,polychess}/lang/es_es.json`; `PaqueteRecursos.java` los pone encima de los de cada mod |
| Qué bloque normal ve en cada mueble quien entra desde Bedrock o sin gráficos | `mod/.../ciudad/Muebles.java`; el aviso del chat está en `juego/Vistas.java` |
| La tumba: lápida, cabeza y texto flotante | `herramientas/generar_tumba.py` (dibujo, colocación y texto, para Java y Bedrock) y `mod/.../ciudad/Tumbas.java` (Bedrock); el paquete de gráficos de Bedrock es `servidor/bedrock/` |
| Cabezas de criaturas: cuáles, probabilidad y nombre | `herramientas/generar_cabezas.py` (tablas `cabezas/` y dibujos para Bedrock, a partir de Jodek's Mob Heads, licencia MIT) y `mod/.../juego/Cabezas.java` |
| Mazmorras: tamaño y frecuencia; distancia a la ciudad y textos | `servidor/config/roguelike-dungeons.json`; `mod/.../juego/Mazmorras.java` |
| Desde qué distancia se ve la marca «Última muerte» de los mapas de Xaero (2.000 bloques) | `mod/.../cliente/UltimaMuerte.java`. Los ajustes de Xaero no la limitan |
| El chat: caras, iconos de los avisos, etiquetas de los títulos, letra y colores | `mod/.../juego/Chat.java` (lo aplica solo a todo lo que se envía: se escribe como siempre, con `Texto.aviso`; lo que dice un vecino, con `Chat.vecino`), `servidor/config/solstice/config.conf` y `locale.json` (formato de los mensajes de los jugadores), `herramientas/generar_chat.py` (dibujos; se pasa después de `generar_recursos.py` y al añadir un título) y `herramientas/letras/fredoka_fina.ttf` (la letra de los mensajes). Un aviso con fondo de color: `Texto.destacado`, solo para lo que se anuncia a todos, y sus colores en `Chat.BANDAS`. Con el modpack, la separación entre mensajes, los grupos de una misma persona y el fondo los pone `cliente/ChatPropio.java`, y la caja donde se escribe, `cliente/CajaDelChat.java`; sin él, el juego no deja separar las líneas. En Bedrock sale el texto de reserva |
| Fondo redondeado de las marcas de los mapas que se ven en el mundo | `mod/.../cliente/FondoRedondo.java` (mismos colores y medidas que `Globo.java`) |
| Textos en español de los mods que ve el jugador | `mod/src/main/resources/assets/<mod>/lang/es_es.json` (ganan a los que trae cada mod gracias a `ClientLanguageMixin`); FallingTree, que solo está en el servidor, en `mod/src/main/resources/resourcepacks/servidor/data/fallingtree/lang/es_es.json`; los que un mod lleva escritos en su código, en `mod/.../cliente/TextosFijos.java` y los mixins `Xaero*Mixin` |
| Avisos para donar que no se muestran (Xaero, Sodium y Emotecraft) | `mod/.../cliente/AvisosDeXaero.java`, `SodiumDonativosMixin`, `SodiumAvisoMixin` y `EmotecraftDonativosMixin`. Los autores y sus enlaces siguen en la lista de mods |
| Nombre del servidor en las listas de los mapas de Xaero | `mod/.../mixin/GuiWaypointContainersMixin.java`: cambia el texto, no la carpeta con los mapas y las marcas |
| Aviso de reinicio: cuándo y qué dice; el panel de arriba | `mod/.../juego/Reinicio.java`; el dibujo, `herramientas/generar_aviso_reinicio.py`. Usa el color morado de las barras de jefe: no emplearlo para otra cosa |
| Menús, textos, logos y dibujos de botones | `mod/.../juego/Ventanas.java`, `Bienvenida.java` y `herramientas/generar_recursos.py` |
| El menú de Ivy | `herramientas/generar_menu_ivy.py` lo dibuja y `mod/.../juego/MenuIvy.java` le da vida |
| El mercado: qué se compra, qué se vende y precios | `mod/.../juego/Mercado.java`; las ventas entre jugadores, `Puestos.java`, y sus límites, `Traspasos.java`; el dibujo, `herramientas/generar_menu_mercado.py`. Ivy y Candela comparten `Botonera.java` y `Lamina.java` |
| La armería: catálogo y precios de partida | `mod/.../juego/Armeria.java`; cómo se mueven los precios y las existencias, `Existencias.java`; el dibujo, `herramientas/generar_menu_armeria.py`. Quién abre qué en cada puesto de la plaza, `Mostrador.java` (y `puesto` en `vecinos.json`) |
| El barrio norte y las calles arboladas | `herramientas/ciudad/`: `norte.py` (terreno, parcelas y muralla), `paseos.py` (calles), `rincones.py` (avenida, plaza y paseo del lago), `parques.py`, `tunel.py` (el gran túnel del sur), `tunel_norte.py` y `nivelar.py` (muros, rampas y desniveles). `ciudad.py` los une y `comprobar.py` revisa el resultado |
| Los carteles: qué dicen y dónde van; cómo son; el plano; lo que ve cada jugador | `herramientas/ciudad/senalizar.py` escribe `senales.json` y vuelve a dibujar la ciudad; `herramientas/generar_senales.py` hace los modelos de Java y de Bedrock; `herramientas/plano_ciudad.py`; `mod/.../ciudad/Senales.java` y `red/ExtensionGeyser.java`. Hay que ejecutar los dos primeros, en ese orden, siempre que cambie una calle, una parcela o un lugar |
| Cómo crece un mundo ya creado | `mod/.../ciudad/Obras.java` (orden de la obra), `Ampliacion.java` (terreno, copia y construcciones de jugadores) y `Terreno.java` (cómo se funde la ciudad con el paisaje) |
| Los puestos de la Armería y de la Inmobiliaria | `herramientas/ciudad/puestos.py`; el género de los estantes, `mod/.../ciudad/Estantes.java`. Sus rótulos obligan a repetir `herramientas/generar_bedrock.py` |
| Por dónde pasea cada vecino | `GUIAS`, en `herramientas/ciudad/rutas.py`: marca los puntos y `ciudad.py` busca el camino andable. Las rutas nuevas van al final de la lista, porque `vecinos.json` las nombra por su número |
| Ivy y los vecinos | `mod/.../ciudad/Ivy.java` y `Vecinos.java`. Si cambia el aspecto de Ivy, en este orden: `generar_ivy.py`, `retrato_ivy.py` y `generar_menu_ivy.py` |
| Menú de inicio del juego: botón de entrar, Discord (en el sitio de Realms, que se retira con sus avisos) y frase amarilla (se oculta en ventanas bajas) | `mod/.../cliente/CalvosCraftCliente.java` |
| Pantalla de carga del juego, de día y de noche según el reloj del ordenador | `mod/.../cliente/PantallaCarga.java` y `mod/.../mixin/LoadingOverlayMixin.java`; el dibujo, `herramientas/generar_carga.py`, que con `--launcher .../public/img/apertura` escribe también el del final de la apertura del launcher. La regla de la hora está repetida en el launcher (`src/lib/daytime.ts`): cambia las dos a la vez |
| Lo que recibe el juego de CalvosCraft Launcher | `mod/.../cliente/CalvosCraftCliente.java` lo manda y `mod/.../juego/Acceso.java` lo recibe; lo que descarga sale de `web/crear_descargas.py` y `web/servidor.js` |
| Fondos animados de CalvosCraft Launcher, por capas | `web/portada/crear_launcher.py CARPETA`, con la luz de `web/portada/cine.py` |
| Con quién ha coincidido el jugador a menos de 4 chunks, para «Amigos» de CalvosCraft Launcher | `mod/.../cliente/Recientes.java` lo escribe en `.calvoscraft-launcher/recent-players.json`, solo en su ordenador |
| Chat con Ivy y puente Discord | `mod/.../juego/IvyChat.java` y `mod/.../juego/Discord.java` |
| Modo creativo de las parcelas, baúl morado, baúl personal y conversión de las antiguas | `mod/.../juego/Obra.java`, `BaulMorado.java` (dibujo en `herramientas/generar_baul.py`), `Baul.java` y `Mudanza.java`, con los mixins que impiden que salga lo creado |
| Compraventa de parcelas entre jugadores | `mod/.../juego/Inmobiliaria.java` (reglas y venta), `MenuInmobiliaria.java` (dibujo en `herramientas/generar_menu_inmobiliaria.py`: repetirlo si cambian las parcelas o las calles) y `Vaciado.java` |
| Entrada de las parcelas: arco, placa y clics | `mod/.../juego/Entradas.java`, dibujo en `herramientas/generar_entrada.py` y sitio en `herramientas/ciudad/ciudad.py` |
| Qué comandos ve y puede usar un jugador | `mod/.../juego/Ordenes.java`, con `CommandsMixin` y `ServerGamePacketListenerImplMixin` |
| Parcelas, protección, precios, premios y rachas | `mod/.../juego/Parcelas.java`, `Proteccion.java`, `Comandos.java`, `Economia.java`, `Premios.java` y `Calvomatica.java` |
| Regalo diario, encargo y su recibo | `mod/.../juego/Economia.java`, `Encargos.java`, `MenuIvy.java` y `herramientas/generar_menu_ivy.py` |
| Encargo de la semana | `mod/.../juego/Semana.java`; se ve en `MenuPerfil.java` |
| Globo de carga | `mod/.../juego/Carga.java`; el dibujo, `herramientas/generar_globo_carga.py`; el botín, `loot_table/globo_carga.json`, dentro del paquete de datos `servidor` |
| «Se busca» | `mod/.../juego/SeBusca.java` y `MenuSeBusca.java`; el dibujo, `herramientas/generar_menu_se_busca.py` |
| Misiones: textos, tareas y premios | `mod/src/main/resources/calvoscraft/misiones.json`; las reglas, en `mod/.../juego/Misiones.java`; los sitios que se pueden visitar o mirar, en `mod/.../ciudad/Lugares.java` |
| El menú de una misión, su recibo y la libreta | `herramientas/generar_menu_misiones.py` los dibuja y `mod/.../juego/MenuMisiones.java` les da vida |
| La línea de seguimiento y los primeros pasos | `mod/.../juego/Seguimiento.java` |
| El Rey Creeper: el combate y las oleadas; la figura; cómo se dibuja, en Java y en Bedrock; la fortaleza; la corona | `mod/.../juego/Fortaleza.java`; `ciudad/ReyCreeper.java`; `herramientas/generar_creeper.py`; `herramientas/generar_fortaleza.py`, que se ejecuta con `generar_juegos.py --solo fortaleza`; `juego/Corona.java` y `herramientas/generar_recompensas.py` |
| Los Juegos del Calvo: turnos, entradas y salidas; las reglas de cada juego; puntos, premios y topes; la ventana; los escenarios | `mod/.../juego/Juegos.java`; `Partida.java`, `Dice.java` y `Brocha.java`; `Marcador.java`; `MenuJuegos.java`; `herramientas/generar_juegos.py`, que escribe las estructuras y `juegos.json` |
| «Mi perfil» y «Mi colección» | `MenuPerfil.java` y `MenuColeccion.java` (qué hay y en qué estado está: `Coleccion.java`; el botón de comprar: `Compras.java`); el dibujo, `herramientas/generar_menu_coleccion.py`. La tecla, `cliente/CalvosCraftCliente.java` |
| Usos de las monedas | `MenuMonedas.java` (dibujo: `herramientas/generar_menu_monedas.py`), `Caprichos.java` (entradas y títulos, con sus precios) y `Baul.java`. La estatua: `Monumento.java` (fases y metas), `ciudad/Estatua.java` (lo que se ve), `herramientas/gran_calva.py` (la escultura), `generar_monumento.py` (las fases) y `obras.json` (el sitio y los bloques que ve quien no tiene los gráficos). Para esculpir algo con volumen: `herramientas/escultor.py`. El título sale en el chat con la variable propia de `servidor/config/solstice/config.conf` |
| Lo que dicen Ivy y los vecinos | `vecinos.json` (al hacerles clic y al completar cada capítulo) y `misiones.json` (lo que piden y responden), en `mod/src/main/resources/calvoscraft`. Muy malhablados: Maruja, Anselmo, Iker y Nuria. Pícaros y con tacos: Paco, Toño y Fermín. Pura parece un encanto hasta que suelta uno. Doble sentido casi sin tacos: Remedios y Candela. Finos e irónicos: Ivy, Chema, Lucía, Berto y Gus. Se meten entre ellos, nunca con el jugador ni con colectivos |
| Cómo se ven los gorros de los vecinos en el inventario | `herramientas/colocar_gorros.py` |
| Arreglar a mano las misiones de alguien | `/misiones poner <jugador> <vecino> <capítulos hechos>` (administradores) |
| Viajes, avisos de zona, logros | `mod/.../juego/Viajes.java`, `Zonas.java`, `Logros.java` |
| Menú y guía de administración (`/admin`) y órdenes `/monedas ver, quitar, fijar` y `/parcela admin info, asignar, liberar` | `mod/.../juego/Administracion.java`. Sus botones no usan `RunCommand`: Minecraft pediría confirmación en cada clic por ser órdenes de administrador |
| Rangos de administrador, registro de lo que hace cada uno y cierre por mantenimiento | `mod/.../juego/Administradores.java`. Dos rangos: administrador (nivel 3) y principal (nivel 4), que nombra a los demás. Los de `ADMINS` son principales fijos. Un comando nuevo que cambie permisos o cuentas se añade a `RESERVADOS`; uno que convenga registrar, a `APUNTADOS`. Se guarda en `world/calvoscraft/administracion.json` |
| Permiso de administrador para construir y romper en cualquier lugar (`/construir`) | `mod/.../juego/Construir.java` |
| Lo que nadie debe poder hacer | `mod/.../juego/Proteccion.java` (quién puede tocar o golpear), `Obra.java` (qué es creado y qué viene de fuera) y `mod/.../mixin/` |
| Aviso del modpack | `mod/.../Modpack.java` y `Bienvenida.java`; la versión cambia sola con los mods de cliente |
| Mods de terceros | `mods/`, con `herramientas/resolver_mods.py` (versiones fijas en `mods.lock.json`) |
| Ajustes del servidor, Tablist y AutoHost | `despliegue/server.properties`, `servidor/config/solstice/config.conf` y `servidor/config/polymer/auto-host.json` |
| Lista de jugadores (tecla Tab) | Con el modpack: `cliente/ListaJugadores.java` y `cliente/Pintor.java`, con los datos que manda `juego/Lista.java`; iconos y letras, `herramientas/generar_lista.py`. Sin el modpack y en Bedrock: `tablist` de `servidor/config/solstice/config.conf` |
| Web, guía de juego (`/ayuda`) y sus imágenes | `web/publico/`; de dónde sale cada imagen y cómo se añade un capítulo, en `web/LEEME.md` |

## Cómo probar

- Compilar el mod: `cd mod && ./gradlew build` con Java 25.
- Probar la web: `cd web && npm test`.
- Jugar de verdad de forma automática: `herramientas/pruebas/LEEME.md` (servidor, cliente que obedece órdenes y capturas; probar tanto a `1600×900` como en ventana pequeña `854×480`).
- Imagen completa: `docker compose up -d --build` y esperar a `CalvosCraft listo`.

## Trampas ya conocidas

- Las tumbas dejan una marca vacía que impedía apagar el servidor: lo arregla `TicketStorageMixin`. No lo quites al ordenar.
- EasyAuth descarta sin avisar todo paquete propio que llegue antes de entrar, salvo los de `allowed-custom-packets` (`servidor/config/EasyAuth/extended.conf`). Compara el nombre completo: un prefijo como «voicechat:» no sirve.
- El chat de voz va por su propio puerto (UDP), donde EasyAuth no llega. `juego/Voz.java` no entrega la clave hasta iniciar sesión, y la retira con `/logout`. Sin eso, los que esperan en la azotea se oirían entre sí.
- La obra del mapa no debe leer una zona sin cargar: el servidor entero espera al disco. `Obras.pedir` la pide antes, con sus vecinas, porque el mod Lithium mira las tolvas de al lado al cambiar un bloque del borde.
- Una imagen de interfaz muy ancha desaparece sin avisar: los botones miden 40×20 y se estiran.
- El logo `calvoscraft.logo` está partido en dos glifos (`\uE000\uE003\uE002`). Si se usa solo `\uE000` (como pasaba en el tablist) sale cortado a `CALVOS`.
- `herramientas/ciudad/parcelas.npz` guarda las parcelas tal y como están en producción: no las muevas de sitio.
- El número de una parcela decide de quién es: las nuevas van siempre al final de la lista. Las 77 a 93 son las del barrio norte.
- `world/calvoscraft/relieve.bin` indica que ese mundo creció con el barrio norte: no lo borres, o el paisaje de alrededor saldría cortado.
- `ServerPlayConnectionEvents.DISCONNECT` no va por el hilo del servidor. Para tocar el mundo o el inventario al salir, `ServerPlayerEvents.LEAVE`; si no, se duplican objetos.
- Bedrock necesita 19132 en TCP y en UDP, y la variable `IP_PUBLICA` dentro de Docker.
- `/forceload` de muchos trozos de golpe bloquea el servidor más de un minuto y este se reinicia solo.
- El aviso de «mensajes no verificados» está oculto desde nuestros gráficos; como son obligatorios, no lo ve nadie. No lo quites diciendo al juego que el chat va firmado: dejaría de mostrar los mensajes de quien no tiene cuenta oficial.
- Nada que se ejecute en cada tick puede pedir un trozo sin cargar con `getChunk` o `getBlockState`: detiene a todo el servidor hasta generarlo. `StructureManagerMixin` y `PolymerImplUtilsMixin` evitan los dos casos de otros mods (parones medidos de 5,2 segundos). En código propio, `getChunkNow`.
- `PlayerListMixin` frena los avisos de nombre de Solstice, que crecen con el cuadrado de los jugadores.
- Solstice busca a los jugadores entre las cuentas oficiales de Minecraft, así que no encuentra a casi nadie. `SolsticePerfilMixin` y `SolsticeNombreMixin` usan los nombres de `Parcelas`, `SolsticeIgnorarMixin` lleva `/ignorar` también al chat y `SolsticeGuardarMixin` guarda al apagar el correo, las casas y los ignorados.
- Al actualizar un mod de cliente, compara su `en_us.json` con nuestro `es_es.json`: los textos nuevos saldrían en inglés, o en el español del mod, sin avisar.
- `gui.xaero_disable_enable` contiene dos textos separados por «/». Sin la barra, el juego se cierra al abrir la lista de puntos de referencia.
- Sodium vuelve a activar sus avisos para donar en cada ordenador nuevo, aunque el modpack los traiga desactivados. Por eso se ocultan desde nuestro mod.
- Los mapas de Xaero consultan internet mientras carga el juego y detienen la pantalla hasta recibir respuesta (de 1,3 a 1,6 segundos en las pruebas). `modpack/ajustes/config/xaero/lib/common.cfg` lo desactiva: solo se pierde el aviso de versiones nuevas de esos mods. No llega a quien ya tenga ese archivo, porque Configured Defaults no sustituye nada.
- `textos_es.zip` no gana a un mod que ya trae `es_es.json` o ese mismo dibujo dentro: para esos, `PaqueteRecursos.java`.
- Con Farmer's Delight, Polymer descarga al arrancar el juego de Java (41 MB) en `polymer/cached_client_jars/`, y solo la primera vez.
- Si se quitan Farmer's Delight, Brewery o PolyChess, desaparece del mundo todo lo que los jugadores hayan colocado de ellos.
- El aviso de `polydecorations:canvas_clone` en el registro es inofensivo: la receta para copiar lienzos funciona y solo queda fuera del autocompletado. También lo son los de «Reference map», `simibubi` y MineSkin.
- Todos los reinicios pasan por `Reinicio.java`: avisa, espera a que salgan los jugadores y cierra. `arrancar.sh` lo pide con `reiniciar parada SEGUNDOS`, solo desde la consola. Si el alojamiento corta una parada, el arranque siguiente anota cuánto esperó en `/data/.calvoscraft/margen` y durante una semana acorta el aviso para que dé tiempo a guardar. El reinicio diario es del mod: el de Solstice necesita su módulo `timebar`, que está desactivado, y nunca llegó a funcionar. Para otros mensajes importantes, `Avisos.importante` (chat y campanada).
- Skyway deja 30 segundos para cerrar si no se le indica otra cosa: «Gracia de parada (s)» debe valer 120. Un corte en seco no borra el dueño ni las monedas, pero sí lo construido desde el último guardado. Si ocurre, el siguiente arranque lo avisa en el registro.
- Los datos propios se escriben con `Archivos.escribir`, que nunca deja un archivo a medias.
- `/data` tiene que ser un volumen en Skyway. Si no lo es, sale un AVISO en el registro y se lo dice a los administradores al entrar.
- No borrar nunca del volumen `/data/world`, `/data/EasyAuth`, `/data/mods` ni `/data/config/floodgate`.
- Lo que gira o se mueve sin parar se anima con la posición y la inclinación de la entidad, no con su transformación: esta se queda atrás si el cliente aún no la ha dibujado (así se «rompía» la noria).
- Lo que cambie monedas por objetos tiene que guardar al jugador en el acto (`Mercado.asentar`): las monedas se guardan al momento y el inventario cada varios minutos, y un corte duplicaría cosas.
- Nada de lo que vende la armería lo pueden comprar Candela ni los aldeanos, ni sirve para fabricar algo que compren a mejor precio. Al añadir un artículo, comprobarlo con los `PEDIDOS` de `Mercado.java` y los intercambios de los aldeanos: si no, se ganaría dinero revendiendo.
- Lo que se crea con `Vida.pasajera` se quita cuando la ciudad se queda sin jugadores. Antes quedaba a medias y, al volver del mundo salvaje, algunos vecinos no aparecían.
- Los nombres de los personajes se ven hasta a 16 bloques y las señales de las misiones, hasta a 32 (`Globo`), nunca a través de las paredes. El de Candela está en el frente del mostrador y su señal, encima del rótulo del puesto, porque el toldo los taparía. El nombre normal del juego, que es el que ven quienes no tienen los gráficos, sí atraviesa paredes: solo se enciende con alguien cerca (`Muneco.nombrar`).
- El juego esconde el nombre de quien lleva a alguien montado: sin los gráficos del servidor, las señales de los vecinos los siguen sin ir montadas.
- No pongas una zona de clic (`Interaction`) delante de bloques que también se pulsan: entre 3 y 4,5 bloques el clic no hace nada.

## Memoria y consumo medidos

| Situación | Uso |
|---|---|
| Recién arrancado, con Bedrock | 1,5 a 1,7 GB |
| Dos jugadores en la plaza | 1,9 GB y un 14 % de un núcleo |
| 10 jugadores simulados, separados y andando por terreno nuevo, con Bedrock | 3 a 3,9 GB |
| Un par de minutos después de irse todos | 2,2 GB |
| Peor caso, con Java al máximo, 10 jugadores y Bedrock | 5,1 GB de 6 |
| 30 jugadores simulados de Java (10 en la ciudad y 20 separados, andando por terreno nuevo) | hasta 3,7 GB con 4 GB para Java; 2,3 a 2,6 núcleos de 3 |

Con esos 30 jugadores, en núcleos de 2,1 GHz, cada tick tarda de 38 a 80 ms de media (por encima de 50, el juego va más lento). El límite es la velocidad de un solo núcleo, no la memoria: casi todo se va en criaturas y trozos alrededor de cada grupo separado. Con jugadores conectados, `/tick query` da la cifra real. Lo primero que ayudaría es bajar `simulation-distance` de 6 a 5, pero cambia el juego: pregúntalo antes.
