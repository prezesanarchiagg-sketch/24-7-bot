"use strict";
// Platform detection and Mojang "rules" evaluation (used by libraries and arguments).
const os = require("os");

function currentPlatform() {
  const osName =
    process.platform === "win32" ? "windows" : process.platform === "darwin" ? "osx" : "linux";
  return { os: osName, arch: process.arch, release: os.release() };
}

function ruleMatches(rule, features, plat) {
  if (rule.os) {
    if (rule.os.name && rule.os.name !== plat.os) return false;
    if (rule.os.arch) {
      const want = rule.os.arch;
      const ok = want === "x86" ? plat.arch === "ia32" : want === plat.arch;
      if (!ok) return false;
    }
    if (rule.os.version) {
      try {
        if (!new RegExp(rule.os.version).test(plat.release)) return false;
      } catch {
        return false;
      }
    }
  }
  if (rule.features) {
    for (const [key, want] of Object.entries(rule.features)) {
      if (Boolean(features[key]) !== want) return false;
    }
  }
  return true;
}

/** Mojang semantics: no rules = allowed; otherwise the last matching rule decides, default disallow. */
function rulesAllow(rules, features = {}, plat = currentPlatform()) {
  if (!rules || rules.length === 0) return true;
  let allowed = false;
  for (const rule of rules) {
    if (ruleMatches(rule, features, plat)) allowed = rule.action === "allow";
  }
  return allowed;
}

/** Key used by Mojang's Java runtime manifest. */
function runtimeKey(plat = currentPlatform()) {
  if (plat.os === "windows") {
    return plat.arch === "arm64" ? "windows-arm64" : plat.arch === "ia32" ? "windows-x86" : "windows-x64";
  }
  if (plat.os === "osx") return plat.arch === "arm64" ? "mac-os-arm64" : "mac-os";
  return plat.arch === "ia32" ? "linux-i386" : "linux";
}

module.exports = { currentPlatform, rulesAllow, runtimeKey };
