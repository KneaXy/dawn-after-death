# Builds the Forge and Fabric files without Gradle, using the libraries of an existing game installation.
# Needs Minecraft 1.20.1 with Forge 47.4.10 and with Fabric, both started once, and a JDK 17 to 25 in PATH.
param([string]$Install = "$env:USERPROFILE\curseforge\minecraft\Install")
$ErrorActionPreference = 'Stop'
Set-Location -LiteralPath $PSScriptRoot

$version = '1.4.2'
$libraries = "$Install\libraries"
$game = "$Install\versions\1.20.1\1.20.1.jar"
$official = "$libraries\net\minecraft\client\1.20.1-20230612.114412\client-1.20.1-20230612.114412-mappings.txt"
$srg = "$libraries\de\oceanlabs\mcp\mcp_config\1.20.1-20230612.114412\mcp_config-1.20.1-20230612.114412-mappings.txt"
$intermediary = "$libraries\net\fabricmc\intermediary\1.20.1\intermediary-1.20.1.jar"
$tools = @("$libraries\net\fabricmc\tiny-remapper\0.8.2\tiny-remapper-0.8.2.jar")
$tools += 'asm', 'asm-commons', 'asm-tree', 'asm-util', 'asm-analysis' | ForEach-Object { "$libraries\org\ow2\asm\$_\9.7.1\$_-9.7.1.jar" }
$api = @(
    "$libraries\net\fabricmc\sponge-mixin\0.15.4+mixin.0.8.7\sponge-mixin-0.15.4+mixin.0.8.7.jar"
    "$libraries\net\minecraftforge\javafmllanguage\1.20.1-47.4.10\javafmllanguage-1.20.1-47.4.10.jar"
    "$libraries\net\minecraftforge\forge\1.20.1-47.4.10\forge-1.20.1-47.4.10-universal.jar"
    "$libraries\net\minecraftforge\eventbus\6.0.5\eventbus-6.0.5.jar"
)
$missing = @($game, $official, $srg, $intermediary) + $tools + $api | Where-Object { !(Test-Path -LiteralPath $_) }
if ($missing) { throw "Missing files. Start Forge 47.4.10 and Fabric for Minecraft 1.20.1 once, or use -Install:`n$($missing -join "`n")" }

function Invoke-Tool([string]$Program, [string[]]$Arguments) {
    & $Program @Arguments
    if ($LASTEXITCODE) { throw "$Program failed" }
}

# The game with Mojang's official names, kept between builds. Never share this file.
$cache = Join-Path $PSScriptRoot 'build\game'
$named = "$cache\named.jar"
$remap = @('-cp', ($tools + 'build\tools' -join ';'), 'Remap')
Remove-Item build\classes, build\tools, build\jars -Recurse -Force -ErrorAction SilentlyContinue
New-Item -ItemType Directory build\classes\common, build\classes\forge, build\tools, build\jars, $cache -Force | Out-Null
Invoke-Tool javac @('--release', '17', '-cp', ($tools -join ';'), '-d', 'build\tools', 'tools\Remap.java')
if (!(Test-Path $named)) {
    Push-Location $cache
    try { Invoke-Tool jar @('xf', $intermediary, 'mappings/mappings.tiny') } finally { Pop-Location }
    Invoke-Tool java ($remap + @('mappings', $official, "$cache\mappings\mappings.tiny", $srg, $cache))
    Invoke-Tool java ($remap + @('jar', "$cache\named.tiny", 'official', 'named', $game, "$cache\partial.jar"))
    Move-Item "$cache\partial.jar" $named
}

$classpath = @('build\classes\common', $named) + $api
foreach ($library in (Get-Content "$Install\versions\1.20.1\1.20.1.json" -Raw | ConvertFrom-Json).libraries) {
    $path = "$libraries\$($library.downloads.artifact.path)"
    if (Test-Path -LiteralPath $path -PathType Leaf) { $classpath += $path }
}
$options = @('--release', '17', '-encoding', 'UTF-8', '-proc:none', '-cp', ($classpath -join ';'))
Invoke-Tool javac ($options + @('-d', 'build\classes\common') + (Get-ChildItem common\java -Recurse -Filter *.java | ForEach-Object FullName))
Invoke-Tool javac ($options + @('-d', 'build\classes\forge') + (Get-ChildItem forge\java -Recurse -Filter *.java | ForEach-Object FullName))

Set-Content build\forge.mf "MixinConfigs: kneaxydawn.mixins.json"
Invoke-Tool jar @('cf', 'build\jars\common.jar', '-C', 'build\classes\common', '.')
foreach ($loader in 'forge', 'fabric') {
    $names = if ($loader -eq 'forge') { 'srg' } else { 'intermediary' }
    $output = "build\Dawn-After-Death-$version-$loader-1.20.1.jar"
    $code = Join-Path $PSScriptRoot "build\jars\$loader"
    Remove-Item $output -ErrorAction SilentlyContinue
    Invoke-Tool java ($remap + @('jar', "$cache\$loader.tiny", 'named', $names, 'build\jars\common.jar', "$code.jar", $named))
    New-Item -ItemType Directory $code | Out-Null
    Push-Location $code
    try { Invoke-Tool jar @('xf', "$code.jar") } finally { Pop-Location }
    Remove-Item "$code\META-INF" -Recurse -Force -ErrorAction SilentlyContinue
    $contents = @('-C', $code, '.', '-C', 'common\resources', '.', '-C', "$loader\resources", '.')
    if ($loader -eq 'forge') { Invoke-Tool jar (@('cfm', $output, 'build\forge.mf') + $contents + @('-C', 'build\classes\forge', '.')) }
    else { Invoke-Tool jar (@('cf', $output) + $contents) }
    Write-Output "Built: $output"
}
