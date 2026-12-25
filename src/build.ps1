param([string]$bt,[string]$platform,[string]$jdk,[string]$out)
$ErrorActionPreference='Stop'
Push-Location $PSScriptRoot
try {
function RunBuildTool($exe) {
 & $exe @args
 if($LASTEXITCODE -ne 0){throw "Failed $exe"}
}
$jar="$platform\android.jar"
New-Item -ItemType Directory -Force ../classes,../dex,../gen,../test | Out-Null
RunBuildTool "$bt\aapt2.exe" compile --dir res -o ../res.zip
RunBuildTool "$bt\aapt2.exe" link -I $jar --manifest AndroidManifest.xml --java ../gen -o ../base.apk ../res.zip
RunBuildTool "$jdk\javac.exe" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar;$bt\core-lambda-stubs.jar" -d ../classes Main.java Fix.java Point.java ../gen/cn/local/pinpoint/R.java
RunBuildTool "$jdk\javac.exe" -cp ../classes -d ../test ../Check.java
RunBuildTool "$jdk\java.exe" -cp "../classes;../test" cn.local.pinpoint.Check
RunBuildTool "$jdk\jar.exe" cf ../classes.jar -C ../classes .
RunBuildTool "$jdk\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --lib $jar --min-api 26 --output ../dex ../classes.jar
Push-Location ../dex
try {
RunBuildTool "$bt\aapt.exe" add ../base.apk classes.dex
} finally { Pop-Location }
RunBuildTool "$bt\zipalign.exe" -f 4 ../base.apk ../aligned.apk
if(!(Test-Path ../pin.p12)){
 $localPassword=[guid]::NewGuid().ToString('N')
 Set-Content ../pin.pass $localPassword -Encoding ascii
 RunBuildTool "$jdk\keytool.exe" -genkeypair -keystore ../pin.p12 -alias pinpoint "-storepass:file" ../pin.pass -keyalg RSA -keysize 3072 -validity 10000 -dname CN=Pinpoint
}
RunBuildTool "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks ../pin.p12 --ks-pass file:../pin.pass --v4-signing-enabled false --out $out ../aligned.apk
RunBuildTool "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose $out
RunBuildTool "$bt\zipalign.exe" -c 4 $out
} finally { Pop-Location }
