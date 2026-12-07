# Loopr Boost Simulator

A desktop app for the made-up **Loopr** short-video app. Search fake Loopr users,
open one, pick their whole account or a single video, set a comment message and
press **Start farming** to watch simulated views, likes, comments and followers
roll in.

Everything is invented and stays in memory on your computer. The app does not
connect to the internet, to Loopr, or to any real platform.

## Run it

**Windows:** install Python 3 from python.org (tick "Add python.exe to PATH"),
then double-click `Start Loopr Simulator.bat`.

**Mac / Linux:** `python3 loopr_sim.py`
(on Linux you may need `sudo apt install python3-tk` first).

## Make a Windows .exe

Double-click `build_exe.bat`. When it finishes, the app is at
`dist\LooprSimulator.exe` and runs without opening a console window.

## Shortcuts

- `Ctrl+F`: jump to search
- `Space`: start or pause
- `Esc`: stop
