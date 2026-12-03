@echo off
setlocal EnableExtensions
chcp 65001 >nul
title Diagnostico de compilacao - MIA Hybrid
color 0B
set "ROOT=%~dp0"
echo ============================================================
echo      DIAGNOSTICO DO PROJETO MIA HYBRID - SEM ADB
 echo ============================================================
echo Este arquivo NAO procura dispositivos, celulares ou emuladores.
echo Ele verifica apenas as ferramentas do computador para compilar o APK.
echo.
where java 2>nul
if errorlevel 1 echo JDK: nao encontrado no PATH.
java -version 2>&1
where gradle 2>nul
if errorlevel 1 echo Gradle global: nao encontrado. O construtor prepara Gradle 8.13.
if defined ANDROID_SDK_ROOT echo ANDROID_SDK_ROOT=%ANDROID_SDK_ROOT%
if defined ANDROID_HOME echo ANDROID_HOME=%ANDROID_HOME%
if not defined ANDROID_SDK_ROOT if not defined ANDROID_HOME echo Android SDK: variavel nao configurada. O construtor instala as ferramentas necessarias.
echo.
echo Arquivos do projeto:
if exist "%ROOT%app\build.gradle.kts" (echo [OK] app\build.gradle.kts) else (echo [FALTA] app\build.gradle.kts)
if exist "%ROOT%app\src\main\AndroidManifest.xml" (echo [OK] AndroidManifest.xml) else (echo [FALTA] AndroidManifest.xml)
if exist "%ROOT%app\src\main\java\com\mia\hybrid\MainActivity.kt" (echo [OK] MainActivity.kt) else (echo [FALTA] MainActivity.kt)
echo.
echo Para compilar, execute GERAR_APK_UNICO_MIA_0.6.bat.
echo Nao e necessario conectar nem abrir dispositivo Android.
echo.
pause
