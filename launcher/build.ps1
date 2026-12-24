# Compila y firma Socio TV. Uso: .\build.ps1   (con -Install también lo instala en el TV)
param([switch]$Install, [string]$Tv = $env:SOCIO_TV)
$ErrorActionPreference = 'Stop'
$pass = $env:SOCIO_KS_PASS
if (-not $pass) { throw 'Define SOCIO_KS_PASS (minimo 6 caracteres) con la clave de tu firma.' }
if ($Install -and -not $Tv) { throw 'Indica el TV: -Tv IP:5555 o la variable SOCIO_TV.' }
$root = Split-Path $PSScriptRoot
$env:JAVA_HOME = (Get-ChildItem "$root\tools\jdk" -Directory)[0].FullName
$env:Path = "$env:JAVA_HOME\bin;$env:Path"
$bt = "$root\tools\sdk\build-tools\34.0.0"
$jar = "$root\tools\sdk\platforms\android-34\android.jar"
$out = "$PSScriptRoot\build"
if (Test-Path $out) { Remove-Item $out -Recurse -Force }
New-Item -ItemType Directory "$out\classes", "$out\dex" | Out-Null

function Test-Step($name) { if ($LASTEXITCODE -ne 0) { throw "Falló: $name" } }

& "$bt\aapt2.exe" compile --dir "$PSScriptRoot\res" -o "$out\res.zip"; Test-Step 'recursos'
& "$bt\aapt2.exe" link -o "$out\base.apk" -I $jar --manifest "$PSScriptRoot\AndroidManifest.xml" "$out\res.zip"; Test-Step 'empaquetado'
$sources = (Get-ChildItem "$PSScriptRoot\src" -Recurse -Filter *.java).FullName
& javac -encoding UTF-8 -source 8 -target 8 -Xlint:-options -classpath $jar -d "$out\classes" $sources; Test-Step 'javac'
$classes = (Get-ChildItem "$out\classes" -Recurse -Filter *.class).FullName
& java -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --min-api 28 --lib $jar --output "$out\dex" $classes; Test-Step 'd8'
& jar uf "$out\base.apk" -C "$out\dex" classes.dex; Test-Step 'agregar dex'
& "$bt\zipalign.exe" -f 4 "$out\base.apk" "$out\aligned.apk"; Test-Step 'zipalign'

# Clave propia de este PC; guardarla permite actualizar la app sin reinstalar.
$ks = "$PSScriptRoot\socio.keystore"
if (-not (Test-Path $ks)) {
    & keytool -genkeypair -keystore $ks -storepass $pass -keypass $pass -alias socio -keyalg RSA -keysize 2048 -validity 10000 -dname "CN=Socio TV"
    Test-Step 'keytool'
}
& "$bt\apksigner.bat" sign --ks $ks --ks-pass "pass:$pass" --out "$PSScriptRoot\socio-tv.apk" "$out\aligned.apk"; Test-Step 'firma'
"APK listo: $PSScriptRoot\socio-tv.apk"

if ($Install) {
    $adb = "$root\adb\platform-tools\adb.exe"
    & $adb connect $Tv
    & $adb -s $Tv install -r "$PSScriptRoot\socio-tv.apk"; Test-Step 'instalación'
    & $adb -s $Tv shell am start -n tv.socio.launcher/.MainActivity
}
