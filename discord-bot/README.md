# Gorilla Hunt Discord bot

One run of `sync.mjs` sets up the server and then exits. It runs on GitHub (the "Discord sync" workflow) every time `docs/updates.json` changes, so you don't need to keep a computer on.

What it does:
- Creates the INFO, GORILLA HUNT, MEDIA and VOICE categories with their channels. It only creates what is missing, and it never deletes anything.
- Creates the 🎥 Media, 🪙 Token Holder and 🦍 Player roles.
- Posts and pins the welcome and rules messages, and edits them later instead of posting copies.
- Posts every entry of `docs/updates.json` to #update-log once, and the newest one to #announcements.
- Creates the Christmas Update event for December 1 and posts it in #events.
- Sets the server icon if the server has none, and makes #welcome the system channel.
- (verify.mjs) Sends every member one welcome DM with the game link, how to verify and the TikTok rewards, with `docs/banners/welcome.jpg`. Turn on **Server Members Intent** (Developer Portal → Bot) so it can see every member.
- (verify.mjs) Sends every new post in #📣-announcements (new updates included) to every member by DM.

## Setup (5 minutes, once)
1. Go to https://discord.com/developers/applications and click **New Application**. Name it "Gorilla Hunt".
2. Open **Bot** on the left, click **Reset Token**, then copy the token. Keep it secret.
3. On GitHub, open the repository's **Settings → Secrets and variables → Actions → New repository secret**. Name it `DISCORD_TOKEN` and paste the token.
4. Back on Discord, open **General Information** and copy the **Application ID**. Open this link with your ID in it, pick your server and click **Authorize**:
   `https://discord.com/oauth2/authorize?client_id=YOUR_APPLICATION_ID&scope=bot&permissions=17601044671536`
5. On GitHub, open **Actions → Discord sync → Run workflow**. Or just push any change to `docs/updates.json`.

To post a new update, add an entry to `docs/updates.json` and push it.

## Moderation and levels (verify.mjs, always running)
- **AI admin:** in #🛡-staff-chat, staff @mention the bot with a request in any language, like `@bot mute @someone 1 hour for spam`. It can mute, unmute, ban, unban, kick, warn, clear messages, set slowmode, lock or unlock a channel and post a message. Staff can't be punished this way. Everything goes to #🛡-mod-log. Banning needs the **Ban Members** permission on the bot's role.
- **Appeals:** muted or banned people get a DM. Their reply goes to #🛡-admin-approvals; ✅ unmutes or unbans them (and sends the invite link), ❌ denies it.
- **New bots** are timed out and posted in #🛡-admin-approvals: ✅ keeps them, ❌ kicks them.
- **#📈-levels:** XP and coins for chatting, with buttons to see your level, the top 10, and send coins to the game as gold.

## Game accounts (Firebase)
- The game's login screen (email + password, Google, or guest) turns on when `FIREBASE_CONFIG` in `mustard-halls/game.html` is filled in.
- With the GitHub secret `FIREBASE_SERVICE_ACCOUNT`, the bot posts the account list, new sign-ups and logins in **#🔒-accounts**, which only the server owner can open. (Anyone with the Administrator permission can still see every channel; that's how Discord works.)
- Passwords and email codes are never stored or shown anywhere: Firebase handles them.
