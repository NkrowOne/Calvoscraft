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
- No toca mundos, mods ni perfiles del jugador, no pide permisos de administrador, no usa cuentas ni contraseñas y no envía datos.
- Sin conexión también deja jugar, si lo instalado está bien.

Para quitarlo: borrar esa carpeta y el perfil.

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

La firma dice quién lo ha hecho y suma confianza entre versiones, pero **ninguna quita el aviso el primer día**: hacen falta semanas y cientos de descargas. Opciones, a diciembre de 2026:

| Opción | Precio | Nombre que se ve | Para quién |
|---|---|---|---|
| [Azure Artifact Signing](https://learn.microsoft.com/azure/artifact-signing/quickstart) | Unos 10 $ al mes | El de la empresa | Empresas de la UE. Un particular español no puede |
| [Certum Open Source](https://shop.certum.eu/open-source-code-signing-on-simplysign.html) | 49 € | «Open Source Developer» y el nombre real de la persona | Particulares. Piden DNI, un recibo a su nombre y una web pública del proyecto que los relacione. No vale para programas de pago |
| [SignPath Foundation](https://signpath.org/terms) | Gratis | SignPath Foundation | Proyectos con licencia libre y algo de recorrido. Pueden decir que no |
| [Certum Standard](https://shop.certum.eu/standard-code-signing-in-the-cloud.html) | Desde 209 € al año | El de la persona o empresa | Cualquiera |

Un certificado EV cuesta más y ya no se salta el aviso. Certum Open Source y SignPath son para código libre, y este repositorio aún no tiene licencia.

### Cuando haya certificado

La firma se guarda en `instalador/firma.pem`: no es secreta y solo encaja con este programa exacto. La clave nunca va al repositorio.

1. Descarga el programa de la web y fírmalo con el certificado, **con sello de tiempo** (así sigue valiendo cuando caduque). Con SignTool en Windows: `signtool sign /n "Nombre del certificado" /fd sha256 /tr http://time.certum.pl /td sha256 CalvosCraft.exe`
2. Saca la firma: `osslsigncode extract-signature -pem -in CalvosCraft.exe -out instalador/firma.pem`
3. Sube `firma.pem` y despliega. La imagen construye el programa, le pone la firma y comprueba que encaja; la web cambia sola el texto del aviso.

Si el código del programa cambia, la construcción se para y pide volver a firmar o borrar `firma.pem`.

## Mac y Linux

No hay instalador propio. En Mac, un programa sin la firma de Apple se bloquea y hay que autorizarlo en Ajustes, así que asusta más que ayuda. La web ofrece lo que ya funciona allí:

- **Prism Launcher 11 o posterior**: el enlace `prismlauncher://import?url=…` importa el paquete con un clic, también en Windows.
- **Modrinth App**: abre el `.mrpack` descargado. Sus enlaces `modrinth://` solo sirven para lo publicado en Modrinth; si algún día se publica allí, también sería un clic.
