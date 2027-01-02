param(
 [Parameter(Mandatory=$true)] [string]$Player,
 [Parameter(Mandatory=$true)] [string]$GameFiles,
 [Parameter(Mandatory=$true)] [string]$AndroidJar,
 [Parameter(Mandatory=$true)] [string]$BuildTools,
 [Parameter(Mandatory=$true)] [string]$NdkBin,
 [Parameter(Mandatory=$true)] [string]$Build,
 [Parameter(Mandatory=$true)] [string]$Output,
 [string]$Python="python",
 [switch]$ReuseData,
 [switch]$ReuseNative,
 [switch]$NoData
)
$ErrorActionPreference='Stop'
function Assert-Result { if ($LASTEXITCODE -ne 0) { throw "Build step failed with code $LASTEXITCODE" } }
$Build=[IO.Path]::GetFullPath($Build)
$Output=[IO.Path]::GetFullPath($Output)
$jdk=Join-Path $env:JAVA_HOME 'bin'
$classes=Join-Path $Build ("classes-"+[Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force $Build,"$Build/dex","$Build/stub",$classes | Out-Null
& "$PSScriptRoot/Art.ps1" -GameFiles $GameFiles -Build $Build
& $Python "$PSScriptRoot/events.py" $Build
Assert-Result
& $Python "$PSScriptRoot/choices.py" $Build
Assert-Result
if (!$ReuseData) {
 if ($NoData) {
  & $Python "$PSScriptRoot/pack.py" preparebase $Build $Player
 } else {
  & $Python "$PSScriptRoot/pack.py" prepare $Build $Player $GameFiles
 }
 Assert-Result
}
if (!$ReuseNative) {
 & "$NdkBin/clang++.exe" -no-canonical-prefixes --target=aarch64-linux-android26 -std=c++17 -shared -fPIC -O2 -static-libstdc++ '-Wl,-z,max-page-size=16384' -Wall -I "$Build" -I "$PSScriptRoot/../DuoShared" "$PSScriptRoot/bridge.cpp" -o "$Build/libduo.so" -llog -ldl
 Assert-Result
}
Copy-Item "$PSScriptRoot/UnityPlayerActivity.stub" "$Build/UnityPlayerActivity.java" -Force
& "$jdk/javac.exe" --release 8 -classpath "$AndroidJar" -d "$Build/stub" "$Build/UnityPlayerActivity.java"
Assert-Result
& "$jdk/javac.exe" --release 8 -encoding UTF-8 -classpath "$AndroidJar;$Build/stub" -d $classes "$PSScriptRoot/Start.java" "$PSScriptRoot/Game.java" "$PSScriptRoot/Panel.java" "$PSScriptRoot/../DuoShared/DialogueHints.java" "$PSScriptRoot/../DuoShared/Exploration.java" "$PSScriptRoot/../DuoShared/MiniPanel.java" "$PSScriptRoot/../DuoShared/Companion.java" "$PSScriptRoot/../DuoShared/Imprint.java" "$PSScriptRoot/../DuoShared/InstalledData.java"
Assert-Result
& "$jdk/jar.exe" "-J-Djava.io.tmpdir=$Build" cf "$Build/ui.jar" -C $classes duo
Assert-Result
& "$jdk/java.exe" -cp "$BuildTools/lib/d8.jar" com.android.tools.r8.D8 --lib "$AndroidJar" --classpath "$Build/stub" --min-api 26 --output "$Build/dex" "$Build/ui.jar"
Assert-Result
& $Python "$PSScriptRoot/pack.py" assemble $Build
Assert-Result
& $Python "$PSScriptRoot/../Tools/DuoBuilder/alignment.py" "$Build/raw.apk" "$Build/aligned.apk"
Assert-Result
$key="$Build/local.p12"
$secret="$Build/key.pass"
if (!(Test-Path $key)) {
 $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
 $bytes=New-Object byte[] 32
 $rng.GetBytes($bytes)
 [IO.File]::WriteAllText($secret,[Convert]::ToBase64String($bytes))
 & "$jdk/keytool.exe" -genkeypair -keystore $key -storepass:file $secret -alias duo -keyalg RSA -keysize 3072 -validity 10000 -dname "CN=RP Duo local build" -storetype PKCS12
 Assert-Result
}
& "$jdk/java.exe" -Xmx2g -jar "$BuildTools/lib/apksigner.jar" sign --ks $key --ks-pass "file:$secret" --v1-signing-enabled false --v4-signing-enabled false --out $Output "$Build/aligned.apk"
Assert-Result
& "$jdk/java.exe" -jar "$BuildTools/lib/apksigner.jar" verify --verbose --print-certs $Output
Assert-Result
& "$BuildTools/zipalign.exe" -c -P 16 4 $Output
Assert-Result
Get-FileHash -LiteralPath $Output
