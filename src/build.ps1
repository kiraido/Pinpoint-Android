param([string]$bt,[string]$platform,[string]$jdk,[string]$out,[string]$signingDir)
$ErrorActionPreference='Stop'
Push-Location $PSScriptRoot
try {
function RunBuildTool($exe) {
 & $exe @args
 if($LASTEXITCODE -ne 0){throw "Failed $exe"}
}
$jar="$platform\android.jar"
$build = Join-Path '../classes' ([guid]::NewGuid().ToString('N'))
New-Item -ItemType Directory -Force $build,../dex,../gen,../test | Out-Null
RunBuildTool "$bt\aapt2.exe" compile --dir res -o ../res.zip
RunBuildTool "$bt\aapt2.exe" link -I $jar --manifest AndroidManifest.xml --java ../gen -o ../base.apk ../res.zip
RunBuildTool "$jdk\javac.exe" -encoding UTF-8 -source 8 -target 8 -bootclasspath "$jar;$bt\core-lambda-stubs.jar" -d $build Main.java Ui.java Fix.java Point.java Session.java Coordinates.java PairReader.java History.java HistoryPage.java ../gen/cn/local/pinpoint/R.java
RunBuildTool "$jdk\javac.exe" -encoding UTF-8 -cp $build -d ../test ../Check.java
RunBuildTool "$jdk\java.exe" -cp "$build;../test" cn.local.pinpoint.Check
RunBuildTool "$jdk\jar.exe" cf ../classes.jar -C $build .
RunBuildTool "$jdk\java.exe" -cp "$bt\lib\d8.jar" com.android.tools.r8.D8 --lib $jar --min-api 26 --output ../dex ../classes.jar
Push-Location ../dex
try {
RunBuildTool "$bt\aapt.exe" add ../base.apk classes.dex
} finally { Pop-Location }
RunBuildTool "$bt\zipalign.exe" -f 4 ../base.apk ../aligned.apk
if($signingDir){
 if(![IO.Path]::IsPathFullyQualified($signingDir)){throw 'Use an absolute signing directory'}
 $key=Join-Path $signingDir pin.p12
 $pass=Join-Path $signingDir pin.pass
 if(!(Test-Path -LiteralPath $key -PathType Leaf) -or !(Test-Path -LiteralPath $pass -PathType Leaf)){throw 'Missing signing files'}
}else{
 $key='../pin.p12'
 $pass='../pin.pass'
 if((Test-Path $key) -ne (Test-Path $pass)){throw 'Incomplete signing pair'}
}
if(!(Test-Path -LiteralPath $key)){
 $localPassword=[guid]::NewGuid().ToString('N')
 Set-Content ../pin.pass $localPassword -Encoding ascii
 RunBuildTool "$jdk\keytool.exe" -genkeypair -keystore ../pin.p12 -alias pinpoint "-storepass:file" ../pin.pass -keyalg RSA -keysize 3072 -validity 10000 -dname CN=Pinpoint
}
RunBuildTool "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" sign --ks $key --ks-pass "file:$pass" --v4-signing-enabled false --out $out ../aligned.apk
RunBuildTool "$jdk\java.exe" -jar "$bt\lib\apksigner.jar" verify --verbose $out
RunBuildTool "$bt\zipalign.exe" -c 4 $out
} finally { Pop-Location }
