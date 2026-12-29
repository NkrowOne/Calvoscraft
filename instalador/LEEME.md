# Instalador para Windows

Un solo `.exe` con ventana que pone el modpack en el lanzador oficial. Es opcional: para jugar basta Minecraft normal.

## Qué hace

1. Pregunta a `https://minecraft.calvos.gg/descargas/instalador.json` qué hay que instalar.
2. Baja los mods de Modrinth a `%APPDATA%\.calvoscraft` y comprueba el sha512 de cada uno.
3. Añade a `.minecraft` la versión de Fabric y el perfil CalvosCraft. Guarda una copia de los perfiles (`.antes-de-calvoscraft`).

No toca mundos, mods ni perfiles del jugador, no pide permisos de administrador y no envía datos. Abrirlo otra vez actualiza o repara. Para quitarlo: borrar esa carpeta y el perfil.

## Construirlo

    sh instalador/construir.sh salida.exe

Hace falta Go 1.27.5. La imagen de la web lo construye sola. Con la misma versión de Go sale el mismo archivo, byte a byte, así que cualquiera puede comprobar que el de la web es este código.

**No lo cambies sin motivo.** Windows avisa ante programas que no conoce, y los reconoce por su huella. Por eso los mods no van dentro: el modpack puede cambiar y el programa sigue siendo el mismo.

La cabecera y el pie de la ventana salen de las imágenes de la web con `node instalador/recursos/dibujar.js`.

## Probarlo

    cd instalador && go test ./...
    go run . -carpeta /tmp/casa        # en Linux o Mac, sin ventana
    Instalar-CalvosCraft.exe -callado  # en Windows, sin ventana

Con `-web http://127.0.0.1:8080` usa una web local. En Wine funciona la ventana completa.

## El aviso de Windows

Sin firma, al abrirlo sale «Windows protegió su PC»: hay que pulsar «Más información» y «Ejecutar de todas formas». Donde esté activado el Control inteligente de aplicaciones de Windows 11 puede no abrirse; ahí queda Prism o Modrinth.

Firmarlo pone nombre al programa y ayuda a que Windows se fíe, pero **ninguna firma quita el aviso el primer día**: hacen falta semanas y cientos de descargas. Opciones, a diciembre de 2026:

| Opción | Precio | Para quién |
|---|---|---|
| [SignPath Foundation](https://signpath.org/terms) | Gratis | Proyectos con licencia libre, ya publicados y conocidos. Pueden decir que no. Firma a nombre de SignPath |
| [Certum Open Source](https://shop.certum.eu/open-source-code-signing-on-simplysign.html) | 49 € | Particulares con un proyecto de código abierto. Firma a nombre de la persona |
| [Azure Artifact Signing](https://learn.microsoft.com/windows/apps/package-and-deploy/code-signing-options) | Unos 10 $ al mes | Empresas de la UE. Particulares, solo en EE. UU. y Canadá |
| Certificado OV normal | 150 a 300 $ al año | Cualquiera |
| Certificado EV | Más de 400 $ al año | No compensa: ya no se salta el aviso |

Para SignPath o Certum, antes habría que ponerle una licencia libre al repositorio.

## Mac y Linux

No hay instalador propio. En Mac, un programa sin la firma de Apple se bloquea y hay que autorizarlo en Ajustes, así que asusta más que ayuda. La web ofrece lo que ya funciona allí:

- **Prism Launcher 11 o posterior**: el enlace `prismlauncher://import?url=…` importa el paquete con un clic, también en Windows.
- **Modrinth App**: abre el `.mrpack` descargado. Sus enlaces `modrinth://` solo sirven para lo publicado en Modrinth; si algún día se publica allí, también sería un clic.
