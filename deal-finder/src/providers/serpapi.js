"use strict";
// Google Shopping via SerpApi (https://serpapi.com) – covers thousands of stores.
// Needs SERPAPI_KEY (free tier: 100 searches/month).
const { fetchJson, parsePrice, hostOf } = require("../util");

const name = "google-shopping";

function enabled() {
  return Boolean(process.env.SERPAPI_KEY);
}

async function search(query, { country = "us", lang = "en", limit = 40 } = {}) {
  const params = new URLSearchParams({
    engine: "google_shopping",
    q: query,
    gl: country,
    hl: lang,
    num: String(limit),
    api_key: process.env.SERPAPI_KEY,
  });
  const data = await fetchJson(`https://serpapi.com/search.json?${params}`);
  const results = data.shopping_results || [];
  return results.map((r) => {
    const url = r.product_link || r.link || "";
    return {
      title: r.title,
      price: parsePrice(r.extracted_price ?? r.price),
      shipping: parseShipping(r.delivery || r.shipping),
      currency: (r.price || "").replace(/[\d.,\s]/g, "") || null,
      store: r.source || hostOf(url),
      url,
      storeUrl: r.link && !/google\./.test(hostOf(r.link) || "") ? r.link : null,
      rating: r.rating ?? null,
      reviews: r.reviews ?? null,
      condition: r.second_hand_condition || "new",
      provider: name,
    };
  });
}

function parseShipping(text) {
  if (!text) return null;
  if (/free/i.test(text)) return 0;
  const p = parsePrice(text);
  return p;
}

/** Plain Google web search – used for coupon hunting and scam reviews. */
async function webSearch(query, { country = "us", lang = "en", num = 10 } = {}) {
  const params = new URLSearchParams({ engine: "google", q: query, gl: country, hl: lang, num: String(num), api_key: process.env.SERPAPI_KEY });
  const data = await fetchJson(`https://serpapi.com/search.json?${params}`);
  return (data.organic_results || []).map((r) => ({ title: r.title || "", snippet: r.snippet || "", link: r.link || "" }));
}

module.exports = { name, enabled, search, webSearch, parseShipping };
