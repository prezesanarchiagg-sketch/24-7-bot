@echo off
cd /d "%~dp0"
echo Installing PyInstaller...
python -m pip install --upgrade pyinstaller || goto :fail
echo Building LooprSimulator.exe...
python -m PyInstaller --onefile --windowed --name LooprSimulator loopr_sim.py || goto :fail
echo.
echo Done! Your app is in the "dist" folder: dist\LooprSimulator.exe
pause
exit /b 0
:fail
echo Build failed. Make sure Python 3 is installed from python.org and try again.
pause
exit /b 1
