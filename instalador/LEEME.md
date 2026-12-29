# CalvosCraft para Windows

Un solo `.exe` con ventana que instala el modpack en el lanzador oficial, lo comprueba y abre el juego. Es opcional: para jugar basta Minecraft normal.

## Qué hace

Al abrirse compara lo instalado con `https://minecraft.calvos.gg/descargas/instalador.json`, archivo por archivo, y su único botón ofrece lo que toque:

| Botón | Cuándo |
|---|---|
| Descargar Minecraft | No está el lanzador oficial, o nunca se ha abierto. Continúa solo cuando aparece |
| Instalar | Primera vez |
| Actualizar | La web tiene un modpack más nuevo |
| Reparar | Falta algo o no es el original. Solo baja lo que esté mal |
| Jugar | Todo correcto. Abre el lanzador oficial con el perfil CalvosCraft puesto |

- Los mods se bajan de Modrinth a `%APPDATA%\.calvoscraft` y se comprueba el sha512 de cada uno.
- En `.minecraft` solo añade la versión de Fabric y el perfil. Guarda una copia de los perfiles (`.antes-de-calvoscraft`).
- No toca mundos, mods ni perfiles del jugador, no pide permisos de administrador, no usa cuentas ni contraseñas y no envía datos. Solo se conecta a la web de CalvosCraft y a Modrinth.
- Sin conexión también deja jugar, si lo instalado está bien.

Para quitarlo: «Ver detalles» y «Desinstalar». Borra lo que puso y conserva partidas, capturas, ajustes y los mods que haya añadido el jugador.

## Construirlo

    sh instalador/construir.sh salida.exe

Hace falta Go 1.27.5. La imagen de la web lo construye sola. Con la misma versión de Go sale el mismo archivo, byte a byte, así que cualquiera puede comprobar que el de la web es este código.

**No lo cambies sin motivo.** Windows avisa ante programas que no conoce, y los reconoce por su huella. Por eso los mods no van dentro: el modpack puede cambiar y el programa sigue siendo el mismo.

La cabecera y el pie de la ventana salen de las imágenes de la web con `node instalador/recursos/dibujar.js`.

## Probarlo

    cd instalador && go test ./...
    go run . -carpeta /tmp/casa        # en Linux o Mac, sin ventana
    CalvosCraft.exe -callado          # en Windows, sin ventana

Con `-web http://127.0.0.1:8080` usa una web local. En Wine funciona la ventana completa.

## Firma

Sin firma, al abrirlo sale «Windows protegió su PC»: hay que pulsar «Más información» y «Ejecutar de todas formas». Donde esté activado el Control inteligente de aplicaciones de Windows 11 puede no abrirse; ahí queda Prism o Modrinth.

La opción elegida es [SignPath Foundation](https://signpath.org/terms), gratis para proyectos de código libre. **Aún no está solicitada.** Ninguna firma quita el aviso el primer día: hacen falta semanas y cientos de descargas.

### Qué pide SignPath

| Condición | Cómo está |
|---|---|
| Licencia libre reconocida (OSI) para todo | **Falta** |
| Construido desde el código, en máquinas de GitHub | Hecho: `.github/workflows/programa-windows.yml` |
| Nombre y versión iguales en cada programa | Hecho: `winres.json` |
| Se puede desinstalar y dice lo que hace | Hecho |
| Publicado y con uso demostrable | **Falta**: el proyecto es nuevo, y pueden rechazarlo por eso |
| Verificación en dos pasos en GitHub y SignPath | La activa el dueño de cada cuenta |
| Una persona aprueba cada firma | En SignPath |
| Página con su «Code signing policy» | Al aceptarlo: el texto está abajo |

### Cuando lo acepten

1. En GitHub, Settings, Secrets and variables, Actions: el secreto `SIGNPATH_API_TOKEN` y las variables `SIGNPATH_ORGANIZACION`, `SIGNPATH_PROYECTO` y `SIGNPATH_POLITICA`, con lo que dé SignPath.
2. En SignPath, configuración del archivo: un `<zip-file>` con `<pe-file path="CalvosCraft.exe">` y dentro `<authenticode-sign />`.
3. En GitHub, Actions, «Programa de Windows», Run workflow con «Pedir la firma» marcado. Hay una hora para aprobarla en SignPath.
4. Descarga `CalvosCraft-firmado`, sube su `firma.pem` a `instalador/` y despliega. No es secreta y solo encaja con este programa exacto. La imagen construye el programa, le pone la firma y la comprueba; la web cambia sola el texto del aviso.
5. Pon en la web y aquí la política, con ese título:

> **Code signing policy**: Free code signing provided by [SignPath.io](https://signpath.io), certificate by [SignPath Foundation](https://signpath.org). Committers, reviewers and approvers: los del repositorio. Privacy policy: this program will not transfer any information to other networked systems unless specifically requested by the user or the person installing or operating it.

Si el código del programa cambia, la construcción de la web se para y pide volver a firmar o borrar `firma.pem`.

### Otras vías gratuitas

| Vía | Cómo está, a diciembre de 2026 |
|---|---|
| [OSSign](https://ossign.org/), otra firma gratuita | Solicitudes suspendidas. Pide licencia libre y 6 meses de actividad: no antes de finales de junio de 2027 |
| winget, el instalador por comandos de Windows | Preparado en `winget/`. Solo cuando este programa esté ya en la web |
| Tienda de Microsoft | Descartada: haría falta un permiso especial para escribir en la carpeta de Minecraft |

Para winget: poner en `InstallerSha256` la huella del archivo publicado (sale en la web), comprobar con `winget validate instalador/winget` y enviar esos archivos a [winget-pkgs](https://learn.microsoft.com/windows/package-manager/package/repository). Cada cambio del programa pide versión y huella nuevas. Lo analizan varios antivirus y pueden rechazarlo.

### Si dicen que no

[Certum Open Source](https://shop.certum.eu/open-source-code-signing-on-simplysign.html) cuesta 49 € y enseña el nombre real de la persona. [Azure Artifact Signing](https://learn.microsoft.com/azure/artifact-signing/quickstart), unos 10 $ al mes con una suscripción de pago, es solo para organizaciones en la UE; Microsoft [no ha aclarado](https://learn.microsoft.com/answers/questions/6034844/) si acepta a un autónomo español. Con cualquiera de las dos, el `firma.pem` se saca igual: `osslsigncode extract-signature -pem -in CalvosCraft.exe -out instalador/firma.pem`.

## Mac y Linux

No hay instalador propio. En Mac, un programa sin la firma de Apple se bloquea y hay que autorizarlo en Ajustes, así que asusta más que ayuda. La web ofrece lo que ya funciona allí:

- **Prism Launcher 11 o posterior**: el enlace `prismlauncher://import?url=…` importa el paquete con un clic, también en Windows.
- **Modrinth App**: abre el `.mrpack` descargado. Sus enlaces `modrinth://` solo sirven para lo publicado en Modrinth; si algún día se publica allí, también sería un clic.
