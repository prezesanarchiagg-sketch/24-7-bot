# Rook — AI voice companion

An on-screen AI buddy you can talk to. Rook is an original character: a little hooded robot fox
who hangs out in the corner of your screen, answers in a terminal-style speech bubble, and talks back out loud.

![screenshot](screenshot.png)

## Features
- **Call mode**: press the green call button and just talk. Rook listens, thinks, and answers out loud.
- **Voice in**: browser speech recognition (Chrome or Edge).
- **Voice out**: your system's text-to-speech voices. Pick a voice, pitch and speed under ⚙.
- **Typing works too**: use the text box if you don't want to use the mic.
- **Live character**: Rook bobs, blinks and wags its tail, and its mouth moves while it talks. Drag it anywhere; double-click to poke it.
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
