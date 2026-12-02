@echo off
setlocal
set "TOOLS=%USERPROFILE%\Documents\ChatGPT\Web development\.tools"
set "JAVA_HOME=%TOOLS%\jdk\jdk-25.0.5+8"
set "ANDROID_HOME=%TOOLS%\android-sdk"
set "GRADLE_USER_HOME=%TOOLS%\gradle-cache"
set "JAVA_TOOL_OPTIONS=-Djavax.net.ssl.trustStoreType=Windows-ROOT -Djavax.net.ssl.trustStore=NONE"
set "ADB=%USERPROFILE%\Downloads\platform-tools-latest-windows\platform-tools\adb.exe"
set "SDKMANAGER=%ANDROID_HOME%\cmdline-tools\latest\bin\sdkmanager.bat"
set "GRADLE="
for /r "%GRADLE_USER_HOME%\wrapper\dists\gradle-9.8.2-bin" %%G in (gradle.bat) do if exist "%%G" set "GRADLE=%%G"
if not exist "%JAVA_HOME%\bin\java.exe" (
    echo Could not find the Java tools from the BackTalk build.
    exit /b 1
)
if not defined GRADLE (
    echo Could not find the Gradle tools from the BackTalk build.
    exit /b 1
)
if not exist "%ANDROID_HOME%\platforms\android-37.1\android.jar" (
    echo Installing Android SDK Platform 37.1.
    call "%SDKMANAGER%" --sdk_root="%ANDROID_HOME%" "platforms;android-37.1" "build-tools;36.0.0"
    if errorlevel 1 exit /b 1
)
echo Building Use By Date.
call "%GRADLE%" --console=plain -p "%~dp0." assembleDebug
if errorlevel 1 exit /b 1
set "APK=%~dp0app\build\outputs\apk\debug\app-debug.apk"
if not exist "%APK%" (
    echo Gradle finished, but the expected APK was not found.
    exit /b 1
)
echo APK ready at "%APK%".
if not exist "%ADB%" set "ADB=%ANDROID_HOME%\platform-tools\adb.exe"
echo Installing on the connected USB phone.
"%ADB%" -d install -r "%APK%"
if errorlevel 1 (
    echo The APK was built. Check that the phone is unlocked and USB debugging is authorised, then run this command again.
    exit /b 1
)
echo Installed. Open Use By Date from the phone's apps list.
