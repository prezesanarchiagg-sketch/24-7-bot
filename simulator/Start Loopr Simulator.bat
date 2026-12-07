@echo off
cd /d "%~dp0"
where pythonw >nul 2>nul && (start "" pythonw loopr_sim.py) || (python loopr_sim.py)
