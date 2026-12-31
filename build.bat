@echo off
setlocal
cd /d "%~dp0"
if not exist "libs\journeymap-neoforge-1.21.1-6.0.9.jar" (
    echo Copy journeymap-neoforge-1.21.1-6.0.9.jar into libs first.
    exit /b 1
)
call gradle.bat --max-workers=4 checkDraft jar quill
exit /b %errorlevel%
