# Web de CalvosCraft

Portada, guía de juego (`/ayuda`) y autores de los mods (`/creditos`, con los datos de `creditos.js`), con servidor Node propio y sin dependencias. Va como servicio aparte del servidor de Minecraft.

## Ponerla en marcha

Desde la raíz del repositorio (la imagen necesita también `mod/`, `mods/`, `modpack/` e `instalador/`):

    docker build -f web/Dockerfile -t calvoscraft-web .
    docker run -p 8080:8080 calvoscraft-web

En Railway: servicio nuevo con este repositorio, carpeta raíz `/` y la variable `RAILWAY_DOCKERFILE_PATH=web/Dockerfile`. Comprobación de salud: `/salud`.

La imagen compila el mod, crea el modpack y construye el [instalador de Windows](../instalador/LEEME.md). No se guarda ningún mod de terceros.

La descarga en ZIP lleva el programa, el paquete y `leeme.txt` con los datos de cada versión.

## Variables (todas opcionales)

| Variable | De serie | Para qué |
|---|---|---|
| `PORT` | `8080` | Puerto de la web |
| `DIRECCION` | `minecraft.calvos.gg` | Dirección que se enseña y se copia |
| `MC_DIRECCION` | se busca sola | Solo si la web no encuentra el servidor: dónde preguntar (`host` o `host:puerto`). En Skyway, `${{nombre-del-servicio.INTERNAL_HOST}}` |
| `WEB_URL` | `https://` y `DIRECCION` | Dirección pública de la web, si no es la misma que la del juego |
| `DISCORD_URL` | `https://calvos.gg/invite/p2eg-x` | Enlace a Discord |
| `BEDROCK_DIRECCION` | vacía | Si se pone, aparece el bloque de móvil y tablet |
| `BEDROCK_PUERTO` | `19132` | Puerto de Bedrock |

## Descargas desde GitHub

Los archivos se descargan de las versiones de `NkrowOne/CalvosCraft-Launcher`, con enlace directo.

- **Launcher:** los botones llevan a los archivos de su última versión. La web la consulta cada cinco minutos. El de Mac se ofrece a partir de la versión que indica `MAC_DESDE`, en `servidor.js`.
- **Modpack, programa de Windows y ZIP:** la web anuncia sus archivos y sus huellas en `/api/descargas.json`. La acción `modpack.yml` de aquel repositorio los copia en una versión preliminar llamada `modpack-VERSIÓN-HUELLA`. Cuando está completa, la web cambia sus enlaces y `/descargas/ARCHIVO` redirige a GitHub, así que los programas ya instalados siguen funcionando.

Hasta que la versión está publicada, o si se borra, los archivos los sirve la propia web. No hay que hacer nada al cambiar el modpack: basta con desplegar la web. Para probar sin GitHub están `GITHUB_VERSIONES`, `GITHUB_API` y `GITHUB_CADA` (milisegundos).

## Estado del servidor

La web pregunta cuánta gente hay sin que haya que configurar nada. Desde dentro de un contenedor a veces no se llega a la dirección pública de la propia máquina, así que prueba por orden `MC_DIRECCION`, `DIRECCION`, la propia máquina en el 25565 y los nombres internos habituales (`calvoscraft`, `minecraft`, `juego` y `servidor`, también con `.railway.internal`). Se queda con la que contesta y la escribe en el registro.

Si no contesta ninguna no enseña nada. Solo dice que está apagado cuando antes contestaba y ha fallado dos veces seguidas.

## Guía de juego

Está en `publico/ayuda.html`, con `ayuda.css` y `ayuda.js`. Cada capítulo es un `<article class="capitulo">`; el índice, el orden, el buscador y los botones «Anterior» y «Siguiente» se crean a partir de ellos.

- **Capítulo nuevo:** copia un artículo, cambia su `id` y colócalo junto a los de su `data-grupo`. En `data-busca` van las palabras con las que alguien lo buscaría y que no están en el texto.
- **Apartado desplegable:** es un `<details class="mas">`. Con un `id` se puede enlazar, por ejemplo `/ayuda#voz`.
- **Ediciones:** lo que solo vale para una lleva la clase `solo-java` o `solo-bedrock`, también dentro de una frase: «Haz clic en ella» y «Tócala».
- **Fotos:** van en `publico/img/`, con el prefijo `ayuda-` y en formato webp. Las de los apartados miden 1120 × 630. La que abre el capítulo es de 16:9; en el ordenador se ve su franja central y el título ocupa la parte baja. Si lo importante está arriba, añade la clase `arriba`.

Explica solo lo que ya está en el juego. Si cambian los precios, los comandos o las teclas, actualízala.

## Imágenes

Las capturas del juego van en `publico/fotos/` y el nombre es el pie: `01-plaza-de-noche.png` se lee «Plaza de noche». Las que no usa `index.html` salen solas en «Fotos del servidor», por orden de nombre; la cuadrícula queda completa con seis. Al construir la imagen se aligeran. Si cambias el nombre de una que ya usa la página, cámbialo también allí.

En `publico/img/`, el principio del nombre dice qué es cada una:

| Nombre | Qué es |
|---|---|
| `cine-` | La plaza con la pantalla gigante, al atardecer, de noche y por la mañana: 2400 × 1500, y 1440 × 900 las que acaban en `-media`. La del móvil es `cine-movil` |
| `pantalla-` | Lo que se ve en esa pantalla: el launcher y la guía, a 1512 × 945 |
| `paso-` | El launcher en los pasos de la instalación |
| `carga` | El fondo de «Instalación automática, actualizaciones automáticas», con forma de pantalla de carga: 1920 × 1200, y 1200 × 750 la que acaba en `-media` |
| `v-` | Los vecinos, de cuerpo entero |
| `cara-`, `ivy`, `ivy-busto` y `modpack` | Tiras de cuadros iguales, uno al lado de otro: las cabezas del reparto (4), Ivy (8) y el cubo del modpack (24) |
| `plaza-` | Tiras de 6 cuadros con los vecinos de la plaza, por hora y por grupo. Van encima de `cine-`, en el mismo sitio exacto: si se repite `cine-`, hay que repetirlas |
| `ayuda-` | Las fotos de la guía |
| `titulo-` | Los títulos del chat, dibujados con `etiqueta()` de `herramientas/generar_chat.py` al doble de tamaño (`P = 64`) |

Las tiras llevan la clase `tira` y se mueven en `estilo.css` con `object-position`. Quien pide menos movimiento ve solo el primer cuadro, y las de `plaza-` ni se descargan.

Son montajes con la ciudad, los vecinos y el launcher reales. Si cambia el aspecto del launcher, hay que repetir `pantalla-`, `paso-`, `compartir` y las de la guía en las que aparece: `ayuda-launcher`, `ayuda-launcher-dentro`, `ayuda-skins`, `ayuda-extras`, `ayuda-paisajes` y `ayuda-ajustes`.

`launcher.mp4` y `launcher-movil.mp4` son la demostración del launcher de la portada: un solo vídeo que recorre las funciones de la lista. En `index.html`, `data-desde` dice en qué segundo empieza cada una. Quien reduce el movimiento o ahorra datos ve las fotos de `data-foto`.

Estas otras se dibujan sin abrir Minecraft. Si cambian la ciudad o los gorros, vuelve a lanzar su programa:

- `portada/crear_portada.py`: el mapa de la ciudad (`plano`), la Calvomática, las parcelas, la puerta y el globo. La luz y la niebla se ajustan en `LUCES`, en `portada/cine.py`. Con `--prueba` salen pequeñas y en menos de un minuto.
- `portada/dibujar_gorros.py`: los gorros, a partir de sus modelos. Sus nombres y frases están en `publico/web.js`.
- `portada/dibujar_maniqui.py`: el maniquí que se los prueba.

`nubimio.svg` y `calvos.webp` son los logos oficiales de Nubimio y de Calvos Inc.

## Probar

    npm test                                  # dentro de web/
    node pruebas/servidor_falso.js 25599 3 10 # servidor de mentira con 3 de 10
    MC_DIRECCION=127.0.0.1:25599 npm start
