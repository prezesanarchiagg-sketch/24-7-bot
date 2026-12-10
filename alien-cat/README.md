# Glim, the alien cat

A desktop AI buddy that lives on your computer: a glowing green alien cat you can talk to.

- **Chat and help** with anything: questions, writing, plans, homework, code. It can search the web.
- **Screenshot analysis**: paste, drop or attach an image, or click the monitor button to snap your screen.
- **3D models**: ask for one ("make a low-poly fox") and it appears in the built-in 3D viewer. It is saved as
  `.glb` (Blender, game engines, 3D viewers) and `.stl` (3D printing) in `Documents/Alien Cat Models`.
- **Computer control**: with the switch on, it can see your screen and use your mouse and keyboard to
  open apps, click, type, scroll and manage windows. By default it asks before every action.
- **On-screen display**: it can pop note cards over all your windows and draw glowing boxes to point at things.
- **Voice**: it reads its replies out loud in a high, cheeky kitten voice, with a little "mrrp" first.
  Mute it with the speaker button.

It runs on Claude (`claude-opus-5-5`) through the Anthropic API.

## Setup

1. Install [Node.js](https://nodejs.org) 20 or newer.
2. In this folder:
   ```bash
   npm install
   npm start
   ```
3. Sign in to Anthropic. Either run `ant auth login` before `npm start`, or open **Settings** (the gear icon)
   and paste an API key from [console.anthropic.com](https://console.anthropic.com).
   The key is stored encrypted on your computer. API usage is billed to that account.

### Permissions

- **macOS**: in System Settings → Privacy & Security, allow the app (or your terminal, when using
  `npm start`) under **Screen Recording** and **Accessibility**, then restart it.
- **Linux**: needs X11 and `libxtst` (`sudo apt install libxtst6`). Wayland sessions block screen
  capture and input control.
- **Windows**: nothing extra.

## Staying in control

- Every mouse or keyboard action shows an **Allow / Allow all for this task / Deny** prompt, unless you
  turn on "act without asking" in Settings.
- Press **Ctrl+Shift+X** (⌘⇧X on Mac) any time to stop it immediately.
- While it works, the chat window gets out of the way and a little cat in the corner shows what it is doing.
- It is told never to type passwords or payment details, buy or send things, or delete files unless you ask.
  Still, watch it when it drives, as you would a new helper.

## Files

| File | What it does |
| --- | --- |
| `src/main.js` | Windows, the on-screen overlay, approval prompts, settings, saving models |
| `src/agent.js` | The cat's personality and the Claude conversation with its tools |
| `src/computer.js` | Screenshots and mouse/keyboard control |
| `src/renderer/` | The chat window, the voice and the 3D viewer |
| `src/overlay/overlay.html` | Cards and highlights drawn over your screen |
