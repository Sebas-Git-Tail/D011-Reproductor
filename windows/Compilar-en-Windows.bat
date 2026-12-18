@echo off
rem Compila D011 (C++ con Qt 6) y arma la carpeta lista para usar, la portable (.zip) y el instalador.
rem Uso: Compilar-en-Windows.bat CARPETA_QT CARPETA_MINGW CARPETA_CMAKE CARPETA_NINJA SALIDA [ISCC]
rem   CARPETA_QT      Qt para MinGW (la que tiene bin\windeployqt.exe)
rem   CARPETA_MINGW   MinGW (la que tiene bin\g++.exe)
rem   CARPETA_CMAKE   CMake (la que tiene bin\cmake.exe)
rem   CARPETA_NINJA   la que tiene ninja.exe
rem   SALIDA          donde se crean la carpeta D011, D011-portable-<version>.zip y el instalador
rem   ISCC            (opcional) ISCC.exe de Inno Setup 6: arma tambien D011-Setup-<version>.exe
rem TagLib se compila junto con D011. Sin internet, dejar taglib-2.3.2.tar.gz en esta carpeta (windows\).
setlocal
set "QT=%~1"
set "MINGW=%~2"
set "CM=%~3"
set "NINJA=%~4"
set "SALIDA_RAIZ=%~5"
set "SALIDA=%~5\D011"
set "ISCC=%~6"
set "FUENTES=%~dp0.."
set "BUILD=%TEMP%\D011-build"
set "PATH=%MINGW%\bin;%CM%\bin;%NINJA%;%QT%\bin;%PATH%"

cmake -B "%BUILD%" -S "%FUENTES%" -G Ninja -DCMAKE_BUILD_TYPE=Release -DCMAKE_PREFIX_PATH="%QT%" -DBUILD_TESTING=OFF || exit /b 1
cmake --build "%BUILD%" || exit /b 1

if exist "%SALIDA%" rmdir /s /q "%SALIDA%"
mkdir "%SALIDA%" || exit /b 1
copy /y "%BUILD%\D011.exe" "%SALIDA%\" >nul || exit /b 1
windeployqt --release --no-translations --no-system-d3d-compiler --no-opengl-sw "%SALIDA%\D011.exe" || exit /b 1
rem La interfaz y las imagenes tambien van afuera, para poder cambiarlas sin compilar
robocopy "%FUENTES%\interfaz" "%SALIDA%\interfaz" *.ui estilo.qss LEEME.md /NFL /NDL /NJH /NJS /NP >nul
robocopy "%FUENTES%\imagenes" "%SALIDA%\imagenes" portada.jpg icono.png fondo.jpg /NFL /NDL /NJH /NJS /NP >nul
copy /y "%~dp0LEEME.txt" "%SALIDA%\" >nul || exit /b 1

rem La version sale del project(D011 VERSION x.y.z) de CMakeLists.txt
for /f "tokens=3" %%v in ('findstr /r /c:"^project(D011 VERSION" "%FUENTES%\CMakeLists.txt"') do set "VERSION=%%v"
set "ZIP=%SALIDA_RAIZ%\D011-portable-%VERSION%.zip"
if exist "%ZIP%" del /q "%ZIP%"
powershell -NoProfile -Command "Compress-Archive -Path '%SALIDA%' -DestinationPath '%ZIP%'" || exit /b 1
echo PORTABLE: %ZIP%
if not "%ISCC%"=="" (
    "%ISCC%" /Q /DVersion=%VERSION% /DCarpeta="%SALIDA%" /DSalida="%SALIDA_RAIZ%" "%~dp0d011.iss" || exit /b 1
    echo INSTALADOR: %SALIDA_RAIZ%\D011-Setup-%VERSION%.exe
)
echo.
echo LISTO: %SALIDA%
