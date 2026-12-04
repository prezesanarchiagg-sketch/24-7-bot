"use strict";
// Accounts: offline (non-premium) usernames and Microsoft (premium) sign-in via the device-code flow:
// Microsoft -> Xbox Live -> XSTS -> Minecraft services.
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const crypto = require("crypto");
const { offlineUuid, validUsername } = require("./launch");

const MS_BASE = "https://login.microsoftonline.com/consumers/oauth2/v2.0";
const XBL_AUTH = "https://user.auth.xboxlive.com/user/authenticate";
const XSTS_AUTH = "https://xsts.auth.xboxlive.com/xsts/authorize";
const MC_LOGIN = "https://api.minecraftservices.com/authentication/login_with_xbox";
const MC_PROFILE = "https://api.minecraftservices.com/minecraft/profile";
const SCOPE = "XboxLive.signin offline_access";

const XERR = {
  2148916233: "This Microsoft account has no Xbox profile yet. Sign in once at xbox.com to create one, then try again.",
  2148916235: "Xbox Live isn't available in this account's country.",
  2148916236: "This account needs adult verification on xbox.com first.",
  2148916237: "This account needs adult verification on xbox.com first.",
  2148916238: "This is a child account. An adult has to add it to a Microsoft Family group first.",
};

const sleep = (ms) => new Promise((r) => setTimeout(r, ms));

async function postForm(url, data) {
  const res = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/x-www-form-urlencoded", Accept: "application/json" },
    body: new URLSearchParams(data),
  });
  return { status: res.status, body: await res.json().catch(() => ({})) };
}

async function postJson(url, data, headers = {}) {
  const res = await fetch(url, {
    method: "POST",
    headers: { "Content-Type": "application/json", Accept: "application/json", ...headers },
    body: JSON.stringify(data),
  });
  return { status: res.status, body: await res.json().catch(() => ({})) };
}

/** Step 1: ask Microsoft for a code the user types at microsoft.com/link. */
async function startDeviceCode(clientId) {
  if (!clientId) throw new Error("Add your Azure app client ID in Accounts → Microsoft settings first.");
  const { status, body } = await postForm(`${MS_BASE}/devicecode`, { client_id: clientId, scope: SCOPE });
  if (status !== 200) throw new Error(`Microsoft refused the sign-in request: ${body.error_description || body.error || status}`);
  return body; // { device_code, user_code, verification_uri, expires_in, interval, message }
}

/** Step 2: wait until the user approved the code. Returns Microsoft tokens. */
async function pollDeviceCode(clientId, device, { signal } = {}) {
  let interval = (device.interval || 5) * 1000;
  const deadline = Date.now() + (device.expires_in || 900) * 1000;
  while (Date.now() < deadline) {
    if (signal?.aborted) throw new Error("Sign-in cancelled");
    await sleep(interval);
    const { status, body } = await postForm(`${MS_BASE}/token`, {
      grant_type: "urn:ietf:params:oauth:grant-type:device_code",
      client_id: clientId,
      device_code: device.device_code,
    });
    if (status === 200) return body;
    if (body.error === "authorization_pending") continue;
    if (body.error === "slow_down") {
      interval += 5000;
      continue;
    }
    if (body.error === "authorization_declined") throw new Error("Sign-in was declined.");
    if (body.error === "expired_token") break;
    throw new Error(`Microsoft sign-in failed: ${body.error_description || body.error || status}`);
  }
  throw new Error("The sign-in code expired. Try again.");
}

async function refreshMicrosoft(clientId, refreshToken) {
  const { status, body } = await postForm(`${MS_BASE}/token`, {
    grant_type: "refresh_token",
    client_id: clientId,
    refresh_token: refreshToken,
    scope: SCOPE,
  });
  if (status !== 200) throw new Error(`Your Microsoft session expired, please sign in again (${body.error || status})`);
  return body;
}

/** Step 3: Microsoft token -> Xbox Live -> XSTS -> Minecraft token + profile. */
async function minecraftFromMicrosoft(msAccessToken) {
  const xbl = await postJson(XBL_AUTH, {
    Properties: { AuthMethod: "RPS", SiteName: "user.auth.xboxlive.com", RpsTicket: `d=${msAccessToken}` },
    RelyingParty: "http://auth.xboxlive.com",
    TokenType: "JWT",
  });
  if (xbl.status !== 200) throw new Error(`Xbox Live sign-in failed (${xbl.status})`);
  const uhs = xbl.body.DisplayClaims?.xui?.[0]?.uhs;

  const xsts = await postJson(XSTS_AUTH, {
    Properties: { SandboxId: "RETAIL", UserTokens: [xbl.body.Token] },
    RelyingParty: "rp://api.minecraftservices.com/",
    TokenType: "JWT",
  });
  if (xsts.status !== 200) throw new Error(XERR[xsts.body.XErr] || `Xbox security check failed (${xsts.body.XErr || xsts.status})`);

  const mc = await postJson(MC_LOGIN, { identityToken: `XBL3.0 x=${uhs};${xsts.body.Token}` });
  if (mc.status !== 200) {
    if (mc.status === 403) {
      throw new Error("Minecraft refused this app's sign-in. New Azure apps must be approved by Mojang to use the Minecraft API.");
    }
    throw new Error(`Minecraft sign-in failed (${mc.status})`);
  }

  const prof = await fetch(MC_PROFILE, { headers: { Authorization: `Bearer ${mc.body.access_token}` } });
  if (prof.status === 404) throw new Error("This Microsoft account doesn't own Minecraft: Java Edition.");
  if (!prof.ok) throw new Error(`Could not load your Minecraft profile (${prof.status})`);
  const profile = await prof.json();
  return {
    name: profile.name,
    uuid: profile.id,
    mcToken: mc.body.access_token,
    mcTokenExpires: Date.now() + (mc.body.expires_in || 86400) * 1000,
  };
}

class AccountStore {
  constructor(root) {
    this.file = path.join(root, "accounts.json");
    this.data = { selected: null, accounts: [] };
    try {
      this.data = JSON.parse(fs.readFileSync(this.file, "utf8"));
    } catch {
      /* first run */
    }
  }

  async save() {
    await fsp.mkdir(path.dirname(this.file), { recursive: true });
    const tmp = `${this.file}.tmp`;
    await fsp.writeFile(tmp, JSON.stringify(this.data, null, 2), { mode: 0o600 });
    await fsp.rename(tmp, this.file);
  }

  /** Accounts without secrets, for the UI. */
  list() {
    return {
      selected: this.data.selected,
      accounts: this.data.accounts.map(({ id, type, name, uuid }) => ({ id, type, name, uuid })),
    };
  }

  get(id) {
    return this.data.accounts.find((a) => a.id === id) || null;
  }

  selected() {
    return this.get(this.data.selected) || this.data.accounts[0] || null;
  }

  async select(id) {
    if (!this.get(id)) throw new Error("No such account");
    this.data.selected = id;
    await this.save();
  }

  async addOffline(name) {
    name = String(name || "").trim();
    if (!validUsername(name)) throw new Error("Username must be 3-16 characters: letters, numbers or _");
    const existing = this.data.accounts.find((a) => a.type === "offline" && a.name.toLowerCase() === name.toLowerCase());
    if (existing) {
      this.data.selected = existing.id;
      await this.save();
      return existing;
    }
    const acc = { id: crypto.randomUUID(), type: "offline", name, uuid: offlineUuid(name).replace(/-/g, "") };
    this.data.accounts.push(acc);
    this.data.selected = acc.id;
    await this.save();
    return acc;
  }

  async addMicrosoft(clientId, msTokens) {
    const mc = await minecraftFromMicrosoft(msTokens.access_token);
    let acc = this.data.accounts.find((a) => a.type === "microsoft" && a.uuid === mc.uuid);
    if (!acc) {
      acc = { id: crypto.randomUUID(), type: "microsoft" };
      this.data.accounts.push(acc);
    }
    Object.assign(acc, mc, { msRefreshToken: msTokens.refresh_token, clientId });
    this.data.selected = acc.id;
    await this.save();
    return acc;
  }

  async remove(id) {
    this.data.accounts = this.data.accounts.filter((a) => a.id !== id);
    if (this.data.selected === id) this.data.selected = this.data.accounts[0]?.id || null;
    await this.save();
  }

  /** Returns launch credentials, refreshing a Microsoft token that is about to expire. */
  async credentials(id) {
    const acc = id ? this.get(id) : this.selected();
    if (!acc) return null;
    if (acc.type === "offline") return { name: acc.name, uuid: acc.uuid, token: "0", type: "legacy" };
    if (!acc.mcToken || acc.mcTokenExpires - Date.now() < 5 * 60 * 1000) {
      const ms = await refreshMicrosoft(acc.clientId, acc.msRefreshToken);
      const mc = await minecraftFromMicrosoft(ms.access_token);
      Object.assign(acc, mc, { msRefreshToken: ms.refresh_token || acc.msRefreshToken });
      await this.save();
    }
    return { name: acc.name, uuid: acc.uuid, token: acc.mcToken, type: "msa" };
  }
}

module.exports = {
  AccountStore,
  startDeviceCode,
  pollDeviceCode,
  refreshMicrosoft,
  minecraftFromMicrosoft,
  MS_BASE,
  XBL_AUTH,
  XSTS_AUTH,
  MC_LOGIN,
  MC_PROFILE,
};
