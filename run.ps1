# ============================================
#  CBDC - Script de compilacion y arranque
# ============================================
param(
    [Parameter(Position = 0)]
    [ValidateSet("servidor", "cliente")]
    [string]$Modo
)

$env:JAVA_HOME = "C:\Program Files\Java\jdk-17"
$env:PATH = "$env:JAVA_HOME\bin;$env:PATH"

$Base = Split-Path -Parent $MyInvocation.MyCommand.Path
$Src = Join-Path $Base "src\main\java"
$Lib = Join-Path $Base "lib"
$Out = Join-Path $Base "build\classes"
$Res = Join-Path $Base "src\main\resources"

$Jars = @(
    (Join-Path $Lib "sqlite-jdbc-3.45.1.0.jar"),
    (Join-Path $Lib "flatlaf-3.4.jar"),
    (Join-Path $Lib "gson-2.10.1.jar"),
    (Join-Path $Lib "slf4j-api-2.0.9.jar"),
    (Join-Path $Lib "slf4j-nop-2.0.9.jar")
)
$CP = $Jars -join ";"

Write-Host "[CBDC] Compilando..." -ForegroundColor Cyan

# Crear directorio de salida
if (-not (Test-Path $Out)) { New-Item -ItemType Directory -Path $Out -Force | Out-Null }

# Copiar recursos
if (Test-Path $Res) { Copy-Item -Path "$Res\*" -Destination $Out -Recurse -Force -ErrorAction SilentlyContinue }

# Obtener todos los .java
$Sources = Get-ChildItem -Path $Src -Filter "*.java" -Recurse | ForEach-Object { $_.FullName }

# Compilar
& "$env:JAVA_HOME\bin\javac.exe" -encoding UTF-8 -source 17 -target 17 -cp "$CP" -d "$Out" $Sources 2>&1

if ($LASTEXITCODE -ne 0) {
    Write-Host "[CBDC] Error de compilacion!" -ForegroundColor Red
    exit 1
}

Write-Host "[CBDC] Compilacion exitosa! ($($Sources.Count) ficheros)" -ForegroundColor Green
Write-Host ""

if (-not $Modo) {
    Write-Host "Uso: .\run.ps1 servidor" -ForegroundColor Yellow
    Write-Host "     .\run.ps1 cliente" -ForegroundColor Yellow
    Write-Host ""
    Write-Host "  servidor  - Arranca el panel de control del BCE"
    Write-Host "  cliente   - Arranca un cliente bancario"
    exit 0
}

$RunCP = "$Out;$CP"

if ($Modo -eq "servidor") {
    Write-Host "[CBDC] Arrancando Servidor BCE..." -ForegroundColor Green
    & "$env:JAVA_HOME\bin\java.exe" -cp "$RunCP" cbdc.server.ServidorCBDC
}
elseif ($Modo -eq "cliente") {
    Write-Host "[CBDC] Arrancando Cliente CBDC..." -ForegroundColor Green
    & "$env:JAVA_HOME\bin\java.exe" -cp "$RunCP" cbdc.client.ClienteCBDC
}
