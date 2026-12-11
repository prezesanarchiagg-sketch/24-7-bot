# 📺 Philips TV Remote for iPhone

Control your Philips TV from your iPhone: power, arrows/OK, volume, channels,
number pad, play/pause, colour buttons, Ambilight on/off, typing text, and
launching apps (Netflix, YouTube, …) on Android / Google TV models.

## How it works

```
iPhone (Safari / Home Screen app)  ──Wi-Fi──▶  bridge server  ──▶  Philips TV
                                                (this folder)
```

Philips TVs only accept commands over an encrypted, PIN-paired connection that
an iPhone web page can't open directly, so a tiny **bridge server** runs on any
computer that stays on at home (Windows PC, Mac, Linux, Raspberry Pi). It has
**no dependencies** — only [Node.js](https://nodejs.org) 16 or newer.

## Setup (5 minutes)

1. **Install Node.js** from https://nodejs.org (LTS version) on your computer.
2. **Download this folder** to that computer.
3. Open a terminal / Command Prompt in this folder and run:
   ```
   node server.js
   ```
   It prints an address like `http://192.168.1.20:8080`.
4. On your **iPhone** (same Wi-Fi), open that address in **Safari**.
5. Make sure the TV is **on**, then tap **🔎 Find my TV** (or type the TV's IP
   address from *TV Settings → Network → View network settings*) and tap
   **Connect**.
6. A **PIN appears on the TV** — type it into the iPhone and tap **Pair**.
   (Older non-Android Philips TVs connect without a PIN.)
7. In Safari tap **Share → Add to Home Screen**. Now it opens like a real app. 🎉

The pairing is saved in `config.json`, so you only do this once.

## Turning the TV **on** from the phone

Turning off always works. To turn on from standby:

* On the TV enable **Settings → Wireless & networks → Wired or Wi-Fi →
  Switch on with Wi-Fi (WoL)** (wording varies by model), and
* make sure the TV's MAC address is filled in under **Settings** in the app
  (it is usually detected automatically).

## Keep the bridge running

* **Windows:** create a shortcut to `node server.js` in the Startup folder
  (`Win+R` → `shell:startup`).
* **Mac / Linux / Raspberry Pi:** `npx pm2 start server.js --name tv-remote && npx pm2 save`.
* Give the TV (and the computer) a fixed IP in your router so addresses don't change.

## Which Philips TVs work?

| TV type | Works? |
|---|---|
| Philips **Android TV / Google TV** (2016+) | ✅ everything (PIN pairing) |
| Philips **Saphi / older smart TVs** (2011–2015, JointSPACE) | ✅ remote buttons & volume (no apps list) |
| Philips **Titan OS** (some 2023+ non-Android models) | ⚠️ depends on firmware — try it |
| Philips **Roku TV** | ❌ different system |

## Troubleshooting

* **"No Philips TV answered"** – TV must be on (not standby) and on the same network.
  Some models need *Settings → Network → "Remote control via app"/"Philips TV Remote app"* turned on.
* **"Pair again"** – after a TV factory reset, open Settings → Forget this TV, then connect again.
* **iPhone can't open the page** – check the computer's firewall allows port 8080, and use
  the computer's IP, not `localhost`. Change the port with `PORT=9000 node server.js`.

## Development

`npm test` runs an end-to-end test against a fake Philips TV (needs `openssl`).
