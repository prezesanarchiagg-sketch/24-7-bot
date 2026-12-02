# Connect scarybaboon.net to the game website

The website is hosted free on GitHub Pages. A custom domain only costs the yearly domain price (about $10–15 a year for a `.net`).

## 1. Buy the domain
Buy `scarybaboon.net` at a registrar such as Cloudflare, Porkbun or Namecheap. Search for it first to check that it's free.

## 2. Add these DNS records at the registrar
| Type  | Name / Host | Value |
|-------|-------------|-------|
| A     | @           | 185.199.108.153 |
| A     | @           | 185.199.109.153 |
| A     | @           | 185.199.110.153 |
| A     | @           | 185.199.111.153 |
| CNAME | www         | prezesanarchiagg-sketch.github.io |

(If you use Cloudflare, set these records to **DNS only** (grey cloud) until step 4 is done.)

## 3. Tell Claude "the domain is bought"
Claude then adds the `CNAME` file to the website and changes every link (game, Discord bot, update log) to `https://scarybaboon.net/`.
Don't add the CNAME file before the DNS records exist, or the website stops loading until they do.

## 4. Turn on HTTPS
GitHub → the repository → **Settings → Pages** → Custom domain: `scarybaboon.net` → Save. When the check turns green, tick **Enforce HTTPS**. This can take up to an hour.

Old links (`prezesanarchiagg-sketch.github.io/24-7-bot/...`) keep working: GitHub redirects them to the new domain.
