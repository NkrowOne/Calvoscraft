# Relevo: cómo seguir con CalvosCraft

Para quien continúe el trabajo, persona o IA. Ya está fusionado en `main` y desplegado en producción en **`minecraft.calvos.gg`** (juego + web en Skyway).

## Prompt para copiar y pegar

```text
Continúas el servidor de Minecraft CalvosCraft, de la comunidad Calvos Inc. (calvos.gg / minecraft.calvos.gg).
Repositorio: NkrowOne/Calvoscraft, rama main (crea una rama nueva de trabajo y abre PR hacia main).

Antes de tocar nada lee RELEVO.md, README.md, servidor/BEDROCK.md y web/LEEME.md.
Es Minecraft Java 26.3 con Fabric, Java 25 y nombres de Mojang. No pases a 26.4.1: faltan 9 mods por actualizar.

Cómo quiero que trabajes:
- Háblame en español de España, corto y sin tecnicismos. Lo hecho, hecho y probado.
- Todo lo que ve el jugador va en español, con menús claros y pocos textos, paso a paso: nunca varias ventanas o avisos a la vez.
- Cuida muchísimo la interfaz de usuario (tamaños, centrado, contraste, también en ventana pequeña sin pantalla completa).
- Ciudad moderna y con vegetación, colorida sin pasarse, poco ladrillo. El rótulo «Calvos.gg» no se cambia: amarillo y blanco, borde negro y la Tierra a la izquierda.
- Las parcelas van vacías. Fuera de la ciudad hay PvP y no hay protección.
- Mándame capturas reales del juego de lo que cambies (incluyendo pruebas en ventana pequeña 854×480 y pantalla normal) y propón ideas.
- No borres datos del servidor, no subas secretos y pregúntame antes de tocar los repositorios Skyway o IA-Calva-Ivy.

Empieza por la sección «Prioritario tras la primera prueba real» de RELEVO.md, en ese orden. Prueba cada cambio dentro del juego antes de darlo por bueno y actualiza RELEVO.md al terminar.
```

## Qué está hecho y probado en el juego

- **Entrada y despliegue real**: ya desplegado en Skyway en `minecraft.calvos.gg` (web y juego). Probado con cuenta oficial (`ItsNkrow`): entra directo sin contraseña. Sin cuenta oficial, ventana en español en sala de espera propia. Bienvenida de una sola ventana y crédito «Alojado por Nubimio.com» en inicio, `/ayuda`, lista de jugadores, MOTD y web.
- **Ciudad** moderna generada por código, con noria, avioneta, vecinos, Ivy, alumbrado nocturno y rótulo Calvos.gg. Se crea sola en un mundo nuevo.
- **Noria**: se puede subir haciendo clic derecho en el andén o con `/noria`, dar la vuelta viendo la ciudad desde arriba y bajar al andén con Shift sin caerse *(requiere arreglo visual y de giro, ver abajo)*.
- **76 parcelas** vacías con sótano, de tres tamaños (pequeña gratis, mediana 1500 y grande 6000 monedas). Hasta 3 por jugador, con amigos y protección *(requiere ajustes de avisos, teletransporte y progresión, ver abajo)*.
- **Economía**: regalo diario de Ivy, rachas, `/monedas`, envíos entre jugadores.
- **La Calvomática**: tiradas con premios, gorros, auras y premio gordo asegurado a las 40.
- **Fuera**: `/salvaje`, PvP, tumbas, bloqueo de comandos en combate, marcador de calvas.
- **Chat con Ivy y puente con Discord**: Ivy responde en español si la mencionan en el chat o con `/ivy` (con opción de conectarla a una IA externa con `IVY_API_URL`); el puente envía entradas, chat, respuestas de Ivy, muertes en español, parcelas y premios gordos a Discord, y trae al chat del juego lo escrito en Discord (`DISCORD_BOT_TOKEN` + `DISCORD_CHANNEL_ID`, sin bucles).
- **Docker**: imagen única. Guarda al parar, se reinicia a diario y, si se cuelga, se levanta sola.
- **Web**: 6 pruebas automáticas, vista en ordenador y móvil, instalador y modpack, publicada en `https://minecraft.calvos.gg`.
- **Bedrock** con Geyser y Floodgate, probado con un cliente automático.

## Prioritario tras la primera prueba real (empezar por aquí)

Fallos y mejoras detectados al entrar por primera vez en `minecraft.calvos.gg` con cliente real:

1. **Primer mensaje del paquete de recursos (`servidor/config/polymer/auto-host.json`)**:
   - Ahora pone un texto largo en dos líneas. Acortarlo para que **quepa en una sola línea**, con **tono profesional y escueto** (ej.: `"Paquete gráfico oficial de CalvosCraft (ligero y recomendado)."`).
2. **Logo de CalvosCraft desbordado al entrar en ventana pequeña (sin pantalla completa)**:
   - En `Bienvenida.recibir()` se envía `Texto.logo()` (`height: 48`, 500 px) dentro de `ClientboundSetTitleTextPacket`, que Minecraft escala **4×** en pantalla. En ventana normal/pequeña (854×480) sale gigantesco y se sale por ambos lados, solapándose con `Bienvenido, <nick>`.
   - Afinar los glifos en `herramientas/generar_recursos.py`: crear un glifo proporcionado para el título de entrada (p. ej. `height: 16–20` bien centrado) o dejar el logo grande solo en ventanas/diálogos (`scale 1×`) y comprobarlo **en ventana pequeña sin pantalla completa** (854×480, `guiScale: 2` y `3`).
3. **Logo cortado en la lista de jugadores / Tablist (`servidor/config/solstice/config.conf`)**:
   - Ahora solo se ve `CALVOS` (falta `CRAFT`) y el texto `1/10 calvos conectados` se solapa por debajo con el logo.
   - **Causa exacta**: `tablist.header` tiene `"<white>\uE000</white>"` en lugar de las dos mitades juntas (`\uE000\uE003\uE002`, ya que `generar_recursos.py` divide el logo en `\uE000` + `\uE003` + `\uE002`). Corregirlo, ajustar la altura/espaciado vertical (líneas vacías arriba/abajo) y verificar en captura real que `CALVOSCRAFT` entero queda centrado y no pisa ningún texto.
4. **Carteles de las parcelas casi ilegibles (`mod/.../juego/Carteles.java` y `herramientas/ciudad/`)**:
   - Los carteles actuales usan madera casi blanca (`pale_oak_sign`) con texto blanco/amarillo/verde brillante y brillo (`glowing`), de modo que apenas se lee `pequeña 14x14` ni `Gratis`.
   - Mejorar el contraste radicalmente: cambiar a madera oscura (`dark_oak_sign` o `spruce_sign` en el bloque al escribir/actualizar carteles, funcionando también en mundos ya creados sin regenerar `ciudad.bin`) o usar tinta oscura de alto contraste sin brillo blanco sobre fondo claro. Comprobar en captura real a distancia normal.
5. **Avisos de parcelas inteligentes y coherentes (`Proteccion.java`, `Comandos.java`, `Ventanas.java`, `Carteles.java`)**:
   - **No mostrar** el aviso de elegir una parcela pequeña libre (ni el error `Ahora te toca una mediana, y esta es pequeña.`) si el jugador **ya tiene** parcela pequeña.
   - Mostrar el aviso para reclamar parcela **mediana o grande** **solo si el jugador ya tiene las monedas necesarias** (y cuando no las tenga, recordar de forma breve y clara que Ivy da regalos cada día en `/menu`).
   - Revisar también la insignia del logo de CalvosCraft en el chat (`calvoscraft.insignia` / `\uE001`): ajustar su tamaño y centrado para que acompañe al texto sin desproporcionarse.
6. **Noria: arreglo del «desintegrado» al girar y mejora visual (`Vida.java` y `Noria.java`)**:
   - **Bug real observado**: al empezar a girar o al cruzar el cambio de ángulo, la noria «se desintegra» una vez (las piezas saltan/giran al revés) y luego ya gira normal.
   - **Causa probable en `Vida.java`**: la primera interpolación tras aparecer las entidades `BlockDisplay` (al no llevar `setTransformationInterpolationDuration` en el spawn o al cruzar de `+π` a `-π` el cuaternión `rotateZ` cambia de signo y el cliente interpola 350° por el camino largo en vez de 10°). Solucionarlo normalizando la continuidad de cuaterniones / ángulos (mantener producto escalar positivo entre el cuaternión anterior y el nuevo o usar ángulos continuos sin salto) y fijando bien el estado inicial antes de la primera interpolación.
   - **Mejora visual**: hacer la noria más vistosa y cuidada (mejor combinación de colores, iluminación nocturna en el aro y cabinas, radios/cabinas más estilizados y andén más pulido) sin romper `ciudad.bin` en mundos ya creados.
7. **Reglas de teletransporte y progresión real de Parcelas 1, 2 y 3**:
   - **Teletransporte a la parcela (`/parcela`, `/p`, `/parcela ir`, `/parcela visitar`, botón en ventanas)**: permitirlo **únicamente cuando el jugador esté dentro de la ciudad** (nunca desde el mundo salvaje, Nether ni End, para que no sea un atajo gratuito para escapar con loot).
   - **Sistema real de Parcelas 1, 2 y 3 y ampliación/mejora**: diseñar y documentar un sistema sólido con todas sus reglas y excepciones:
     - Cómo se desbloquea o amplía de Parcela 1 → 2 → 3 (monedas de Ivy + metas de juego o subida de nivel/tamaño real sin perder construcciones si es mejora, o progresión clara 1 pequeña → 2 mediana → 3 grande con incentivos reales).
     - **Excepciones y casos límite**: qué ocurre si un jugador abandona la parcela 1 teniendo ya la 2; si un amigo puede visitar o construir mientras el dueño está desconectado; qué pasa si alguien se desconecta en parcela ajena; qué ocurre si un jugador intenta usar `/sethome` dentro de una parcela ajena o zona pública de la ciudad.
8. **Revisión integral de lógicas, diversión y prevención de exploits ("qué NO debe poder pasar")**:
   - **Escapes y atajos desde el mundo salvaje**: revisar `/ciudad`, `/parcela`, `/noria`, `/menu` (cura), `/calvomatica`, `/home`, `/sethome`, `/tpa`, `/back` y `/spawn` de Solstice. Decidir qué teletransportes requieren estar en la ciudad o tienen espera sin moverse (ej. 5 s quieto) para que el mundo salvaje y el PvP tengan riesgo real.
   - **Abuso de cuentas secundarias (alts) sin comprar**: `EasyAuth` limita por IP, pero revisar si alguien puede crear cuentas nuevas para cobrar el regalo del día 1 de Ivy y pasarse monedas con `/monedas enviar` (p. ej. exigir mínimo de tiempo jugado o racha antes de poder enviar monedas, o limitar envíos en cuentas recién creadas).
   - **Griefing indirecto en ciudad y parcelas**: comprobar Wither, TNT/vagonetas con TNT, camas/anclas en Nether/End, bolas de fuego, rayos/tridentes, barcos/vagonetas empujando a Ivy o vecinos, pistones en el borde de parcelas, líquidos/arena/grava cayendo desde fuera al borde, corus/ender pearls hacia zonas cerradas, y **portales del Nether** que puedan generarse dentro de la ciudad o en una parcela ajena.
   - **Compatibilidad con el mundo ya desplegado en producción**: el servidor de `minecraft.calvos.gg` ya tiene `/data/world` creado. Todo cambio debe funcionar **sin borrar el mundo** (recuerda que `ciudad.bin` solo se aplica en mundos nuevos, así que mejoras de carteles, noria, menús y lógica deben aplicarse en runtime desde el mod).
   - **Experiencia del primer minuto**: revisar el ritmo de avisos al entrar (en producción salió el aviso de tutorial vanilla `Destruye el árbol` + `Mensajes no verificados` + `Interacciones sociales` + título + bienvenida). Mantener la bienvenida limpia y sin solapamientos.

## Qué falta (despliegue y pruebas en el mundo real)

1. **Probar lo que falta en producción**: un móvil real con Bedrock, la voz entre dos personas, el instalador en un Windows real, el modpack en Modrinth o Prism, el webhook y puente de mensajes en el canal específico de Discord, y 10 jugadores a la vez.
2. **Pendiente de permiso del dueño**: enlace a `minecraft.calvos.gg` desde `calvos.gg`, que está en el repositorio `IA-Calva-Ivy`.
3. **Ideas sin empezar**: jefe semanal «Creeper calvo», recompensas por cabeza en PvP, concurso de construcción y circuito de parkour.

## Dónde se toca cada cosa

| Quiero cambiar | Está en |
|---|---|
| La ciudad | `herramientas/ciudad/`; `python3 ciudad.py` escribe `mod/src/main/resources/calvoscraft/ciudad.bin` y `python3 comprobar.py` la recorre como un jugador: no subas nada si falla |
| Los muebles de cada local | `herramientas/ciudad/interiores.py` (mods PolyDecorations y Toms Server Additions, que deben estar en el servidor) |
| La noria interactiva y sus visuales | `mod/.../ciudad/Noria.java` y `mod/.../ciudad/Vida.java` |
| Menús, textos, logos y dibujos de botones | `mod/.../juego/Ventanas.java`, `MenuIvy.java`, `Bienvenida.java`, `Carteles.java` y `herramientas/generar_recursos.py` |
| Chat con Ivy y puente Discord | `mod/.../juego/IvyChat.java` y `mod/.../juego/Discord.java` |
| Parcelas, protección, precios, premios y rachas | `mod/.../juego/Parcelas.java`, `Proteccion.java`, `Comandos.java`, `Economia.java`, `Premios.java` y `Calvomatica.java` |
| Mods de terceros | `mods/`, con `herramientas/resolver_mods.py` (versiones fijas en `mods.lock.json`) |
| Ajustes del servidor, Tablist y AutoHost | `despliegue/server.properties`, `servidor/config/solstice/config.conf` y `servidor/config/polymer/auto-host.json` |
| Fotos y portada de la web | `web/publico/fotos/` y `web/portada/crear_portada.py` |

## Cómo probar

- Compilar el mod: `cd mod && ./gradlew build` con Java 25.
- Probar la web: `cd web && npm test`.
- Jugar de verdad de forma automática: `herramientas/pruebas/LEEME.md` (servidor, cliente que obedece órdenes y capturas; probar tanto a `1600×900` como en ventana pequeña `854×480`).
- Imagen completa: `docker compose up -d --build` y esperar a `CalvosCraft listo`.

## Trampas ya conocidas

- Las tumbas dejan una marca vacía que impedía apagar el servidor: lo arregla `TicketStorageMixin`. No lo quites al ordenar.
- Una imagen de interfaz muy ancha desaparece sin avisar: los botones miden 40×20 y se estiran.
- El logo `calvoscraft.logo` está partido en dos glifos (`\uE000\uE003\uE002`). Si se usa solo `\uE000` (como pasaba en el tablist) sale cortado a `CALVOS`.
- La ciudad solo se construye en un mundo nuevo. Cambiar `ciudad.bin` no modifica un mundo ya creado.
- Bedrock necesita 19132 en TCP y en UDP, y la variable `IP_PUBLICA` dentro de Docker.
- `/forceload` de muchos trozos de golpe bloquea el servidor más de un minuto y este se reinicia solo.
- El aviso de «mensajes no verificados» lo pone el propio Minecraft por admitir cuentas sin comprar. No se puede quitar sin engañar al jugador.
- No borrar nunca del volumen `/data/world`, `/data/EasyAuth`, `/data/mods` ni `/data/config/floodgate`.

## Memoria y consumo medidos

| Situación | Uso |
|---|---|
| Recién arrancado, con Bedrock | 1,5 a 1,7 GB |
| Dos jugadores en la plaza | 1,9 GB y un 14 % de un núcleo |
| Mundo cargado como con 10 jugadores separados (simulado, sin Bedrock) | 2,9 GB |
| Peor caso, con Java al máximo (sin Bedrock) | 4,9 GB de 6 |
