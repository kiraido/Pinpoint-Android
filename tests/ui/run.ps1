param([string]$maven='mvn.cmd',[string]$jdk="$env:JAVA_HOME\bin",[string]$cache)
$ErrorActionPreference='Stop'
$project=(Resolve-Path "$PSScriptRoot\..\..").Path
if(!(Test-Path "$project\classes.jar") -or !(Test-Path "$project\base.apk")){
    throw 'Run src/build.ps1 first.'
}
$dir=Join-Path $project 'test\ui'
New-Item -Force -ItemType Directory "$dir\libs","$dir\out\com\android\tools","$dir\snapshots" | Out-Null
Push-Location $dir
try {
    $common=@('-B','-ntp','-f',"$PSScriptRoot\pom.xml","-DoutputDirectory=$dir\libs")
    if($cache){$common+="-Dmaven.repo.local=$cache"}
    & $maven @common org.apache.maven.plugins:maven-dependency-plugin:3.7.1:copy-dependencies
    if($LASTEXITCODE){throw 'Failed to resolve test dependencies'}
    & $maven @common org.apache.maven.plugins:maven-dependency-plugin:3.7.1:copy '-Dartifact=org.robolectric:android-all:8.0.0_r4-robolectric-r1'
    if($LASTEXITCODE){throw 'Android 8 test library unavailable'}
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    foreach($file in Get-ChildItem .\libs\*.aar){
        $zip=[IO.Compression.ZipFile]::OpenRead($file.FullName)
        try {
            [IO.Compression.ZipFileExtensions]::ExtractToFile($zip.GetEntry('classes.jar'),($file.FullName+'.jar'),$true)
        } finally {$zip.Dispose()}
    }
    $projectPath=$project.Replace('\','/')
    $config=@"
android_resource_apk=$projectPath/base.apk
android_merged_manifest=$projectPath/src/AndroidManifest.xml
android_merged_resources=$projectPath/src/res
android_custom_package=cn.local.pinpoint
android_merged_assets=$projectPath/src/assets
"@
    # java.util.Properties uses ISO-8859-1 for its InputStream overload.
    ($config -replace '[^\x00-\x7f]',{'\u{0:x4}' -f [int][char]$_.Value}) |
        Set-Content .\out\com\android\tools\test_config.properties -Encoding ascii
    $cp="$project\classes.jar;libs\*"
    & "$jdk\javac.exe" -encoding UTF-8 -cp $cp -d out "$PSScriptRoot\ScreenTest.java"
    if($LASTEXITCODE){throw 'UI test compilation failed'}
    & "$jdk\java.exe" '-Drobolectric.offline=true' '-Drobolectric.usePreinstrumentedJars=false' '-Drobolectric.dependency.dir=libs' -cp "out;$cp" org.junit.runner.JUnitCore cn.local.pinpoint.ScreenTest
    if($LASTEXITCODE){throw 'UI test failure'}
} finally {Pop-Location}
