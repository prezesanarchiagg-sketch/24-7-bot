"use strict";
// Scam / fake-shop risk checker. Produces a 0-100 trust score + human-readable reasons.
// Signals: known trusted retailer, domain age (RDAP), TLS certificate, suspicious TLD,
// brand look-alike domain, too-good-to-be-true price, page content red flags,
// Google Safe Browsing (optional key), and scam reports in search results (optional SerpApi key).
const tls = require("tls");
const { fetchWithTimeout, fetchJson, hostOf, registrableDomain } = require("./util");
const serpapi = require("./providers/serpapi");

const TRUSTED = new Set([
  "amazon.com", "amazon.co.uk", "amazon.de", "amazon.pl", "amazon.fr", "amazon.it", "amazon.es", "amazon.ca",
  "ebay.com", "ebay.co.uk", "ebay.de", "walmart.com", "target.com", "bestbuy.com", "newegg.com", "costco.com",
  "bhphotovideo.com", "apple.com", "samsung.com", "microsoft.com", "dell.com", "lenovo.com", "hp.com",
  "homedepot.com", "lowes.com", "argos.co.uk", "currys.co.uk", "johnlewis.com", "mediamarkt.de", "mediaexpert.pl",
  "allegro.pl", "x-kom.pl", "euro.com.pl", "morele.net", "ceneo.pl", "zalando.com", "aliexpress.com", "etsy.com",
  "steampowered.com", "store.steampowered.com", "gog.com", "epicgames.com", "nike.com", "adidas.com", "ikea.com",
]);

const BIG_BRANDS = ["amazon", "ebay", "walmart", "apple", "nike", "adidas", "samsung", "bestbuy", "target", "allegro",
  "paypal", "zalando", "ikea", "sony", "playstation", "xbox", "nintendo", "lego", "dyson", "rolex"];

const RISKY_TLDS = new Set(["shop", "store", "top", "xyz", "online", "site", "club", "buzz", "icu", "vip", "cyou",
  "sbs", "bond", "cfd", "rest", "live", "monster", "fun", "life", "today", "click", "space", "website", "pw", "tk", "ml", "ga", "cf", "gq"]);

const CONTENT_RED_FLAGS = [
  [/western\s*union|moneygram/i, "Asks for Western Union / MoneyGram payment"],
  [/gift\s*card(s)?\s*(payment|only|as payment)/i, "Accepts gift cards as payment"],
  [/(bitcoin|crypto|usdt)\s*(only|payment)/i, "Crypto-only payment"],
  [/(zelle|cash\s*app|bank\s*transfer)\s*(only)/i, "Irreversible-payment-only (Zelle/CashApp/bank transfer)"],
  [/(9\d|8\d)\s*%\s*off/i, "Advertises 80-99% off"],
  [/(closing\s*down|clearance)\s*sale.{0,40}(9\d|8\d|7\d)\s*%/i, "\"Closing down\" sale with huge discounts"],
];

/** Pure heuristics on the domain name – no network. */
function domainHeuristics(host) {
  const reasons = [];
  let penalty = 0;
  if (!host) return { penalty: 40, reasons: ["Invalid URL"] };
  const reg = registrableDomain(host);
  const tld = reg.split(".").pop();
  const label = reg.split(".")[0];

  if (RISKY_TLDS.has(tld)) { penalty += 15; reasons.push(`Uses .${tld} domain (common for throw-away fake shops)`); }
  const hyphens = (label.match(/-/g) || []).length;
  if (hyphens >= 2) { penalty += 10; reasons.push("Domain has many hyphens"); }
  if (/\d{3,}|20\d\d/.test(label)) { penalty += 5; reasons.push("Domain contains numbers/years"); }
  if (/(outlet|cheap|discount|deal|sale|clearance|official|store|shop)s?/.test(label) && hyphens >= 1) {
    penalty += 10; reasons.push("Domain stuffed with sales keywords");
  }
  for (const b of BIG_BRANDS) {
    if (label.includes(b) && !TRUSTED.has(reg) && label !== b) {
      penalty += 30; reasons.push(`Domain imitates brand "${b}" but is not the official site`);
      break;
    }
  }
  if (label.length > 25) { penalty += 5; reasons.push("Unusually long domain name"); }
  return { penalty, reasons };
}

/** Price far below the median of all offers is a classic fake-shop signal. */
function priceHeuristics(price, medianPrice) {
  if (price == null || !medianPrice) return { penalty: 0, reasons: [] };
  const ratio = price / medianPrice;
  if (ratio < 0.35) return { penalty: 35, reasons: [`Price is ${Math.round((1 - ratio) * 100)}% below the market median – too good to be true`] };
  if (ratio < 0.55) return { penalty: 15, reasons: [`Price is ${Math.round((1 - ratio) * 100)}% below the market median`] };
  return { penalty: 0, reasons: [] };
}

async function domainAgeDays(domain) {
  try {
    const data = await fetchJson(`https://rdap.org/domain/${encodeURIComponent(domain)}`, {}, 8000);
    const ev = (data.events || []).find((e) => e.eventAction === "registration");
    if (!ev) return null;
    return Math.floor((Date.now() - new Date(ev.eventDate).getTime()) / 86400000);
  } catch {
    return null;
  }
}

function tlsInfo(host) {
  return new Promise((resolve) => {
    const sock = tls.connect({ host, port: 443, servername: host, timeout: 8000 }, () => {
      const cert = sock.getPeerCertificate();
      resolve({ ok: sock.authorized, error: sock.authorizationError || null, issuer: cert && cert.issuer && (cert.issuer.O || cert.issuer.CN), validFrom: cert && cert.valid_from });
      sock.end();
    });
    sock.on("error", (e) => resolve({ ok: false, error: e.code || e.message }));
    sock.on("timeout", () => { sock.destroy(); resolve({ ok: false, error: "timeout" }); });
  });
}

async function pageContent(url) {
  try {
    const res = await fetchWithTimeout(url, {}, 10000);
    const html = (await res.text()).slice(0, 500000);
    const finalHost = hostOf(res.url);
    return { status: res.status, html, finalHost };
  } catch (e) {
    return { status: 0, html: "", error: e.message };
  }
}

function contentHeuristics(html) {
  const reasons = [];
  let penalty = 0;
  if (!html) return { penalty: 0, reasons };
  const text = html.replace(/<[^>]+>/g, " ");
  for (const [re, msg] of CONTENT_RED_FLAGS) if (re.test(text)) { penalty += 15; reasons.push(msg); }
  const hasContact = /contact|kontakt|impressum|about\s*us/i.test(html);
  const hasReturns = /return|refund|zwrot|widerruf/i.test(html);
  const hasPrivacy = /privacy|prywatno|datenschutz/i.test(html);
  const missing = [!hasContact && "contact/about", !hasReturns && "returns/refund", !hasPrivacy && "privacy"].filter(Boolean);
  if (missing.length >= 2) { penalty += 10; reasons.push(`No ${missing.join(", ")} pages found`); }
  return { penalty, reasons };
}

async function safeBrowsing(url) {
  const key = process.env.GOOGLE_SAFE_BROWSING_KEY;
  if (!key) return null;
  try {
    const data = await fetchJson(`https://safebrowsing.googleapis.com/v4/threatMatches:find?key=${key}`, {
      method: "POST",
      headers: { "content-type": "application/json" },
      body: JSON.stringify({
        client: { clientId: "deal-finder", clientVersion: "1.0" },
        threatInfo: {
          threatTypes: ["MALWARE", "SOCIAL_ENGINEERING", "UNWANTED_SOFTWARE", "POTENTIALLY_HARMFUL_APPLICATION"],
          platformTypes: ["ANY_PLATFORM"], threatEntryTypes: ["URL"], threatEntries: [{ url }],
        },
      }),
    });
    return (data.matches || []).map((m) => m.threatType);
  } catch {
    return null;
  }
}

async function scamReports(domain) {
  if (!serpapi.enabled()) return null;
  try {
    const results = await serpapi.webSearch(`"${domain}" scam OR fake OR fraud reviews`, { num: 10 });
    const hits = results.filter((r) => new RegExp(domain.replace(/\./g, "\\."), "i").test(`${r.title} ${r.snippet} ${r.link}`) &&
      /\b(scam|fake|fraud|never (received|arrived)|legit\?|not legit|beware|phishing)\b/i.test(`${r.title} ${r.snippet}`));
    return hits.map((h) => h.link);
  } catch {
    return null;
  }
}

/**
 * Full check of one offer. `ctx.medianPrice` lets us spot unrealistically cheap prices.
 * Returns { trust: 0-100, verdict, reasons[], details{} }
 */
async function checkOffer(offer, ctx = {}, { online = true } = {}) {
  const url = offer.storeUrl || offer.url;
  const host = hostOf(url);
  const domain = registrableDomain(host);
  const reasons = [];
  const good = [];
  let penalty = 0;
  const details = { domain };

  const nameKey = String(offer.store || "").toLowerCase().replace(/[^a-z0-9]/g, "");
  const trustedByName = [...TRUSTED].some((d) => d.split(".")[0].replace(/-/g, "") === nameKey);

  const total = offer.price != null ? offer.price + (offer.shipping || 0) : null;
  const ph = priceHeuristics(total, ctx.medianPrice);
  penalty += ph.penalty; reasons.push(...ph.reasons);

  // Google Shopping sometimes only gives a google.com link – judge by the store name then.
  const unknownSite = !host || /(^|\.)google\./.test(host);
  if (TRUSTED.has(domain) || (unknownSite && trustedByName)) {
    good.push("Well-known retailer/marketplace");
    if (/ebay|amazon|allegro|aliexpress|etsy|walmart/.test(domain)) {
      good.push("Marketplace: buyer protection applies, but check the individual seller's rating");
      if (offer.rating != null && offer.rating < 4.5 && /ebay/.test(domain)) { penalty += 10; reasons.push(`Seller feedback is only ${(offer.rating * 20).toFixed(1)}%`); }
    }
    const trust = Math.max(0, Math.min(100, 95 - penalty));
    return { trust, verdict: verdictFor(trust), reasons, good, details };
  }

  if (unknownSite) {
    penalty += 15;
    reasons.push("Store website not given – could not verify it, open the listing and check the shop's domain");
    const trust = Math.max(0, Math.min(100, 85 - penalty));
    return { trust, verdict: verdictFor(trust), reasons, good, details };
  }

  const dh = domainHeuristics(host);
  penalty += dh.penalty; reasons.push(...dh.reasons);

  if (online && host) {
    const [age, cert, page, sb, reports] = await Promise.all([
      domainAgeDays(domain), tlsInfo(host), pageContent(url), safeBrowsing(url), scamReports(domain),
    ]);
    details.domainAgeDays = age; details.tls = cert; details.safeBrowsing = sb; details.scamReports = reports;

    if (age == null) { penalty += 5; reasons.push("Could not determine domain age"); }
    else if (age < 90) { penalty += 35; reasons.push(`Domain registered only ${age} days ago`); }
    else if (age < 365) { penalty += 15; reasons.push(`Domain is less than a year old (${age} days)`); }
    else if (age > 5 * 365) good.push(`Domain is ${Math.floor(age / 365)} years old`);

    if (!cert.ok) { penalty += 25; reasons.push(`No valid HTTPS certificate (${cert.error})`); }
    else good.push(`Valid HTTPS certificate (${cert.issuer || "unknown issuer"})`);

    if (page.status === 0) { penalty += 10; reasons.push("Website unreachable"); }
    else if (page.finalHost && registrableDomain(page.finalHost) !== domain) {
      penalty += 15; reasons.push(`Redirects to a different domain (${page.finalHost})`);
    }
    const ch = contentHeuristics(page.html);
    penalty += ch.penalty; reasons.push(...ch.reasons);

    if (sb && sb.length) { penalty += 80; reasons.push(`Google Safe Browsing flags it: ${sb.join(", ")}`); }
    else if (sb) good.push("Not on Google Safe Browsing blocklist");

    if (reports && reports.length >= 2) { penalty += 25; reasons.push(`${reports.length} web results report it as a scam/fake`); }
    else if (reports && reports.length === 1) { penalty += 10; reasons.push("1 web result mentions scam complaints"); }
  }

  if (offer.reviews != null && offer.reviews > 500 && offer.rating >= 4.2) good.push(`${offer.reviews} reviews, ${offer.rating}★`);

  const trust = Math.max(0, Math.min(100, 85 - penalty));
  return { trust, verdict: verdictFor(trust), reasons, good, details };
}

function verdictFor(trust) {
  if (trust >= 75) return "SAFE";
  if (trust >= 50) return "CAUTION";
  if (trust >= 25) return "RISKY";
  return "LIKELY SCAM";
}

module.exports = { checkOffer, domainHeuristics, priceHeuristics, contentHeuristics, verdictFor, TRUSTED };
