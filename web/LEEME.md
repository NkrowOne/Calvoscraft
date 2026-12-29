# Web de CalvosCraft

Página única con servidor Node propio, sin dependencias. Va como servicio aparte del servidor de Minecraft.

## Ponerla en marcha

Desde la raíz del repositorio (la imagen necesita también `mod/`, `mods/` y `modpack/`):

    docker build -f web/Dockerfile -t calvoscraft-web .
    docker run -p 8080:8080 calvoscraft-web

En Railway: servicio nuevo con este repositorio, carpeta raíz `/` y la variable `RAILWAY_DOCKERFILE_PATH=web/Dockerfile`. Comprobación de salud: `/salud`.

La imagen compila el mod, crea el modpack y prepara el instalador de Windows. No se guarda ningún mod de terceros.

## Variables (todas opcionales)

| Variable | De serie | Para qué |
|---|---|---|
| `PORT` | `8080` | Puerto de la web |
| `DIRECCION` | `minecraft.calvos.gg` | Dirección que se enseña y se copia |
| `MC_DIRECCION` | se busca sola | Solo si la web no encuentra el servidor: dónde preguntar si está en línea (`host` o `host:puerto`) |
| `WEB_URL` | la de cada visita | Dirección pública fija de la web, p. ej. `https://craft.calvos.gg` |
| `DISCORD_URL` | `https://discord.gg/Calvos` | Enlace a Discord |
| `BEDROCK_DIRECCION` | vacía | Si se pone, aparece el bloque de móvil y consola |
| `BEDROCK_PUERTO` | `19132` | Puerto de Bedrock |

## Fotos

Deja capturas en `publico/fotos/` y la galería aparece sola; sin fotos, no sale. Van por orden alfabético y el nombre es el pie: `01-plaza-de-noche.png` se lee «Plaza de noche». Al construir la imagen se aligeran.

Las imágenes de la ciudad salen de la ciudad real con `portada/crear_portada.py`. Si la ciudad cambia, vuelve a lanzarlo.

## Instalador de Windows

`instalador/cabecera.bat` + `instalador/instalar.ps1` se juntan en un solo `.bat` que se puede leer.

- Los mods van a `%APPDATA%\.calvoscraft`; en `.minecraft` solo añade la versión de Fabric y el perfil, y guarda copia de los perfiles (`.antes-de-calvoscraft`).
- Comprueba el sha512 de todo. Abrirlo otra vez actualiza o repara, y respeta los mods que haya añadido el jugador.
- Para quitarlo: borrar esa carpeta y el perfil CalvosCraft del lanzador.

## Probar

    npm test                                  # dentro de web/
    node pruebas/servidor_falso.js 25599 3 10 # servidor de mentira con 3 de 10
    MC_DIRECCION=127.0.0.1:25599 npm start
