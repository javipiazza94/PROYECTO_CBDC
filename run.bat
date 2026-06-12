@echo off
REM ============================================
REM  CBDC - Script de compilacion y arranque
REM ============================================

set "JAVA_HOME=C:\Program Files\Java\jdk-17"
set "PATH=%JAVA_HOME%\bin;%PATH%"

set "BASE=%~dp0"
set "SRC=%BASE%src\main\java"
set "LIB=%BASE%lib"
set "OUT=%BASE%build\classes"
set "RES=%BASE%src\main\resources"

echo [CBDC] Compilando...
if not exist "%OUT%" mkdir "%OUT%"

REM Copiar recursos
xcopy /E /Y /Q "%RES%\*" "%OUT%\" >nul 2>&1

REM Compilar todos los .java
dir /s /b "%SRC%\*.java" > "%TEMP%\cbdc_src.txt"
javac -encoding UTF-8 -source 17 -target 17 -cp "%LIB%\sqlite-jdbc-3.45.1.0.jar;%LIB%\flatlaf-3.4.jar;%LIB%\gson-2.10.1.jar" -d "%OUT%" @"%TEMP%\cbdc_src.txt"
set COMPILE_RESULT=%ERRORLEVEL%
del "%TEMP%\cbdc_src.txt" >nul 2>&1

if %COMPILE_RESULT% neq 0 (
    echo [CBDC] Error de compilacion!
    pause
    exit /b 1
)

echo [CBDC] Compilacion exitosa!
echo.

if "%1"=="servidor" goto servidor
if "%1"=="cliente" goto cliente

echo Uso: run.bat [servidor ^| cliente]
echo.
echo  servidor  - Arranca el panel de control del BCE
echo  cliente   - Arranca un cliente bancario
echo.
pause
exit /b 0

:servidor
echo [CBDC] Arrancando Servidor BCE...
java -cp "%OUT%;%LIB%\sqlite-jdbc-3.45.1.0.jar;%LIB%\flatlaf-3.4.jar;%LIB%\gson-2.10.1.jar" cbdc.server.ServidorCBDC
exit /b 0

:cliente
echo [CBDC] Arrancando Cliente CBDC...
java -cp "%OUT%;%LIB%\sqlite-jdbc-3.45.1.0.jar;%LIB%\flatlaf-3.4.jar;%LIB%\gson-2.10.1.jar" cbdc.client.ClienteCBDC
exit /b 0
