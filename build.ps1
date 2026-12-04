param(
    [string]$GameDir = 'D:\jokasdvjk\steamapps\common\SlayTheSpire',
    [string]$WorkshopDir = 'D:\jokasdvjk\steamapps\workshop\content\646570',
    [string]$JavaHome = ''
)

$ErrorActionPreference = 'Stop'
$root = $PSScriptRoot
$libs = Join-Path $root 'libs'
$out = Join-Path $root 'build'

if (-not $JavaHome) {
    $candidates = @(
        'C:\Program Files\Java\jdk-26.0.2',
        'C:\Program Files\Java\jdk-17',
        'C:\Program Files\Java\jdk1.8.0_144'
    ) | Where-Object { Test-Path $_ }
    $candidates = @($candidates)
    if (-not $candidates) { throw 'JDK not found; pass -JavaHome' }
    $JavaHome = $candidates[0]
}
$javac = Join-Path $JavaHome 'bin\javac.exe'
$jarExe = Join-Path $JavaHome 'bin\jar.exe'
if (-not (Test-Path $javac)) { throw "Missing $javac" }

New-Item -ItemType Directory -Force $libs, $out | Out-Null
function EnsureLib([string]$name, [string]$source) {
    $target = Join-Path $libs $name
    if (Test-Path $target) { return }
    if (-not (Test-Path $source)) { throw "Missing $name (expected at $source)" }
    Copy-Item $source $target
}
EnsureLib 'desktop-1.0.jar' (Join-Path $GameDir 'desktop-1.0.jar')
EnsureLib 'ModTheSpire.jar' (Join-Path $WorkshopDir '1605060445\ModTheSpire.jar')
EnsureLib 'BaseMod.jar' (Join-Path $WorkshopDir '1605833019\BaseMod.jar')
EnsureLib 'TextureReplacer.jar' (Join-Path $WorkshopDir '2961840292\TextureReplacer.jar')

$cp = (Get-ChildItem $libs -Filter '*.jar' | ForEach-Object FullName) -join ';'
$classes = Join-Path $out 'classes'
if (Test-Path $classes) { Remove-Item $classes -Recurse -Force }
New-Item -ItemType Directory -Force $classes | Out-Null

$sources = Get-ChildItem (Join-Path $root 'src\main\java') -Recurse -Filter '*.java' | ForEach-Object FullName
& $javac -J-Xmx256m -encoding UTF-8 --release 8 -Xlint:-options -cp $cp -d $classes @sources
if ($LASTEXITCODE -ne 0) { throw 'Compilation failed' }

$manifest = Join-Path $out 'ModTheSpire.json'
$json = '{' +
    '"modid":"kaguya_silent",' +
    '"name":"Kaguya Silent (STS1 port)",' +
    '"author_list":["Shirayoi=Kaguya"],' +
    '"description":"Source-only build; generate assets locally with tools/.",' +
    '"version":"0.46.0",' +
    '"sts_version":"12-18-2022",' +
    '"mts_version":"3.24.0",' +
    '"dependencies":["basemod","texturereplacer"]' +
    '}'
Set-Content -Path $manifest -Value $json -Encoding UTF8

$jarPath = Join-Path $out 'KaguyaSilent.jar'
if (Test-Path $jarPath) { Remove-Item $jarPath -Force }
Copy-Item $manifest (Join-Path $classes 'ModTheSpire.json') -Force
& $jarExe --create --file $jarPath -C $classes .
if ($LASTEXITCODE -ne 0) { throw 'Packaging failed' }
Write-Host "Built $jarPath"
