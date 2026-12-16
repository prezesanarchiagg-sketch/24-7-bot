"use strict";
// Offline sample data so the tool can be tried without any API keys (--demo).
const name = "demo";

function enabled() {
  return true;
}

async function search(query) {
  const q = query || "product";
  return [
    { title: `${q} – official`, price: 349.99, shipping: 0, store: "Amazon", url: "https://www.amazon.com/dp/EXAMPLE", rating: 4.7, reviews: 12000 },
    { title: `${q}`, price: 339.0, shipping: 0, store: "Best Buy", url: "https://www.bestbuy.com/site/example", rating: 4.6, reviews: 3100 },
    { title: `${q} (open box)`, price: 299.0, shipping: 9.99, store: "eBay", url: "https://www.ebay.com/itm/123", rating: 4.9, reviews: 8800, condition: "open box" },
    { title: `${q}`, price: 329.0, shipping: 5.0, store: "Walmart", url: "https://www.walmart.com/ip/123", rating: 4.5, reviews: 900 },
    { title: `${q} MEGA SALE 85% OFF`, price: 59.0, shipping: 0, store: "best-deals-outlet-2026.shop", url: "https://best-deals-outlet-2026.shop/item", rating: null, reviews: null },
    { title: `${q}`, price: 335.0, shipping: 0, store: "Newegg", url: "https://www.newegg.com/p/123", rating: 4.4, reviews: 410 },
  ].map((o) => ({ currency: "$", condition: "new", storeUrl: o.url, provider: name, ...o }));
}

const SAMPLE_COUPONS = {
  "Best Buy": [{ code: "TECH15", discount: { type: "fixed", value: 15 }, sources: ["demo"], confidence: "medium" }],
  Walmart: [{ code: "SAVE10NOW", discount: { type: "percent", value: 10 }, sources: ["demo"], confidence: "low" }],
  Newegg: [{ code: "FREESHIP", discount: { type: "shipping", value: 0 }, sources: ["demo"], confidence: "high" }],
};

function sampleCoupons(store) {
  return SAMPLE_COUPONS[store] || [];
}

module.exports = { name, enabled, search, sampleCoupons };
