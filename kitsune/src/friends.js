"use strict";
// Friends list, stored locally. A friend can have a "usual server": Kitsune pings it to show whether
// the server is up and whether your friend appears in its player list.
const fs = require("fs");
const fsp = fs.promises;
const path = require("path");
const { ping } = require("./ping");

const NAME = /^[A-Za-z0-9_]{3,16}$/;
const SERVER = /^[A-Za-z0-9.\-[\]:]{1,255}$/;

class Friends {
  constructor(root, pingFn = ping) {
    this.file = path.join(root, "friends.json");
    this.ping = pingFn;
    try {
      this.list = JSON.parse(fs.readFileSync(this.file, "utf8"));
    } catch {
      this.list = [];
    }
  }

  async save() {
    await fsp.mkdir(path.dirname(this.file), { recursive: true });
    await fsp.writeFile(this.file, JSON.stringify(this.list, null, 2));
  }

  async add({ name, server = "", note = "" }) {
    name = String(name || "").trim();
    server = String(server || "").trim();
    if (!NAME.test(name)) throw new Error("Friend names are Minecraft usernames: 3-16 letters, numbers or _");
    if (server && !SERVER.test(server)) throw new Error("That server address doesn't look right");
    if (this.list.some((f) => f.name.toLowerCase() === name.toLowerCase())) throw new Error(`${name} is already your friend`);
    const friend = { name, server, note: String(note).slice(0, 200), addedAt: new Date().toISOString() };
    this.list.push(friend);
    await this.save();
    return friend;
  }

  async update(name, changes) {
    const f = this.list.find((x) => x.name.toLowerCase() === String(name).toLowerCase());
    if (!f) throw new Error("No such friend");
    if (changes.server != null) {
      const server = String(changes.server).trim();
      if (server && !SERVER.test(server)) throw new Error("That server address doesn't look right");
      f.server = server;
    }
    if (changes.note != null) f.note = String(changes.note).slice(0, 200);
    await this.save();
    return f;
  }

  async remove(name) {
    this.list = this.list.filter((f) => f.name.toLowerCase() !== String(name).toLowerCase());
    await this.save();
  }

  /**
   * Pings each distinct server once. status per friend:
   *   "online"   server lists them as playing
   *   "server-up" server is up but doesn't show them (or hides its player list)
   *   "offline"  server is down / unreachable
   *   "unknown"  no server set
   */
  async presence() {
    const servers = [...new Set(this.list.map((f) => f.server).filter(Boolean))];
    const results = new Map();
    await Promise.all(
      servers.map(async (s) => {
        try {
          results.set(s, await this.ping(s));
        } catch (e) {
          results.set(s, { online: false, error: e.message });
        }
      }),
    );
    return this.list.map((f) => {
      const r = f.server ? results.get(f.server) : null;
      let status = "unknown";
      if (r && !r.online) status = "offline";
      else if (r) status = r.players.sample.some((n) => n.toLowerCase() === f.name.toLowerCase()) ? "online" : "server-up";
      return {
        ...f,
        status,
        serverInfo: r && r.online ? { motd: r.motd, version: r.version, players: r.players, latency: r.latency } : null,
        error: r?.error || null,
      };
    });
  }
}

module.exports = { Friends };
