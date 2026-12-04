param([Parameter(Mandatory=$true)][string]$JavaHome,[Parameter(Mandatory=$true)][string]$KotlinLib)
$ErrorActionPreference = 'Stop'
& "$PSScriptRoot/Run reference checks 3 December 2026.ps1" -JavaHome $JavaHome -KotlinLib $KotlinLib
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
$src = Join-Path (Split-Path $PSScriptRoot -Parent) 'app/src/main/java/au/com/usedbydate'
$results = Join-Path $PSScriptRoot 'results'
$java = Join-Path $JavaHome 'bin/java.exe'
$stdlib = (Get-ChildItem $KotlinLib -Filter 'kotlin-stdlib-*.jar' | Select-Object -First 1).FullName
$compiler = Join-Path $KotlinLib '*'
$stubs = Get-ChildItem "$PSScriptRoot/Speech stubs" -Filter '*.kt' | Where-Object Name -ne 'SpeechChecks.kt' | ForEach-Object FullName
& $java -cp $compiler org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath $stdlib -d "$results/priority.jar" "$src/SpokenFeedback.kt" @stubs "$PSScriptRoot/Speech priority checks 4 December 2026.kt"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $java -cp "$results/priority.jar;$stdlib" au.com.usedbydate.Speech_priority_checks_4_December_2026Kt
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $java -cp $compiler org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -classpath $stdlib -d "$results/diagnostic.jar" "$src/DateTextParser.kt" "$src/PartialReadingDiagnostics.kt" "$PSScriptRoot/Diagnostic checks 4 December 2026.kt"
if ($LASTEXITCODE -ne 0) { exit $LASTEXITCODE }
& $java -cp "$results/diagnostic.jar;$stdlib" au.com.usedbydate.Diagnostic_checks_4_December_2026Kt
exit $LASTEXITCODE
