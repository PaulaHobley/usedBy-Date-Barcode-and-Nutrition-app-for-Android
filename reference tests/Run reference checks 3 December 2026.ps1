param([Parameter(Mandatory=$true)][string]$JavaHome,[Parameter(Mandatory=$true)][string]$KotlinLib)
$ErrorActionPreference = 'Stop'
$projectRoot = Split-Path $PSScriptRoot -Parent
$mainSource = Join-Path $projectRoot 'app/src/main/java/au/com/usedbydate'
$results = Join-Path $PSScriptRoot 'results'
New-Item -ItemType Directory -Force $results | Out-Null
$java = Join-Path $JavaHome 'bin/java.exe'
$stdlib = (Get-ChildItem $KotlinLib -Filter 'kotlin-stdlib-*.jar' | Select-Object -First 1).FullName
$compilerPath = Join-Path $KotlinLib '*'
$jar = Join-Path $results 'corpus checks.jar'
& $java -cp $compilerPath org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath $stdlib -d $jar "$mainSource/DateTextParser.kt" "$mainSource/DateScanTracker.kt" "$mainSource/CameraGuidance.kt" "$mainSource/AutoDateZoom.kt" "$PSScriptRoot/Corpus checks 3 December 2026.kt"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $java -cp "$jar;$stdlib" au.com.usedbydate.Corpus_checks_3_December_2026Kt | Tee-Object -FilePath "$results/Parser results.txt"
$parserExit = $LASTEXITCODE
$stubs = Get-ChildItem "$PSScriptRoot/Speech stubs" -Filter '*.kt' | ForEach-Object { $_.FullName }
$speechJar = Join-Path $results 'speech checks.jar'
& $java -cp $compilerPath org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath $stdlib -d $speechJar "$mainSource/SpokenFeedback.kt" @stubs
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $java -cp "$speechJar;$stdlib" au.com.usedbydate.SpeechChecksKt | Tee-Object -FilePath "$results/Speech results.txt"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
exit $parserExit
