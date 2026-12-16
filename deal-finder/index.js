#!/usr/bin/env node
"use strict";
// Usage: node deal-finder "sony wh-1000xm5" [--max 300] [--new] [--country us] [--top 8]
//                         [--min-trust 50] [--offline] [--no-coupons] [--json] [--demo]
const fs = require("fs");
const path = require("path");
const { findDeals } = require("./src/finder");

// Load deal-finder/.env if present (KEY=value lines) – no dependency needed.
const envFile = path.join(__dirname, ".env");
if (fs.existsSync(envFile)) {
  for (const line of fs.readFileSync(envFile, "utf8").split(/\r?\n/)) {
    const m = /^\s*([A-Z0-9_]+)\s*=\s*(.*?)\s*$/.exec(line);
    if (m && !process.env[m[1]]) process.env[m[1]] = m[2].replace(/^["']|["']$/g, "");
  }
}

function parseArgs(argv) {
  const o = { _: [] };
  for (let i = 0; i < argv.length; i++) {
    const a = argv[i];
    const next = () => argv[++i];
    if (a === "--max") o.maxPrice = parseFloat(next());
    else if (a === "--new") o.newOnly = true;
    else if (a === "--country") o.country = next();
    else if (a === "--top") o.top = parseInt(next(), 10);
    else if (a === "--min-trust") o.minTrust = parseInt(next(), 10);
    else if (a === "--offline") o.offline = true;
    else if (a === "--no-coupons") o.coupons = false;
    else if (a === "--json") o.json = true;
    else if (a === "--demo") o.demo = true;
    else if (a === "-h" || a === "--help") o.help = true;
    else o._.push(a);
  }
  return o;
}

const C = process.stdout.isTTY ? { g: "\x1b[32m", y: "\x1b[33m", r: "\x1b[31m", b: "\x1b[1m", d: "\x1b[2m", x: "\x1b[0m" } : { g: "", y: "", r: "", b: "", d: "", x: "" };
const color = (v) => (v === "SAFE" ? C.g : v === "CAUTION" ? C.y : C.r);
const money = (n, cur = "") => (n == null ? "?" : `${cur || ""}${n.toFixed(2)}`);

function print(res) {
  console.log(`\n${C.b}Results for "${res.query}"${C.x}  ${C.d}(${res.totalFound || 0} offers, market median ${money(res.medianPrice)})${C.x}\n`);
  res.offers.forEach((o, i) => {
    const s = o.safety;
    console.log(`${C.b}${i + 1}. ${money(o.total, o.currency)}${C.x}  ${o.store}  ${color(s.verdict)}[${s.verdict} ${s.trust}/100]${C.x}`);
    console.log(`   ${o.title}`);
    console.log(`   price ${money(o.price)} + shipping ${o.shipping == null ? "?" : money(o.shipping)}  ·  ${o.condition}  ·  ${o.provider}`);
    if (o.withCoupon != null) console.log(`   ${C.g}with code ${o.bestCoupon}: ~${money(o.withCoupon, o.currency)} (unverified)${C.x}`);
    if (o.coupons && o.coupons.length) {
      console.log(`   codes: ${o.coupons.map((c) => `${c.code}${c.discount ? `(${c.discount.type === "percent" ? c.discount.value + "%" : c.discount.type === "fixed" ? "-" + c.discount.value : "free ship"})` : ""}[${c.confidence}]`).join(", ")}`);
    }
    s.reasons.forEach((r) => console.log(`   ${C.r}✗ ${r}${C.x}`));
    s.good.forEach((r) => console.log(`   ${C.g}✓ ${r}${C.x}`));
    console.log(`   ${C.d}${o.url}${C.x}\n`);
  });
  if (res.best) {
    const b = res.best;
    console.log(`${C.b}${C.g}★ BEST SAFE DEAL: ${money(b.withCoupon ?? b.total, b.currency)} at ${b.store}${b.bestCoupon ? ` (try code ${b.bestCoupon})` : ""} – trust ${b.safety.trust}/100${C.x}`);
    console.log(`  ${b.url}`);
  } else {
    console.log(`${C.y}No offer passed the safety threshold. Lower --min-trust at your own risk.${C.x}`);
  }
  console.log(`\n${C.d}Coupon codes come from public web sources and can't be verified without checkout. The scam score is a heuristic, not a guarantee: always pay with a card or PayPal (buyer protection), never by bank transfer, crypto or gift cards.${C.x}`);
}

async function main() {
  const args = parseArgs(process.argv.slice(2));
  const query = args._.join(" ").trim();
  if (args.help || !query) {
    console.log(`Usage: node deal-finder "<product>" [--max PRICE] [--new] [--country us] [--top 8]
                [--min-trust 50] [--offline] [--no-coupons] [--json] [--demo]

API keys (env vars or deal-finder/.env):
  SERPAPI_KEY                         Google Shopping + coupon search + scam-report search
  EBAY_CLIENT_ID, EBAY_CLIENT_SECRET  eBay listings
  GOOGLE_SAFE_BROWSING_KEY            (optional) malware/phishing blocklist check`);
    process.exit(query || args.help ? 0 : 1);
  }
  const res = await findDeals(query, { ...args, onProgress: args.json ? () => {} : (m) => console.error(`${C.d}${m}${C.x}`) });
  if (args.json) console.log(JSON.stringify(res, null, 2));
  else print(res);
}

if (require.main === module) {
  main().catch((e) => {
    console.error(`Error: ${e.message}`);
    process.exit(1);
  });
}

module.exports = { findDeals };
