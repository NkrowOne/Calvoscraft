#INICIO#
$ErrorActionPreference = 'Stop'
$ProgressPreference = 'SilentlyContinue'

$Web        = '@WEB@'
$Paquete    = '@PAQUETE@'
$PaqueteSha = '@PAQUETE_SHA512@'
$Fabric     = '@FABRIC@'
$FabricSha  = '@FABRIC_SHA512@'

$Minecraft = Join-Path $env:APPDATA '.minecraft'
$Carpeta   = Join-Path $env:APPDATA '.calvoscraft'
$Registro  = Join-Path $Carpeta 'calvoscraft-instalado.txt'
$Temporal  = Join-Path ([IO.Path]::GetTempPath()) ('calvoscraft-' + [Guid]::NewGuid().ToString('N'))
$SinBom    = New-Object Text.UTF8Encoding $false

function Huella($archivo) {
    (Get-FileHash -LiteralPath $archivo -Algorithm SHA512).Hash
}

# Baja un archivo y solo lo deja en su sitio si su sha512 es el esperado.
function Bajar($url, $destino, $sha512) {
    if ((Test-Path -LiteralPath $destino) -and (Huella $destino) -eq $sha512) { return }
    New-Item -ItemType Directory -Force -Path (Split-Path -Parent $destino) | Out-Null
    $parcial = "$destino.parcial"
    for ($intento = 1; ; $intento++) {
        try {
            $red = New-Object Net.WebClient
            $red.Headers.Add('User-Agent', 'CalvosCraft-instalador')
            $red.DownloadFile($url, $parcial)
            break
        } catch {
            if ($intento -ge 3) { throw "No se ha podido bajar $url. Comprueba tu conexión y vuelve a abrir este archivo." }
            Start-Sleep -Seconds 2
        }
    }
    if ((Huella $parcial) -ne $sha512) {
        Remove-Item -LiteralPath $parcial -Force
        throw "La descarga no coincide con la esperada: $(Split-Path -Leaf $destino). Baja otra vez el instalador desde la web."
    }
    Move-Item -LiteralPath $parcial -Destination $destino -Force
}

# Ruta dentro de nuestra carpeta; nada puede escribirse fuera de ella.
function Dentro($relativa) {
    $raiz = [IO.Path]::GetFullPath($Carpeta) + [IO.Path]::DirectorySeparatorChar
    $ruta = [IO.Path]::GetFullPath((Join-Path $Carpeta $relativa))
    if (-not $ruta.StartsWith($raiz, [StringComparison]::OrdinalIgnoreCase)) { throw "Ruta no permitida: $relativa" }
    $ruta
}

function Instalar {
    Write-Host ''
    Write-Host '  CalvosCraft' -ForegroundColor Yellow
    Write-Host ''

    # 1. El lanzador oficial tiene que haberse abierto alguna vez, y estar cerrado ahora.
    $perfiles = @('launcher_profiles.json', 'launcher_profiles_microsoft_store.json' |
        ForEach-Object { Join-Path $Minecraft $_ } | Where-Object { Test-Path -LiteralPath $_ })
    if ($perfiles.Count -eq 0) {
        throw 'No encuentro el lanzador de Minecraft. Ábrelo una vez con tu cuenta, ciérralo y vuelve a abrir este archivo.'
    }
    while (Get-Process -Name 'MinecraftLauncher', 'Minecraft' -ErrorAction SilentlyContinue) {
        Read-Host '  Cierra el lanzador de Minecraft y pulsa Intro' | Out-Null
    }

    # 2. El modpack: dentro lleva la lista de mods con su dirección y su sha512.
    Write-Host '  Bajando el modpack...'
    $mrpack = Join-Path $Temporal 'calvoscraft.zip'
    Bajar "$Web/descargas/$Paquete" $mrpack $PaqueteSha
    Add-Type -AssemblyName System.IO.Compression, System.IO.Compression.FileSystem
    $puestos = @()
    $zip = [IO.Compression.ZipFile]::OpenRead($mrpack)
    try {
        $lector = New-Object IO.StreamReader ($zip.GetEntry('modrinth.index.json').Open()), $SinBom
        $indice = $lector.ReadToEnd() | ConvertFrom-Json
        $lector.Dispose()

        $n = 0
        foreach ($mod in $indice.files) {
            $n++
            Write-Host ('  Mod {0} de {1}: {2}' -f $n, @($indice.files).Count, (Split-Path -Leaf $mod.path))
            Bajar @($mod.downloads)[0] (Dentro $mod.path) $mod.hashes.sha512
            $puestos += $mod.path
        }
        foreach ($entrada in $zip.Entries) {
            if (-not $entrada.FullName.StartsWith('overrides/') -or $entrada.Name -eq '') { continue }
            $relativa = $entrada.FullName.Substring('overrides/'.Length)
            $destino = Dentro $relativa
            New-Item -ItemType Directory -Force -Path (Split-Path -Parent $destino) | Out-Null
            [IO.Compression.ZipFileExtensions]::ExtractToFile($entrada, $destino, $true)
            $puestos += $relativa
        }
    } finally {
        $zip.Dispose()
    }

    # 3. Quita los mods de una versión anterior del modpack. Los que hayas añadido tú se quedan.
    if (Test-Path -LiteralPath $Registro) {
        foreach ($viejo in [IO.File]::ReadAllLines($Registro)) {
            if ($viejo -like 'mods/*' -and $puestos -notcontains $viejo) {
                $ruta = Dentro $viejo
                if (Test-Path -LiteralPath $ruta) { Remove-Item -LiteralPath $ruta -Force }
            }
        }
    }
    [IO.File]::WriteAllLines($Registro, [string[]]$puestos, $SinBom)

    # 4. Fabric, igual que lo deja su instalador oficial. El lanzador baja el resto la primera vez.
    Write-Host '  Preparando Fabric...'
    Bajar "$Web/descargas/$Fabric.json" (Join-Path $Minecraft "versions/$Fabric/$Fabric.json") $FabricSha

    # 5. El perfil del lanzador. Antes se guarda una copia del archivo.
    Write-Host '  Añadiendo el perfil al lanzador...'
    $ahora = [DateTime]::UtcNow.ToString("yyyy-MM-dd'T'HH':'mm':'ss.fff'Z'", [Globalization.CultureInfo]::InvariantCulture)
    foreach ($archivo in $perfiles) {
        $datos = [IO.File]::ReadAllText($archivo) | ConvertFrom-Json
        if (-not $datos.PSObject.Properties['profiles']) {
            $datos | Add-Member -NotePropertyName profiles -NotePropertyValue ([pscustomobject]@{})
        }
        $perfil = $null
        if ($datos.profiles.PSObject.Properties['calvoscraft']) { $perfil = $datos.profiles.calvoscraft }
        if (-not $perfil) {
            $perfil = [pscustomobject]@{ name = 'CalvosCraft'; type = 'custom'; created = $ahora; icon = '@ICONO@' }
            # Con 8 GB o más, 4 GB para el juego: con los 2 de serie el modpack va justo.
            $memoria = 0
            try { $memoria = (Get-CimInstance Win32_ComputerSystem).TotalPhysicalMemory } catch { }
            if ($memoria -ge 7GB) { $perfil | Add-Member -NotePropertyName javaArgs -NotePropertyValue '-Xmx4G' }
        }
        $perfil | Add-Member -NotePropertyName gameDir -NotePropertyValue $Carpeta -Force
        $perfil | Add-Member -NotePropertyName lastVersionId -NotePropertyValue $Fabric -Force
        $perfil | Add-Member -NotePropertyName lastUsed -NotePropertyValue $ahora -Force
        $datos.profiles | Add-Member -NotePropertyName calvoscraft -NotePropertyValue $perfil -Force
        $nuevo = "$archivo.nuevo"
        [IO.File]::WriteAllText($nuevo, ($datos | ConvertTo-Json -Depth 50), $SinBom)
        Copy-Item -LiteralPath $archivo -Destination "$archivo.antes-de-calvoscraft" -Force
        Move-Item -LiteralPath $nuevo -Destination $archivo -Force
    }

    Write-Host ''
    Write-Host '  Listo. Abre el lanzador, elige CalvosCraft junto al botón Jugar y entra.' -ForegroundColor Green
}

try {
    [Net.ServicePointManager]::SecurityProtocol = [Net.ServicePointManager]::SecurityProtocol -bor [Net.SecurityProtocolType]::Tls12
    Instalar
} catch {
    Write-Host ''
    Write-Host "  $($_.Exception.Message)" -ForegroundColor Red
    Write-Host '  Si no lo consigues, pide ayuda en discord.gg/Calvos'
    exit 1
} finally {
    if (Test-Path -LiteralPath $Temporal) { Remove-Item -LiteralPath $Temporal -Recurse -Force }
}
