"use strict";
const test = require("node:test");
const assert = require("node:assert");
const { extractCodes, parseDiscount, applyDiscount } = require("../src/coupons");
const { domainHeuristics, priceHeuristics, contentHeuristics, checkOffer } = require("../src/scamCheck");
const { parsePrice, registrableDomain, median } = require("../src/util");
const { relevant, findDeals } = require("../src/finder");

test("parsePrice handles US and EU formats", () => {
  assert.strictEqual(parsePrice("$1,299.99"), 1299.99);
  assert.strictEqual(parsePrice("1.299,99 zł"), 1299.99);
  assert.strictEqual(parsePrice("€49,90"), 49.9);
  assert.strictEqual(parsePrice(12), 12);
  assert.strictEqual(parsePrice(""), null);
});

test("registrableDomain", () => {
  assert.strictEqual(registrableDomain("shop.example.co.uk"), "example.co.uk");
  assert.strictEqual(registrableDomain("www.store.amazon.com"), "amazon.com");
  assert.strictEqual(median([3, 1, 2]), 2);
});

test("extractCodes finds real-looking codes and skips filler words", () => {
  const codes = extractCodes('Use code SAVE20 for 20% off. Promo code: "WINTER15" gets $15 off. No code needed. Coupon code here');
  const names = codes.map((c) => c.code);
  assert.ok(names.includes("SAVE20"));
  assert.ok(names.includes("WINTER15"));
  assert.ok(!names.includes("NEEDED") && !names.includes("HERE"));
  assert.deepStrictEqual(codes.find((c) => c.code === "SAVE20").discount, { type: "percent", value: 20 });
});

test("parseDiscount / applyDiscount", () => {
  assert.deepStrictEqual(parseDiscount("get $15 off today"), { type: "fixed", value: 15 });
  assert.deepStrictEqual(parseDiscount("free shipping on all orders"), { type: "shipping", value: 0 });
  assert.strictEqual(applyDiscount(100, 5, { type: "percent", value: 10 }), 95);
  assert.strictEqual(applyDiscount(100, 0, { type: "fixed", value: 15 }), 85);
});

test("domain heuristics flag fake-shop style domains", () => {
  assert.ok(domainHeuristics("nike-outlet-sale-2026.shop").penalty >= 40);
  assert.ok(domainHeuristics("amazon-deals.top").reasons.some((r) => /imitates brand/.test(r)));
  assert.strictEqual(domainHeuristics("bhphotovideo.com").penalty, 0);
});

test("price far below median is flagged", () => {
  assert.ok(priceHeuristics(50, 300).penalty >= 35);
  assert.strictEqual(priceHeuristics(280, 300).penalty, 0);
});

test("content heuristics catch payment red flags", () => {
  const r = contentHeuristics("<p>Payment via Western Union. Everything 90% off!</p>");
  assert.ok(r.reasons.length >= 2);
});

test("trusted retailer scores SAFE offline", async () => {
  const r = await checkOffer({ price: 300, url: "https://www.bestbuy.com/x" }, { medianPrice: 320 }, { online: false });
  assert.strictEqual(r.verdict, "SAFE");
});

test("google-only link with trusted store name is judged by name", async () => {
  const r = await checkOffer({ price: 300, store: "Best Buy", url: "https://www.google.com/shopping/product/1" }, { medianPrice: 320 }, { online: false });
  assert.strictEqual(r.verdict, "SAFE");
});

test("relevance filter drops accessories and box-only listings", () => {
  assert.ok(relevant({ title: "Apple iPhone 15 128GB" }, "iphone 15"));
  assert.ok(!relevant({ title: "Case for iPhone 15 clear" }, "iphone 15"));
  assert.ok(!relevant({ title: "iPhone 15 EMPTY BOX only" }, "iphone 15"));
  assert.ok(relevant({ title: "iPhone 15 silicone case" }, "iphone 15 case"));
});

test("end-to-end demo run picks a safe deal and flags the fake shop", async () => {
  const res = await findDeals("Sony WH-1000XM5", { demo: true, offline: true });
  const fake = res.offers.find((o) => o.store.includes("best-deals-outlet"));
  assert.ok(fake.safety.trust < 50, `fake shop trust was ${fake.safety.trust}`);
  assert.ok(res.best && res.best.safety.trust >= 50);
  assert.notStrictEqual(res.best.store, fake.store);
});
