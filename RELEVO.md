# Relevo: cómo seguir con CalvosCraft

Para quien continúe el trabajo, persona o IA. Todo está en la rama `claude/magical-planck-qwbvfn`, con su pull request hacia `main`.

## Prompt para copiar y pegar

```text
Continúas el servidor de Minecraft CalvosCraft, de la comunidad Calvos Inc. (calvos.gg).
Repositorio: NkrowOne/Calvoscraft, rama claude/magical-planck-qwbvfn.

Antes de tocar nada lee RELEVO.md, README.md, servidor/BEDROCK.md y web/LEEME.md.
Es Minecraft Java 26.3 con Fabric, Java 25 y nombres de Mojang. No pases a 26.4.1: faltan 9 mods por actualizar.

Cómo quiero que trabajes:
- Háblame en español de España, corto y sin tecnicismos. Lo hecho, hecho y probado.
- Todo lo que ve el jugador va en español, con menús claros y pocos textos, paso a paso: nunca varias ventanas o avisos a la vez.
- Ciudad moderna y con vegetación, colorida sin pasarse, poco ladrillo. El rótulo «Calvos.gg» no se cambia: amarillo y blanco, borde negro y la Tierra a la izquierda.
- Las parcelas van vacías. Fuera de la ciudad hay PvP y no hay protección.
- Mándame capturas reales del juego de lo que cambies y propón ideas.
- No borres datos del servidor, no subas secretos y pregúntame antes de tocar los repositorios Skyway o IA-Calva-Ivy.

Empieza por la sección «Qué falta» de RELEVO.md, en ese orden. Prueba cada cambio dentro del juego antes de darlo por bueno y actualiza RELEVO.md al terminar.
```

## Qué está hecho y probado en el juego

- **Entrada**: sin cuenta oficial, ventana en español para crear contraseña o entrar; sala de espera propia. Bienvenida de una sola ventana y crédito «Alojado por Nubimio.com» en el inicio, `/ayuda`, lista de jugadores, MOTD y web.
- **Ciudad** moderna generada por código, con noria, avioneta, vecinos, Ivy, alumbrado nocturno y rótulo Calvos.gg. Se crea sola en un mundo nuevo.
- **Noria**: se puede subir haciendo clic derecho en el andén o con `/noria`, dar la vuelta viendo la ciudad desde arriba en cabinas panorámicas y bajar al andén con Shift sin caerse.
- **76 parcelas** vacías con sótano, de tres tamaños (pequeña gratis, mediana 1500 y grande 6000 monedas). Hasta 3 por jugador, con amigos y protección.
- **Economía**: regalo diario de Ivy, rachas, `/monedas`, envíos entre jugadores.
- **La Calvomática**: tiradas con premios, gorros, auras y premio gordo asegurado a las 40.
- **Fuera**: `/salvaje`, PvP, tumbas, bloqueo de comandos en combate, marcador de calvas.
- **Chat con Ivy y puente con Discord**: Ivy responde en español si la mencionan en el chat o con `/ivy` (con opción de conectarla a una IA externa con `IVY_API_URL`); el puente envía entradas, chat, respuestas de Ivy, muertes en español, parcelas y premios gordos a Discord, y trae al chat del juego lo escrito en Discord (con `DISCORD_BOT_TOKEN` y `DISCORD_CHANNEL_ID`, filtrando bots y webhooks para evitar bucles). Probado en ambos sentidos contra un receptor falso.
- **Docker**: imagen única. Guarda al parar, se reinicia a diario y, si se cuelga, se levanta sola.
- **Web**: 6 pruebas automáticas, vista en ordenador y móvil, instalador y modpack.
- **Bedrock** con Geyser y Floodgate, probado con un cliente automático.
- **Skyway** ya admite puertos adicionales TCP y UDP (en su `main`).

## Qué falta

1. **Desplegar en Skyway** siguiendo `README.md`: un servicio para el juego y otro para la web. Actualizar antes Skyway, que trae los puertos nuevos.
2. **Abrir en el proveedor** 25565 TCP, 19132 TCP y UDP, y 24454 UDP.
3. **Probar lo que aquí no se puede**: entrar con una cuenta comprada (debe pasar sin contraseña), un móvil real con Bedrock, la voz entre dos personas, el instalador en un Windows real, el modpack en Modrinth o Prism, el webhook y el puente de mensajes en el Discord real, y 10 jugadores a la vez.
4. **Pendiente de permiso del dueño**: enlace a la web desde calvos.gg, que está en el repositorio del bot de Ivy.
5. **Ideas sin empezar**: jefe semanal «Creeper calvo», recompensas por cabeza, concurso de construcción y parkour.

## Dónde se toca cada cosa

| Quiero cambiar | Está en |
|---|---|
| La ciudad | `herramientas/ciudad/`; `python3 ciudad.py` escribe `mod/src/main/resources/calvoscraft/ciudad.bin` |
| La noria interactiva | `mod/.../ciudad/Noria.java` y `mod/.../ciudad/Vida.java` |
| Menús, textos y dibujos de botones | `mod/.../juego/Ventanas.java`, `MenuIvy.java`, `Bienvenida.java` y `herramientas/generar_recursos.py` |
| Chat con Ivy y puente Discord | `mod/.../juego/IvyChat.java` y `mod/.../juego/Discord.java` |
| Precios, premios y rachas | `mod/.../juego/Economia.java`, `Premios.java`, `Calvomatica.java` y `Parcelas.java` |
| Mods de terceros | `mods/`, con `herramientas/resolver_mods.py` (versiones fijas en `mods.lock.json`) |
| Ajustes del servidor | `despliegue/server.properties` y `servidor/config/` |
| Fotos y portada de la web | `web/publico/fotos/` y `web/portada/crear_portada.py` |

## Cómo probar

- Compilar el mod: `cd mod && ./gradlew build` con Java 25.
- Probar la web: `cd web && npm test`.
- Jugar de verdad de forma automática: `herramientas/pruebas/LEEME.md` (servidor, cliente que obedece órdenes y capturas).
- Imagen completa: `docker compose up -d --build` y esperar a `CalvosCraft listo`.

## Trampas ya conocidas

- Las tumbas dejan una marca vacía que impedía apagar el servidor: lo arregla `TicketStorageMixin`. No lo quites al ordenar.
- Una imagen de interfaz muy ancha desaparece sin avisar: los botones miden 40×20 y se estiran.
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
