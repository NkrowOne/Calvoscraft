# Firma CalvosCraft.exe con el certificado de Certum y propone la firma en GitHub. Se ejecuta en Windows, con
# SimplySign Desktop conectado. La clave no sale de Certum y aquí no se guarda ninguna contraseña ni ningún código.
#   irm https://raw.githubusercontent.com/NkrowOne/Calvoscraft/main/instalador/Firmar-Programa.ps1 | iex
param(
    [string]$Carpeta, # Solo para pruebas: donde está CalvosCraft.exe. Deja allí firma.pem y no toca GitHub
    [string]$Huella   # Solo para pruebas: otro certificado
)

$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'
[Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
$Repo = 'NkrowOne/Calvoscraft'
$Trabajo = Join-Path $env:LOCALAPPDATA 'CalvosCraftFirma'

function Paso([string]$Texto) { Write-Host "  $Texto" -ForegroundColor Cyan }
function Comprobar([string]$Motivo) { if ($LASTEXITCODE -ne 0) { throw $Motivo } }

# 1. El certificado, antes de descargar nada
if (-not $Huella) {
    $Certificados = @(Get-ChildItem Cert:\CurrentUser\My -CodeSigningCert | Where-Object {
        $_.HasPrivateKey -and $_.Issuer -match 'Certum' -and $_.NotAfter -gt (Get-Date)
    } | Sort-Object NotAfter -Descending)
    if (-not $Certificados) {
        throw 'No se encuentra el certificado. Abre SimplySign Desktop, conéctate con el código del móvil y vuelve a intentarlo.'
    }
    $Huella = $Certificados[0].Thumbprint
    Paso "Certificado: $($Certificados[0].GetNameInfo('SimpleName', $false)), válido hasta el $($Certificados[0].NotAfter.ToString('dd/MM/yyyy'))"
}

# 2. El programa sin firmar, tal como lo ha construido GitHub
$Proponer = -not $Carpeta
if ($Proponer) {
    if (-not (Get-Command gh -ErrorAction SilentlyContinue)) {
        throw 'Falta GitHub CLI. Instálalo con «winget install GitHub.cli», abre otra ventana de PowerShell y vuelve a intentarlo.'
    }
    gh auth status --hostname github.com | Out-Null
    Comprobar 'Inicia sesión en GitHub con «gh auth login» y vuelve a intentarlo.'
    $Ejecucion = (gh run list --repo $Repo --workflow programa-windows.yml --branch main --status success --limit 1 --json databaseId | ConvertFrom-Json).databaseId
    Comprobar 'No se han podido consultar las compilaciones en GitHub.'
    if (-not $Ejecucion) { throw 'GitHub no tiene ninguna compilación del programa en main.' }
    Paso 'Descargando el programa...'
    $Carpeta = Join-Path $Trabajo 'programa'
    if (Test-Path -LiteralPath $Carpeta) { Remove-Item -LiteralPath $Carpeta -Recurse -Force }
    gh run download $Ejecucion --repo $Repo --name CalvosCraft-sin-firma --dir $Carpeta
    Comprobar 'No se ha podido descargar el programa. GitHub lo conserva 90 días: si ha pasado más tiempo, ejecuta «Programa de Windows» en Actions.'
}
$Carpeta = (Resolve-Path -LiteralPath $Carpeta).ProviderPath
$Programa = Join-Path $Carpeta 'CalvosCraft.exe'

# 3. SignTool, la herramienta de Microsoft, de su paquete oficial
$VersionHerramientas = '10.0.28000.3231'
$Herramientas = Join-Path $Trabajo "signtool-$VersionHerramientas"
$SignTool = Join-Path $Herramientas 'bin\10.0.28000.0\x64\signtool.exe'
if (-not (Test-Path -LiteralPath $SignTool)) {
    Paso 'Descargando SignTool...'
    New-Item -ItemType Directory -Force $Trabajo | Out-Null
    $Zip = Join-Path $Trabajo 'signtool.zip'
    Invoke-WebRequest "https://api.nuget.org/v3-flatcontainer/microsoft.windows.sdk.buildtools/$VersionHerramientas/microsoft.windows.sdk.buildtools.$VersionHerramientas.nupkg" -OutFile $Zip -UseBasicParsing
    if ((Get-FileHash -LiteralPath $Zip -Algorithm SHA256).Hash -ne '8a4264ae5b6294fbe74718f954fe276a5ee88c0df2b2483a6e5f53ce2be963d0') {
        throw 'SignTool no ha llegado bien. Vuelve a intentarlo.'
    }
    Expand-Archive -LiteralPath $Zip -DestinationPath $Herramientas -Force
    Remove-Item -LiteralPath $Zip
}

Paso 'Firmando...'
& $SignTool sign /sha1 $Huella /fd sha256 /tr http://time.certum.pl /td sha256 /d CalvosCraft $Programa
Comprobar 'No se ha podido firmar. Comprueba que SimplySign Desktop sigue conectado.'
& $SignTool verify /pa /all /tw $Programa
Comprobar 'La firma no es válida.'

# 4. La firma se guarda aparte: la imagen de la web vuelve a construir el programa y se la pone
$Datos = [IO.File]::ReadAllBytes($Programa)
$Entrada = [BitConverter]::ToInt32($Datos, 60) + 24 + 144 # Tabla de certificados de un .exe de 64 bits
$Inicio = [BitConverter]::ToInt32($Datos, $Entrada)
# Ocho bytes de cabecera y, detrás, la firma, que indica su propio tamaño en los bytes 2 y 3
if ($Datos[$Inicio + 8] -ne 0x30 -or $Datos[$Inicio + 9] -ne 0x82) { throw 'La firma no tiene el formato esperado.' }
$Tamano = 4 + 256 * $Datos[$Inicio + 10] + $Datos[$Inicio + 11]
$Base64 = [Convert]::ToBase64String($Datos, $Inicio + 8, $Tamano) -replace '(.{64})(?=.)', "`$1`n"
$Firma = Join-Path $Carpeta 'firma.pem'
[IO.File]::WriteAllText($Firma, "-----BEGIN PKCS7-----`n$Base64`n-----END PKCS7-----`n")
if (-not $Proponer) { return }

# 5. Una propuesta de cambio con la firma, que no es secreta y solo encaja con este programa exacto
Paso 'Enviando la firma a GitHub...'
$Rama = "firma-programa-$(Get-Date -Format yyyyMMdd-HHmmss)"
$Base = gh api "repos/$Repo/git/ref/heads/main" --jq .object.sha
Comprobar 'No se ha podido consultar main en GitHub.'
gh api "repos/$Repo/git/refs" -f "ref=refs/heads/$Rama" -f "sha=$Base" --silent
Comprobar 'No se ha podido crear la rama en GitHub.'
$Campos = @('-X', 'PUT', '-f', 'message=Firma del programa de Windows', '-f', "branch=$Rama", '-f', "content=$([Convert]::ToBase64String([IO.File]::ReadAllBytes($Firma)))")
$Anterior = ((gh api "repos/$Repo/git/trees/${Base}:instalador" | ConvertFrom-Json).tree | Where-Object path -eq 'firma.pem').sha
Comprobar 'No se ha podido consultar la firma anterior.'
if ($Anterior) { $Campos += '-f', "sha=$Anterior" }
gh api "repos/$Repo/contents/instalador/firma.pem" $Campos --silent
Comprobar 'No se ha podido subir la firma.'
gh pr create --repo $Repo --base main --head $Rama --title 'Firma del programa de Windows' --body 'Firma de CalvosCraft.exe con el certificado de Certum. Al unirla, la web publica el programa firmado.'
Comprobar "La firma está en la rama $Rama, pero no se ha podido crear la propuesta."
Write-Host '  Firma enviada. Falta unir la propuesta para que la web publique el programa firmado.' -ForegroundColor Green
