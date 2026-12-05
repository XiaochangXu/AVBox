@echo off
cd /d "%~dp0"
where java >nul 2>nul
if errorlevel 1 (
  echo [AVBox] java not found in PATH. JDK 21 is required.
  pause
  exit /b 1
)
java -XX:ErrorFile=%~dp0hs_err_%%p.log -Dfile.encoding=UTF-8 -Dsun.jnu.encoding=UTF-8 -cp "libs/*" com.github.avbox.desktop.MainKt
pause
