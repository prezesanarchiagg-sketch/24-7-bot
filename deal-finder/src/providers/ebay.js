"use strict";
// eBay Browse API – needs EBAY_CLIENT_ID + EBAY_CLIENT_SECRET (free developer account).
const { fetchJson, parsePrice } = require("../util");

const name = "ebay";
let token = null;
let tokenExp = 0;

function enabled() {
  return Boolean(process.env.EBAY_CLIENT_ID && process.env.EBAY_CLIENT_SECRET);
}

async function getToken() {
  if (token && Date.now() < tokenExp) return token;
  const basic = Buffer.from(`${process.env.EBAY_CLIENT_ID}:${process.env.EBAY_CLIENT_SECRET}`).toString("base64");
  const data = await fetchJson("https://api.ebay.com/identity/v1/oauth2/token", {
    method: "POST",
    headers: { authorization: `Basic ${basic}`, "content-type": "application/x-www-form-urlencoded" },
    body: "grant_type=client_credentials&scope=https%3A%2F%2Fapi.ebay.com%2Foauth%2Fapi_scope",
  });
  token = data.access_token;
  tokenExp = Date.now() + (data.expires_in - 60) * 1000;
  return token;
}

async function search(query, { limit = 40, marketplace = process.env.EBAY_MARKETPLACE || "EBAY_US" } = {}) {
  const t = await getToken();
  const params = new URLSearchParams({ q: query, limit: String(limit), sort: "price" });
  const data = await fetchJson(`https://api.ebay.com/buy/browse/v1/item_summary/search?${params}`, {
    headers: { authorization: `Bearer ${t}`, "x-ebay-c-marketplace-id": marketplace },
  });
  return (data.itemSummaries || []).map((it) => {
    const ship = it.shippingOptions && it.shippingOptions[0];
    return {
      title: it.title,
      price: parsePrice(it.price && it.price.value),
      shipping: ship ? parsePrice(ship.shippingCost && ship.shippingCost.value) ?? (ship.shippingCostType === "FREE" ? 0 : null) : null,
      currency: it.price && it.price.currency,
      store: `ebay seller: ${it.seller ? it.seller.username : "unknown"}`,
      url: it.itemWebUrl,
      storeUrl: "https://www.ebay.com",
      rating: it.seller ? Number(it.seller.feedbackPercentage) / 20 : null,
      reviews: it.seller ? it.seller.feedbackScore : null,
      condition: (it.condition || "").toLowerCase() || "unknown",
      provider: name,
    };
  });
}

module.exports = { name, enabled, search };
