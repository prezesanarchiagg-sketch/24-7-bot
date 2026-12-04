"use strict";
// Minecraft "Server List Ping": the same request the in-game server list makes.
// Returns MOTD, version, player count and (if the server shares it) the names of who is online.
const net = require("net");
const dns = require("dns").promises;
const { splitServer } = require("./launch");

function varint(n) {
  const out = [];
  do {
    let b = n & 0x7f;
    n >>>= 7;
    if (n !== 0) b |= 0x80;
    out.push(b);
  } while (n !== 0);
  return Buffer.from(out);
}

function readVarint(buf, offset) {
  let value = 0;
  let shift = 0;
  for (let i = 0; i < 5; i++) {
    if (offset + i >= buf.length) return null;
    const b = buf[offset + i];
    value |= (b & 0x7f) << shift;
    if (!(b & 0x80)) return { value, size: i + 1 };
    shift += 7;
  }
  throw new Error("VarInt too big");
}

function packet(id, payload) {
  const body = Buffer.concat([varint(id), payload]);
  return Buffer.concat([varint(body.length), body]);
}

function mcString(s) {
  const b = Buffer.from(s, "utf8");
  return Buffer.concat([varint(b.length), b]);
}

/** Flattens a chat component (or legacy §-coded string) into plain text. */
function plainText(c) {
  if (c == null) return "";
  if (typeof c === "string") return c.replace(/§./g, "");
  let s = (c.text || "") + (c.translate || "");
  for (const e of c.extra || []) s += plainText(e);
  return s.replace(/§./g, "");
}

async function resolve(host, port) {
  // Servers can publish their real address as an SRV record, like the game client checks.
  if (port === 25565 && !net.isIP(host)) {
    try {
      const [srv] = await dns.resolveSrv(`_minecraft._tcp.${host}`);
      if (srv) return [srv.name, srv.port];
    } catch {
      /* no SRV record */
    }
  }
  return [host, port];
}

async function ping(address, { timeout = 5000 } = {}) {
  const [host0, port0] = splitServer(address);
  const [host, port] = await resolve(host0, port0);
  return new Promise((resolvePromise, reject) => {
    const sock = net.createConnection({ host, port });
    let buf = Buffer.alloc(0);
    let sentAt = 0;
    const fail = (err) => {
      sock.destroy();
      reject(err);
    };
    sock.setTimeout(timeout, () => fail(new Error("Server did not answer in time")));
    sock.on("error", (e) => fail(new Error(e.code === "ECONNREFUSED" ? "Server is offline" : e.message)));
    sock.on("connect", () => {
      const portBuf = Buffer.alloc(2);
      portBuf.writeUInt16BE(port0);
      // Handshake (protocol -1 = "just asking"), next state 1 = status, then status request.
      sock.write(packet(0x00, Buffer.concat([varint(-1 >>> 0), mcString(host0), portBuf, varint(1)])));
      sock.write(packet(0x00, Buffer.alloc(0)));
      sentAt = Date.now();
    });
    sock.on("data", (d) => {
      buf = Buffer.concat([buf, d]);
      try {
        const len = readVarint(buf, 0);
        if (!len || buf.length < len.size + len.value) return;
        const id = readVarint(buf, len.size);
        const strLen = readVarint(buf, len.size + id.size);
        const start = len.size + id.size + strLen.size;
        const json = JSON.parse(buf.toString("utf8", start, start + strLen.value));
        sock.destroy();
        resolvePromise({
          online: true,
          latency: Date.now() - sentAt,
          motd: plainText(json.description),
          version: json.version?.name || "",
          protocol: json.version?.protocol,
          players: {
            online: json.players?.online ?? 0,
            max: json.players?.max ?? 0,
            sample: (json.players?.sample || []).map((p) => p.name).filter((n) => /^[A-Za-z0-9_]{1,16}$/.test(n)),
          },
          favicon: typeof json.favicon === "string" && json.favicon.startsWith("data:image/png;base64,") ? json.favicon : null,
        });
      } catch (e) {
        fail(e);
      }
    });
  });
}

module.exports = { ping, plainText, varint, readVarint };
