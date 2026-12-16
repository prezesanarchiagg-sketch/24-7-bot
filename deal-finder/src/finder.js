"use strict";
const serpapi = require("./providers/serpapi");
const ebay = require("./providers/ebay");
const demo = require("./providers/demo");
const { findCoupons, applyDiscount } = require("./coupons");
const { checkOffer } = require("./scamCheck");
const { median, mapLimit, hostOf } = require("./util");

const ACCESSORY_RE = /\b(case|cover|skin|protector|tempered glass|charger|cable|adapter|replacement|compatible with|stand|mount|holder|sticker|decal|box only|empty box|manual only|dummy|replica|parts only|for parts)\b/i;

function relevant(offer, query) {
  const title = (offer.title || "").toLowerCase();
  const words = query.toLowerCase().split(/\s+/).filter((w) => w.length > 1);
  const hits = words.filter((w) => title.includes(w)).length;
  if (words.length && hits / words.length < 0.6) return false;
  // Drop accessories / "box only" listings unless the user searched for them.
  const m = ACCESSORY_RE.exec(title);
  if (m && !query.toLowerCase().includes(m[1].toLowerCase())) return false;
  return true;
}

/**
 * @param {string} query
 * @param {object} opts { demo, offline, maxPrice, newOnly, country, top, minTrust, coupons, onProgress }
 */
async function findDeals(query, opts = {}) {
  const log = opts.onProgress || (() => {});
  const providers = opts.demo ? [demo] : [serpapi, ebay].filter((p) => p.enabled());
  if (!providers.length) {
    throw new Error("No search provider configured. Set SERPAPI_KEY and/or EBAY_CLIENT_ID + EBAY_CLIENT_SECRET, or run with --demo.");
  }

  log(`Searching ${providers.map((p) => p.name).join(", ")} for "${query}"…`);
  const settled = await Promise.allSettled(providers.map((p) => p.search(query, { country: opts.country })));
  const errors = [];
  let offers = [];
  settled.forEach((s, i) => (s.status === "fulfilled" ? offers.push(...s.value) : errors.push(`${providers[i].name}: ${s.reason.message}`)));
  errors.forEach((e) => log(`  ! ${e}`));

  offers = offers
    .filter((o) => o.price != null && o.price > 0)
    .filter((o) => relevant(o, query))
    .filter((o) => !opts.newOnly || /new/i.test(o.condition || "new"))
    .map((o) => ({ ...o, total: Math.round((o.price + (o.shipping || 0)) * 100) / 100 }))
    .filter((o) => !opts.maxPrice || o.total <= opts.maxPrice)
    .sort((a, b) => a.total - b.total);

  log(`Found ${offers.length} relevant offers.`);
  if (!offers.length) return { query, offers: [], best: null, medianPrice: null, errors };

  const medianPrice = median(offers.map((o) => o.total));
  const candidates = offers.slice(0, opts.top || 8);

  log(`Checking ${candidates.length} cheapest offers for scams…`);
  await mapLimit(candidates, 4, async (o) => {
    o.safety = await checkOffer(o, { medianPrice }, { online: !opts.offline });
  });

  if (opts.coupons !== false && !opts.offline) {
    const stores = [...new Map(candidates.filter((o) => o.safety.trust >= 50).map((o) => [o.store, o])).values()].slice(0, 5);
    log(`Hunting coupon codes for ${stores.length} stores…`);
    const byStore = new Map();
    await mapLimit(stores, 3, async (o) => {
      const storeName = o.provider === "ebay" ? "ebay" : o.store;
      byStore.set(o.store, await findCoupons(storeName, o.storeUrl, { country: opts.country }));
    });
    for (const o of candidates) o.coupons = byStore.get(o.store) || [];
  } else if (opts.demo && opts.coupons !== false) {
    for (const o of candidates) o.coupons = demo.sampleCoupons(o.store);
  }

  for (const o of candidates) {
    const priced = (o.coupons || [])
      .map((c) => ({ c, p: applyDiscount(o.price, o.shipping, c.discount) }))
      .filter((x) => x.p != null && x.p < o.total)
      .sort((a, b) => a.p - b.p)[0];
    if (priced) { o.withCoupon = priced.p; o.bestCoupon = priced.c.code; }
  }

  const minTrust = opts.minTrust ?? 50;
  const effective = (o) => o.withCoupon ?? o.total;
  const safe = candidates.filter((o) => o.safety.trust >= minTrust).sort((a, b) => effective(a) - effective(b));
  const best = safe[0] || null;

  return { query, offers: candidates, best, medianPrice, totalFound: offers.length, errors };
}

module.exports = { findDeals, relevant, hostOf };
