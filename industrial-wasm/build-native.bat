@echo off
setlocal
call "%ProgramFiles(x86)%\Microsoft Visual Studio\2019\BuildTools\VC\Auxiliary\Build\vcvars64.bat" >nul
if errorlevel 1 exit /b 1
pushd "%~dp0..\build\industrial-wasm"
set "ZIG_GLOBAL_CACHE_DIR=%CD%\..\zig-cache"
set "ZIG_LOCAL_CACHE_DIR=%CD%\..\zig-cache"
python ..\..\industrial-wasm\native\prepare-snapshot.py ..\wasm3\source\m3_snapshot.c snapshot-worker.c
if errorlevel 1 exit /b 1
set "sources=snapshot-worker.c"
for %%f in (..\wasm3\source\m3_*.c) do call :add "%%f"
cl /nologo /std:c11 /O2 /Dd_m3ContinuationMaxFrames=2048 /D_CRT_SECURE_NO_WARNINGS /I..\wasm3\source ..\..\industrial-wasm\native\worker.c %sources% /Fe:industrial-worker.exe /link /STACK:16777216
exit /b %errorlevel%
:add
set "filename=%~n1"
if /i "%filename%"=="m3_snapshot" exit /b 0
if /i "%filename:~0,7%"=="m3_api_" exit /b 0
set sources=%sources% %1
exit /b 0




