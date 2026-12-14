param([Parameter(Mandatory=$true)] [string]$ImageA,
      [Parameter(Mandatory=$true)] [string]$ImageB,
      [string]$Jdk=$env:JAVA_HOME)
$ErrorActionPreference='Stop'
$src=Join-Path $PSScriptRoot 'app/src/main/java/cn/qike/dou'
$out=Join-Path $PSScriptRoot 'build/tests'
New-Item -ItemType Directory -Force $out | Out-Null
$tests=(Get-ChildItem "$PSScriptRoot/tests" -Filter '*.java').FullName
$tests += "$PSScriptRoot/tests/android/content/SharedPreferences.java", "$src/Options.java"
& "$Jdk/bin/javac.exe" -encoding UTF-8 -d $out "$src/DotReader.java" "$src/NameReader.java" "$src/Cooldown.java" "$src/SideLock.java" "$src/RoundReader.java" "$src/FrameHealth.java" "$src/RecognitionNotice.java" $tests
if ($LASTEXITCODE) { throw 'Tests did not compile' }
foreach($t in 'PrecisionTest','DotTest','DotOffsetTest','ZeroTest','NameTest','NameOffsetTest','CooldownTest','SideTest','FrameTest','NoticeTest','ObstructionTest','ReplayTest'){
  & "$Jdk/bin/java.exe" -cp $out "cn.qike.dou.$t" $ImageA $ImageB
  if($LASTEXITCODE){throw "$t failed"}
}
