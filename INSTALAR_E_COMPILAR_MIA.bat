@echo off
setlocal
chcp 65001 >nul
title MIA Local 0.9.2 - Compilar e instalar via USB
color 0B
echo ============================================================
echo       MIA LOCAL 0.9.2 - COMPILAR E INSTALAR
echo ============================================================
echo Conecte o celular, ative Depuracao USB e aceite a autorizacao RSA.
echo O APK sera compilado primeiro e instalado automaticamente se o ADB
echo encontrar exatamente um aparelho autorizado.
echo.
powershell.exe -NoLogo -NoProfile -ExecutionPolicy Bypass -File "%~dp0MIA-AutoBuild-Install.ps1"
set "RESULT=%ERRORLEVEL%"
echo.
if not "%RESULT%"=="0" (
  echo O processo terminou com erro. Consulte a mensagem e o log.
) else (
  echo Processo finalizado. Confira a confirmacao de instalacao acima.
)
echo.
pause
exit /b %RESULT%
