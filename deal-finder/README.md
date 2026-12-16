# 🔎 Deal Finder

![Deal Finder app](docs/screenshot.png)

Finds the **cheapest offer** for a product across the web, **hunts coupon/promo codes** for the shops it finds,
and **scores every shop for scam risk** before recommending it. No dependencies – just Node.js 18+.

## 🖥️ The app (GUI)

1. Install **Node.js** from https://nodejs.org (once).
2. Double-click the launcher for your system:
   - Windows: **`Start Deal Finder (Windows).bat`**
   - Mac: **`Start Deal Finder (Mac).command`** (first time: right-click → Open)
   - Linux: `./start-linux.sh`
3. The app opens in your browser at http://localhost:3777. Keep the small black window open while you use it.
4. Click **⚙ Settings** to paste your free API key. Until then it runs on demo data.

Or from a terminal: `npm start`. The app only runs on your computer (127.0.0.1) and keys are stored in `deal-finder/.env`.

## Command line

```bash
cd deal-finder
npm run demo                                   # try it with sample data, no keys needed
node index.js "sony wh-1000xm5" --max 350 --new
node index.js "rtx 4070" --country pl --json  # machine-readable output
```

## How it works

1. **Search** – Google Shopping (via [SerpApi](https://serpapi.com), thousands of stores) and the eBay Browse API.
2. **Clean up** – drops irrelevant listings, accessories ("case for…") and "box only" tricks, then sorts by price + shipping.
3. **Scam check** (cheapest 8 offers) – 0‑100 trust score from:
   - known trusted retailer / marketplace list (plus seller feedback on eBay)
   - price far below the market median ("too good to be true")
   - domain age via RDAP (fake shops are usually weeks old)
   - valid HTTPS certificate, redirects to other domains
   - risky TLDs (.shop, .top, .xyz…), brand look‑alike domains (`nike-outlet-sale.shop`), keyword‑stuffed names
   - page red flags: Western Union / gift card / crypto‑only payment, "90% off", missing contact/returns/privacy pages
   - Google Safe Browsing blocklist (optional key)
   - scam reports in Google results (with SerpApi key)
   Verdicts: `SAFE` ≥75, `CAUTION` ≥50, `RISKY` ≥25, else `LIKELY SCAM`.
4. **Coupons** – scans the shop's homepage banner and Google results for "<shop> promo code" and extracts codes
   + discounts (%, fixed, free shipping). Codes seen in more places get higher confidence.
5. **Best deal** – cheapest offer (after the best coupon) whose trust ≥ `--min-trust` (default 50).

## Options

| flag | meaning |
|---|---|
| `--max N` | max total price |
| `--new` | new items only |
| `--country us` | Google Shopping country (`pl`, `de`, `uk`…) |
| `--top 8` | how many of the cheapest offers to deep‑check |
| `--min-trust 50` | safety threshold for the recommendation |
| `--offline` | skip network checks (domain age, TLS, coupons) |
| `--no-coupons` | skip coupon hunting |
| `--json` | JSON output |
| `--demo` | sample data, no API keys |

## API keys

Copy `.env.example` to `.env`:

- `SERPAPI_KEY` – free plan at serpapi.com (100 searches/month). Powers shopping search, coupons and scam‑report search.
- `EBAY_CLIENT_ID` / `EBAY_CLIENT_SECRET` – free at developer.ebay.com (production keyset).
- `GOOGLE_SAFE_BROWSING_KEY` – optional, Google Cloud console → Safe Browsing API.

## Limits – read this

- Coupon codes come from public sources; they **can't be verified without going to checkout**, so the
  "with code" price is an estimate.
- The scam score is a heuristic, **not a guarantee**. Always pay by card or PayPal (buyer protection),
  never by bank transfer, crypto or gift cards.

## Tests

```bash
npm test
```
