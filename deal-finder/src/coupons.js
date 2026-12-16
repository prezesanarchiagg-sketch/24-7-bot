"use strict";
// Coupon / promo-code hunter.
// Sources: (1) Google results for "<store> promo code" via SerpApi, (2) banners on the store's own homepage.
// Codes found on the web cannot be proven valid without going to checkout, so each code gets a
// confidence score based on how many independent sources mention it and whether the store itself shows it.
const serpapi = require("./providers/serpapi");
const { fetchWithTimeout, hostOf } = require("./util");

const STOP = new Set([
  "CODE", "CODES", "COUPON", "COUPONS", "PROMO", "PROMOTION", "HERE", "BELOW", "ABOVE", "VALID", "TODAY", "NONE",
  "REQUIRED", "NEEDED", "AVAILABLE", "DISCOUNT", "VOUCHER", "VOUCHERS", "DEALS", "SALE", "OFFER", "OFFERS", "THIS",
  "THAT", "WITH", "FROM", "YOUR", "WHEN", "APPLY", "APPLIED", "CHECKOUT", "EXPIRED", "VERIFIED", "WORKING", "COPY",
  "SHOW", "REVEAL", "CLICK", "EMAIL", "SIGNUP", "HTTPS", "HTTP", "UPDATED", "LATEST", "BEST", "FREE", "SHIPPING",
]);

const CODE_RE = /(?:(?:promo|coupon|discount|voucher|rabatowy)\s+)?(?:code|coupon|promo|voucher|kod|gutschein)s?(?:\s+rabatowy)?\s*(?:is|:|=|-|–)?\s*["'“‘«]?\s*([A-Za-z0-9][A-Za-z0-9_-]{3,19})\b/gi;

/** Extract candidate codes and the discount mentioned near them from free text. */
function extractCodes(text) {
  const found = [];
  if (!text) return found;
  let m;
  CODE_RE.lastIndex = 0;
  while ((m = CODE_RE.exec(text))) {
    const raw = m[1];
    const code = raw.toUpperCase();
    if (STOP.has(code)) continue;
    // Real codes are usually written in caps, or mix letters and digits.
    const looksLikeCode = raw === raw.toUpperCase() || (/\d/.test(raw) && /[a-z]/i.test(raw));
    if (!looksLikeCode || !/[A-Z]/i.test(raw) || /^\d+$/.test(raw)) continue;
    const ctx = text.slice(Math.max(0, m.index - 80), m.index + m[0].length + 80);
    found.push({ code, discount: parseDiscount(ctx) });
  }
  return found;
}

/** "20% off" -> {type:'percent', value:20}; "$15 off" -> {type:'fixed', value:15} */
function parseDiscount(text) {
  const pct = /(\d{1,2}(?:\.\d)?)\s*%\s*(?:off|discount|rabatu|zniżki)?/i.exec(text);
  if (pct) return { type: "percent", value: parseFloat(pct[1]) };
  const fixed = /(?:[$€£]\s*(\d{1,4}(?:\.\d{2})?)|(\d{1,4})\s*(?:zł|pln|eur|usd))\s*off/i.exec(text);
  if (fixed) return { type: "fixed", value: parseFloat(fixed[1] || fixed[2]) };
  if (/free\s+shipping|free\s+delivery/i.test(text)) return { type: "shipping", value: 0 };
  return null;
}

function applyDiscount(price, shipping, discount) {
  if (price == null || !discount) return null;
  const ship = shipping || 0;
  if (discount.type === "percent") return round2(price * (1 - discount.value / 100) + ship);
  if (discount.type === "fixed") return round2(Math.max(0, price - discount.value) + ship);
  if (discount.type === "shipping") return round2(price);
  return null;
}

const round2 = (n) => Math.round(n * 100) / 100;

async function findCoupons(store, storeUrl, { year = new Date().getFullYear(), country } = {}) {
  const tally = new Map();
  const add = (list, source, weight) => {
    for (const { code, discount } of list) {
      const e = tally.get(code) || { code, discount: null, sources: new Set(), score: 0 };
      if (!e.sources.has(source)) {
        e.sources.add(source);
        e.score += weight;
      }
      if (!e.discount && discount) e.discount = discount;
      tally.set(code, e);
    }
  };

  // 1. The store's own homepage (strongest signal: the store itself advertises the code)
  if (storeUrl) {
    try {
      const origin = new URL(storeUrl).origin;
      const res = await fetchWithTimeout(origin, {}, 8000);
      const html = (await res.text()).slice(0, 400000);
      const text = html.replace(/<script[\s\S]*?<\/script>|<style[\s\S]*?<\/style>/gi, " ").replace(/<[^>]+>/g, " ");
      add(extractCodes(text), "store homepage", 3);
    } catch { /* store unreachable – ignore */ }
  }

  // 2. Coupon aggregators / forums via Google
  if (serpapi.enabled() && store) {
    const queries = [`"${store}" promo code ${year}`, `"${store}" coupon code discount`];
    for (const q of queries) {
      try {
        const results = await serpapi.webSearch(q, { country });
        for (const r of results) add(extractCodes(`${r.title} ${r.snippet}`), hostOf(r.link) || r.link, 1);
      } catch { /* quota / network – ignore */ }
    }
  }

  return [...tally.values()]
    .map((e) => ({
      code: e.code,
      discount: e.discount,
      sources: [...e.sources],
      confidence: e.score >= 3 ? "high" : e.score === 2 ? "medium" : "low",
    }))
    .sort((a, b) => b.sources.length - a.sources.length || (b.discount ? 1 : 0) - (a.discount ? 1 : 0))
    .slice(0, 8);
}

module.exports = { findCoupons, extractCodes, parseDiscount, applyDiscount };
