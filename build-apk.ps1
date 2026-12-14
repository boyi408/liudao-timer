param(
    [string]$BuildTools = "$env:ANDROID_HOME/build-tools/35.0.0",
    [string]$Platform = "$env:ANDROID_HOME/platforms/android-35",
    [string]$Jdk = $env:JAVA_HOME,
    [string]$Runtime = $env:JAVA_HOME,
    [string]$KeyDir = "$PSScriptRoot/private",
    [string]$Apk = "$PSScriptRoot/build/FourBeans.apk"
)
$ErrorActionPreference = 'Stop'
function Confirm-NativeExit {
    if($LASTEXITCODE -ne 0){ throw "Android tool failed with code $LASTEXITCODE" }
}
$src = Join-Path $PSScriptRoot 'app/src/main'
$out = Join-Path $PSScriptRoot ('build/assemble-' + [Guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force "$out/gen","$out/classes",$KeyDir | Out-Null
$android = Join-Path $Platform 'android.jar'
$aapt = Join-Path $BuildTools 'aapt2.exe'
$manifest = [IO.File]::ReadAllText("$src/AndroidManifest.xml").Replace('<manifest xmlns:', '<manifest package="cn.qike.dou" xmlns:')
[IO.File]::WriteAllText("$out/AndroidManifest.xml",$manifest)
& $aapt compile --dir "$src/res" -o "$out/res.zip"
Confirm-NativeExit
& $aapt link -o "$out/base.apk" -I $android --manifest "$out/AndroidManifest.xml" "$out/res.zip" --version-code 17 --version-name 1.5.8 --java "$out/gen"
Confirm-NativeExit
$files=(Get-ChildItem "$src/java","$out/gen" -Filter '*.java' -Recurse).FullName
& "$Jdk/bin/javac.exe" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$android;$BuildTools/core-lambda-stubs.jar" -d "$out/classes" $files
Confirm-NativeExit
& "$Jdk/bin/jar.exe" cf "$out/java.jar" -C "$out/classes" .
Confirm-NativeExit
& "$Runtime/bin/java.exe" -cp "$BuildTools/lib/d8.jar" com.android.tools.r8.D8 --release --min-api 26 --lib $android --output $out "$out/java.jar"
Confirm-NativeExit
Add-Type -AssemblyName System.IO.Compression.FileSystem
$zip=[IO.Compression.ZipFile]::Open("$out/base.apk",[IO.Compression.ZipArchiveMode]::Update)
try {
  foreach($dex in Get-ChildItem "$out/classes*.dex"){
    [IO.Compression.ZipFileExtensions]::CreateEntryFromFile($zip,$dex.FullName,$dex.Name,[IO.Compression.CompressionLevel]::Optimal) | Out-Null
  }
} finally { $zip.Dispose() }
& "$BuildTools/zipalign.exe" -f -p 4 "$out/base.apk" "$out/aligned.apk"
Confirm-NativeExit
$key="$KeyDir/fourbeans.p12"
$pass="$KeyDir/.local-signing"
if(!(Test-Path -LiteralPath $key)){
    $bytes=New-Object byte[] 24
    $rng=[Security.Cryptography.RandomNumberGenerator]::Create()
    $rng.GetBytes($bytes)
    $rng.Dispose()
    [IO.File]::WriteAllText($pass,[Convert]::ToBase64String($bytes))
    & "$Runtime/bin/keytool.exe" -genkeypair -noprompt -keyalg RSA -keysize 3072 -alias fourbeans -dname 'CN=FourBeans Local Development' -validity 10000 -storetype PKCS12 -keystore $key -storepass:file $pass
    Confirm-NativeExit
}
& "$Runtime/bin/java.exe" -jar "$BuildTools/lib/apksigner.jar" sign --ks $key --ks-key-alias fourbeans --ks-pass "file:$pass" --v4-signing-enabled false --out $Apk "$out/aligned.apk"
Confirm-NativeExit
& "$Runtime/bin/java.exe" -jar "$BuildTools/lib/apksigner.jar" verify --verbose $Apk
Confirm-NativeExit
& "$BuildTools/zipalign.exe" -c -p 4 $Apk
Confirm-NativeExit
Get-FileHash $Apk -Algorithm SHA256
