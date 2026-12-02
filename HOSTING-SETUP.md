# Free extra addresses for Scary Baboon

All of these are free and update by themselves every time the game updates. They all host the same website, so you set each one up only once.
They all use the **`gh-pages`** branch of the `24-7-bot` repository: it holds the finished website, and Claude updates it with every release.

> Saves are kept per website address. A player who switches address can bring their account over with **Locker → MOVE ACCOUNT**.
> Players on every address play in the same online lobby.

---

## 1. Cloudflare Pages → `scarybaboon.pages.dev`
1. Make a free account at https://dash.cloudflare.com/sign-up
2. **Workers & Pages → Create → Pages → Connect to Git** → connect GitHub → pick **24-7-bot**.
3. Settings:
   - **Project name:** `scarybaboon` (this becomes the address)
   - **Production branch:** `gh-pages`
   - **Framework preset:** None · **Build command:** *(empty)* · **Build output directory:** *(empty)*
4. **Save and Deploy**. Done: https://scarybaboon.pages.dev

## 2. Netlify → `scarybaboon.netlify.app`
1. Make a free account at https://app.netlify.com/signup (choose "Sign up with GitHub").
2. **Add new site → Import an existing project → GitHub** → pick **24-7-bot**.
3. **Branch to deploy:** `gh-pages`. Leave the build command and publish directory empty (the `netlify.toml` file sets them).
4. **Deploy**. Then **Site configuration → Change site name** → `scarybaboon`. Done: https://scarybaboon.netlify.app

## 3. Vercel → `scarybaboon.vercel.app`
1. Make a free account at https://vercel.com/signup (choose "Continue with GitHub").
2. **Add New → Project → Import** **24-7-bot**.
3. **Project name:** `scarybaboon`. **Framework preset:** Other. Leave the build settings empty.
4. **Deploy**. Then go to **Settings → Git → Production Branch**, set it to `gh-pages`, save, and press **Redeploy** once. Done: https://scarybaboon.vercel.app

## 4. itch.io → `yourname.itch.io/scarybaboon`
Follow **`web-portals/UPLOAD-GUIDE.md` → 1. itch.io**. Set the project URL to `scarybaboon`.
To get the address `scarybaboon.itch.io`, make the itch.io account with the username **scarybaboon**.
The page always loads the newest game, so you never need to upload again.

---

If a name is taken, use `scary-baboon` or `playscarybaboon` instead.
When an address works, tell Claude, and it will add it to the website, the Discord server and the game.
