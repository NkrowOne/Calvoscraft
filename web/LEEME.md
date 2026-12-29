# Web de CalvosCraft

Portada y guía de juego (`/ayuda`), con servidor Node propio y sin dependencias. Va como servicio aparte del servidor de Minecraft.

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
| `DISCORD_URL` | `https://discord.gg/Calvos` | Enlace a Discord |
| `BEDROCK_DIRECCION` | vacía | Si se pone, aparece el bloque de móvil y consola |
| `BEDROCK_PUERTO` | `19132` | Puerto de Bedrock |

## Descargas desde GitHub

Los archivos se descargan de las versiones de `NkrowOne/CalvosCraft-Launcher`, con enlace directo.

- **Launcher:** los botones llevan a los archivos de su última versión. La web la consulta cada cinco minutos.
- **Modpack, programa de Windows y ZIP:** la web anuncia sus archivos y sus huellas en `/api/descargas.json`. La acción `modpack.yml` de aquel repositorio los copia en una versión preliminar llamada `modpack-VERSIÓN-HUELLA`. Cuando está completa, la web cambia sus enlaces y `/descargas/ARCHIVO` redirige a GitHub, así que los programas ya instalados siguen funcionando.

Hasta que la versión está publicada, o si se borra, los archivos los sirve la propia web. No hay que hacer nada al cambiar el modpack: basta con desplegar la web. Para probar sin GitHub están `GITHUB_VERSIONES`, `GITHUB_API` y `GITHUB_CADA` (milisegundos).

## Estado del servidor

La web pregunta cuánta gente hay sin que haya que configurar nada. Desde dentro de un contenedor a veces no se llega a la dirección pública de la propia máquina, así que prueba por orden `MC_DIRECCION`, `DIRECCION`, la propia máquina en el 25565 y los nombres internos habituales (`calvoscraft`, `minecraft`, `juego` y `servidor`, también con `.railway.internal`). Se queda con la que contesta y la escribe en el registro.

Si no contesta ninguna no enseña nada. Solo dice que está apagado cuando antes contestaba y ha fallado dos veces seguidas.

## Guía de juego

Está en `publico/ayuda.html`. Cada capítulo es un `<article class="capitulo">`; el índice, el orden y los botones «Anterior» y «Siguiente» se crean a partir de ellos.

Para añadir un capítulo, copia un artículo, cambia su `id` y colócalo junto a los de su `data-grupo`. Lo que solo valga para una edición lleva la clase `solo-java` o `solo-bedrock`. Las fotos van en `publico/img/`, con el prefijo `ayuda-`, en formato webp de 1120 × 630.

Explica solo lo que ya está en el juego. Si cambian los precios, los comandos o las teclas, actualízala.

## Imágenes

Las capturas del juego van en `publico/fotos/` y el nombre es el pie: `01-plaza-de-noche.png` se lee «Plaza de noche». Las que no usa `index.html` salen solas en «Más fotos». Al construir la imagen se aligeran. Si cambias el nombre de una que ya usa la página, cámbialo también allí.

Lo demás sale de la ciudad real, sin abrir Minecraft:

- `portada/crear_portada.py`: la portada, el cielo, el globo, la isla, la Calvomática y las parcelas. La luz, la niebla, los haces y las nubes se ajustan en `LUCES`, en `portada/cine.py`. Todas tardan unos 10 minutos; con `--prueba` salen pequeñas en uno.
- `portada/crear_launcher.py`: los fondos del launcher, por capas, de día y de noche con la misma cámara. En «parcelas» añade las casas de ejemplo de `portada/casas_de_muestra.py`, que no existen en el juego, y en «noria», la rueda, con `portada/noria.py`.
- `portada/dibujar_gorros.py`: los gorros, a partir de sus modelos. Sus nombres y frases están en `publico/web.js`.
- `portada/dibujar_personajes.py`: Ivy, Nube y los vecinos, a partir de sus modelos y su ropa.

Si la ciudad, los gorros o los personajes cambian, vuelve a lanzarlos.

`nubimio.svg` y `calvos.webp` son los logos oficiales de Nubimio y de Calvos Inc.

## Probar

    npm test                                  # dentro de web/
    node pruebas/servidor_falso.js 25599 3 10 # servidor de mentira con 3 de 10
    MC_DIRECCION=127.0.0.1:25599 npm start
