# Rook — AI voice companion

An on-screen AI buddy you can talk to. Rook is an original character: a shaded orange tabby cat
who walks around your screen on its own, answers in a terminal-style speech bubble, and talks back out loud.

![screenshot](screenshot.png)

## Features
- **Call mode**: press the green call button and just talk. Rook listens, thinks, and answers out loud.
- **Voice in**: browser speech recognition (Chrome or Edge).
- **Voice out**: your system's text-to-speech voices. Pick a voice, pitch and speed under ⚙.
- **Typing works too**: use the text box if you don't want to use the mic.
- **Live cat**: Rook wanders around the screen, faces the way it walks, breathes, blinks and swishes its tail. It stops to listen and talk, and naps (Zzz) if you ignore it for a while. Drag it anywhere; double-click to poke it.
- **Esc** stops Rook talking.

## Run it
```bash
cd companion
npm install
export ANTHROPIC_API_KEY=sk-ant-...   # your key from console.anthropic.com
npm start
```
Open http://localhost:3000 in Chrome or Edge and allow the microphone.

Your API key stays on the server and is never sent to the browser.
To change Rook's personality, edit `SYSTEM` in `server.js`.
