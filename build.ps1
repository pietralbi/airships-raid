param(
    [string]$Game = 'C:\Program Files (x86)\Steam\steamapps\common\Airships Conquer the Skies',
    [string]$Jdk = 'C:\Program Files\Wolfram Research\Wolfram\14.2\SystemFiles\Java\Windows-x86-64',
    [string]$Aml = "$PSScriptRoot\..\AirshipsModLoader\out"
)
$ErrorActionPreference = 'Stop'
Push-Location $PSScriptRoot
try {
    $work = [IO.Directory]::CreateDirectory("$pwd\.local\$([guid]::NewGuid())").FullName
    $classes = [IO.Directory]::CreateDirectory("$work\classes").FullName
    $mods = [IO.Directory]::CreateDirectory("$work\mods").FullName
    $dist = [IO.Directory]::CreateDirectory("$pwd\dist").FullName
    $cp = "$Game\asplit-A.zip;$Game\asplit-B.zip;$Game\lib\*"
    $exports = @('--add-exports', 'java.base/jdk.internal.org.objectweb.asm=ALL-UNNAMED',
                 '--add-exports', 'java.base/jdk.internal.org.objectweb.asm.tree=ALL-UNNAMED')
    & "$Jdk\bin\javac.exe" @exports -d "$work\build" src/Patch.java
    if ($LASTEXITCODE) { throw 'Patch compiler failed' }
    & "$Jdk\bin\java.exe" @exports -cp "$work\build;$cp" Patch "$work\transformed"
    if ($LASTEXITCODE) { throw 'Transformation failed' }
    $stubs = [IO.Directory]::CreateDirectory("$work\stubs\com\zarkonnen\airships").FullName
    Copy-Item "$work\transformed\Fleet" "$stubs\Fleet.class"
    & python src/delta.py $Game "$work\transformed" "$classes\patches"
    if ($LASTEXITCODE) { throw 'Patch packaging failed' }
    & "$Jdk\bin\javac.exe" --release 8 -Xlint:-options -cp "$work\stubs;$Aml\aml-api.jar;$cp" -d $classes src/Raid.java src/RaidMod.java
    if ($LASTEXITCODE) { throw 'Mod compiler failed' }
    $images = [IO.Directory]::CreateDirectory("$classes/com/zarkonnen/airships/images").FullName
    Copy-Item takeover_RAID.png $images
    & "$Jdk\bin\jar.exe" cf "$mods\raid.jar" -C $classes . -C src aml.properties
    if ($LASTEXITCODE) { throw 'JAR packaging failed' }
    Copy-Item "$Aml\aml-loader.jar"$work
    & "$Jdk\bin\javac.exe" --release 8 -Xlint:-options -cp "$mods\raid.jar;$work\stubs;$cp" -d "$work\tests" tests/*.java
    if ($LASTEXITCODE) { throw 'Test compiler failed' }
    & "$Game\jre\bin\java.exe" -Xverify:all -ea "-javaagent:$work\aml-loader.jar" -cp "$work\tests;$cp" raid.Test $Game
    if ($LASTEXITCODE) { throw "Tests failed. See $work\logs" }
    Copy-Item "$mods\raid.jar" "$dist\raid.jar"
    Write-Host "Built $dist\raid.jar"
} finally {
    Pop-Location
}
