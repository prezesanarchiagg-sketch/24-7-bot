# 📱 TV Remote — iPhone app for Philips TVs

A native iPhone app (SwiftUI) that controls a **Philips Android TV** directly over
Wi-Fi. You don't need a computer once the app is installed. The layout copies the
Philips remote: power, Ambilight, Netflix / Rakuten TV / YouTube shortcuts,
quick menu, source, OK pad, back/home, media keys, colour keys, volume, TV,
mute, channels and the number pad. There's also an **Apps** tab listing every app
on the TV, and typing for search boxes.

## Install it on your iPhone

Apple only lets apps onto an iPhone through the App Store or by signing them
with your own Apple ID. Pick one way:

### Option A — you have a Mac (easiest)
1. Install **Xcode** from the Mac App Store.
2. Open `ios-app/PhilipsRemote.xcodeproj`.
3. Click the **PhilipsRemote** project → **Signing & Capabilities** → **Team** →
   *Add an Account…* and sign in with your normal Apple ID. If Xcode says
   the bundle identifier is taken, change it to something unique like
   `com.yourname.tvremote`.
4. Plug in your iPhone, select it at the top of Xcode, and press ▶ **Run**.
5. On the iPhone: **Settings → General → VPN & Device Management** → trust your
   Apple ID. Also turn on **Settings → Privacy & Security → Developer Mode** if asked.

### Option B — Windows PC (no Mac)
1. Download **TVRemote.ipa**: on GitHub open the repo → **Actions** →
   *Build iPhone app* → the latest run → **Artifacts → TVRemote-ipa** (unzip it).
2. Install **Sideloadly** (sideloadly.io) on the PC, plug in the iPhone, drag the
   `.ipa` in, sign in with your Apple ID, and press **Start**.
3. On the iPhone, trust your Apple ID in **Settings → General → VPN & Device
   Management**, and enable **Developer Mode** if asked.

> With a free Apple ID, the app has to be re-installed every **7 days**. A paid Apple
> Developer account ($99/year) lasts a year and allows TestFlight.

## First start
1. Turn the TV **on**. Make sure the iPhone is on the same Wi-Fi.
2. In the app, open **Settings → Find my TV** and tap **Allow** when iPhone asks
   about *Local Network*.
3. Tap your TV. A **PIN appears on the TV**. Type it in and tap **Pair**. That's it.

**Turning the TV on from the app:** on the TV enable *Settings → Wireless &
networks → Wired or Wi-Fi → Switch on with Wi-Fi (WoL)*.

## Notes
* If "Find my TV" finds nothing, type the TV's IP address (TV: Settings →
  Wireless & networks → Wired or Wi-Fi → View network settings), and check
  iPhone **Settings → TV Remote → Local Network** is on.
* The Google Assistant button can't be triggered over the network, so the app
  has a **Type** button for search boxes instead.
* Project uses Xcode 16+ (iOS 16 or newer on the phone).
