"use strict";

/**
 * CodMaster – polski bot Discord dla serwera klanowego.
 *
 *  • /setup            – buduje cały polski serwer (role, kategorie, kanały, regulamin, panel weryfikacji)
 *  • Rekrutacja        – kandydat wypełnia podanie, dowództwo klanu klika „Akceptuj” lub „Odrzuć”
 *  • 24/7              – serwer HTTP + self-ping (Render / Replit / UptimeRobot), status zawsze „online”
 *
 * Wymagane zmienne środowiskowe:  DISCORD_TOKEN
 * Opcjonalne:                     PORT, RENDER_EXTERNAL_URL (lub SELF_PING_URL), BOT_NAME
 */

const fs = require("fs");
const path = require("path");
const express = require("express");
const {
  Client,
  GatewayIntentBits,
  Partials,
  ActivityType,
  PermissionFlagsBits,
  ChannelType,
  EmbedBuilder,
  ActionRowBuilder,
  ButtonBuilder,
  ButtonStyle,
  ModalBuilder,
  TextInputBuilder,
  TextInputStyle,
  SlashCommandBuilder,
  MessageFlags,
  PermissionsBitField,
  GuildVerificationLevel,
  GuildExplicitContentFilter,
  GuildDefaultMessageNotifications,
  AutoModerationRuleEventType,
  AutoModerationRuleTriggerType,
  AutoModerationRuleKeywordPresetType,
  AutoModerationActionType,
} = require("discord.js");

const TOKEN = process.env.DISCORD_TOKEN;
const BOT_NAME = process.env.BOT_NAME || "codmaster";
const AVATAR_PATH = path.join(__dirname, "assets", "avatar.png");
const COLOR = { main: 0x8b5cf6, ok: 0x22c55e, bad: 0xef4444, wait: 0xf59e0b };

if (!TOKEN) {
  console.error("❌ Brak DISCORD_TOKEN w zmiennych środowiskowych. Zobacz discord-bot/README.md");
  process.exit(1);
}

// ============================================================
// UKŁAD SERWERA
// ============================================================
const ROLES = {
  owner: { name: "👑 Lider Klanu", old: ["👑 Właściciel"], color: 0xfacc15, hoist: true, perms: [PermissionFlagsBits.Administrator] },
  admin: { name: "🛡️ Zastępca Lidera", old: ["🛡️ Administracja"], color: 0xef4444, hoist: true, perms: [PermissionFlagsBits.Administrator] },
  mod: {
    name: "⚔️ Oficer",
    old: ["🔨 Moderator"],
    color: 0x3b82f6,
    hoist: true,
    perms: [
      PermissionFlagsBits.ManageMessages,
      PermissionFlagsBits.KickMembers,
      PermissionFlagsBits.ModerateMembers,
      PermissionFlagsBits.ManageRoles,
      PermissionFlagsBits.MoveMembers,
      PermissionFlagsBits.MuteMembers,
    ],
  },
  vip: { name: "💎 Weteran", old: ["💎 VIP"], color: 0xa855f7, hoist: true, perms: [] },
  guest: { name: "🤝 Gość Klanu", color: 0x14b8a6, hoist: true, perms: [] },
  verified: { name: "🏴‍☠️ Członek Klanu", old: ["✅ Zweryfikowany"], color: 0x22c55e, hoist: true, perms: [PermissionFlagsBits.CreateInstantInvite] },
  unverified: { name: "⏳ Kandydat", old: ["⏳ Niezweryfikowany"], color: 0x6b7280, hoist: false, perms: [] },
};

// access: "verify" = tylko kandydaci | "public" = członkowie + goście (czat i głosowe)
//         "clan" = tylko członkowie (plany/taktyka) | "readonly" = członkowie + goście bez pisania | "staff" = dowództwo
// old = stare nazwy (z poprzedniej wersji) – kanał zostanie przemianowany zamiast tworzenia nowego
const LAYOUT = [
  {
    name: "🔐 REKRUTACJA",
    old: ["🔐 WERYFIKACJA"],
    access: "verify",
    channels: [{ key: "verify", name: "📝・rekrutacja", old: ["✅・weryfikacja"], topic: "Chcesz dołączyć do klanu? Kliknij przycisk i wyślij podanie!" }],
  },
  {
    name: "📌 INFORMACJE",
    access: "readonly",
    channels: [
      { key: "rules", name: "📜・regulamin-klanu", old: ["📜・regulamin"], topic: "Zasady klanu – obowiązują każdego członka." },
      { key: "announcements", name: "📢・ogłoszenia", topic: "Najważniejsze informacje od dowództwa klanu." },
      { key: "welcome", name: "👋・nowi-członkowie", old: ["👋・powitania"], topic: "Witamy nowych członków klanu!" },
      { key: "events", name: "🏆・turnieje-i-eventy", old: ["🎉・eventy"], topic: "Turnieje, wojny klanów, eventy i konkursy." },
    ],
  },
  {
    name: "💬 OGÓLNE",
    access: "public",
    channels: [
      { key: "general", name: "💬・czat-klanu", old: ["💬・czat-ogólny"], topic: "Główny czat klanu. Szanujemy się! 🏴‍☠️", slowmode: 3 },
      { key: "media", name: "🖼️・media", topic: "Zdjęcia, filmiki, screeny.", slowmode: 5 },
      { key: "memes", name: "😂・memy", topic: "Najlepsze memy w klanie.", slowmode: 5 },
      { key: "suggestions", name: "💡・propozycje", topic: "Twoje pomysły dla klanu." },
      { key: "commands", name: "🤖・komendy", topic: "Tu używaj komend botów." },
    ],
  },
  {
    name: "⚔️ KLAN",
    old: ["⚔️ UNSTABLE SMP"],
    access: "clan",
    channels: [
      { key: "wars", name: "⚔️・wojny-klanów", old: ["⚔️・unstable-smp"], topic: "Wojny i mecze z innymi klanami – zapisy i wyniki." },
      { key: "tactics", name: "🎯・taktyka", topic: "Strategie, ustawienia i plany na mecze." },
      { key: "team", name: "🤝・szukam-składu", old: ["🤝・szukam-ekipy"], topic: "Szukasz kogoś do gry? Pisz tutaj!" },
      { key: "trainings", name: "📅・treningi", topic: "Terminy treningów klanowych." },
      { key: "clips", name: "🎬・klipy", topic: "Wasze najlepsze akcje i klipy." },
      { key: "achievements", name: "🏅・osiągnięcia", topic: "Wygrane, rekordy i sukcesy klanu." },
    ],
  },
  {
    name: "🔊 KANAŁY GŁOSOWE",
    access: "public",
    channels: [
      { name: "🍻 Kajuta Klanu", old: ["🔊 Pogadanki"], voice: true },
      { name: "⚔️ Wojna #1", old: ["🎮 Granie #1"], voice: true },
      { name: "⚔️ Wojna #2", old: ["🎮 Granie #2"], voice: true },
      { name: "🎯 Trening", voice: true },
      { name: "🎵 Muzyka", voice: true },
      { name: "💤 AFK", voice: true },
    ],
  },
  {
    name: "🛡️ DOWÓDZTWO",
    old: ["🛡️ ADMINISTRACJA"],
    access: "staff",
    channels: [
      { key: "applications", name: "📥・podania-do-klanu", old: ["📥・podania-weryfikacja"], topic: "Podania kandydatów – akceptuj lub odrzucaj." },
      { key: "staffchat", name: "🛠️・narady-dowództwa", old: ["🛠️・admin-czat"], topic: "Czat dowództwa klanu." },
      { key: "logs", name: "📝・logi", topic: "Logi bota CodMaster." },
    ],
  },
];

const RULES = [
  "**1.** Szanuj każdego członka klanu – zero hejtu, rasizmu i obrażania.",
  "**2.** Klan to drużyna – wspieramy się w grze i poza nią. 🏴‍☠️",
  "**3.** Nie obrażamy innych klanów publicznie – nie przynosimy wstydu naszej nazwie.",
  "**4.** Obecność na wojnach klanów i treningach jest mile widziana – jeśli nie możesz, daj znać.",
  "**5.** Cheaty, boosting i oszukiwanie = natychmiastowe wyrzucenie z klanu.",
  "**6.** Zakaz spamu, floodu i reklamowania innych serwerów/klanów.",
  "**7.** Treści NSFW, drastyczne i nielegalne są surowo zabronione.",
  "**8.** Decyzje 👑 Lidera i 🛡️ Zastępców są ostateczne. Problem? Napisz do dowództwa.",
  "**9.** Przestrzegaj [Warunków korzystania z Discorda](https://discord.com/terms).",
];

// ============================================================
// POMOCNICZE
// ============================================================
const findRole = (guild, key) =>
  guild.roles.cache.find((r) => r.name === ROLES[key].name) ||
  guild.roles.cache.find((r) => (ROLES[key].old || []).includes(r.name));
const findChannel = (guild, key) => {
  for (const cat of LAYOUT) {
    const ch = cat.channels.find((c) => c.key === key);
    if (ch) {
      const names = [ch.name, ...(ch.old || [])];
      return guild.channels.cache.find((c) => names.includes(c.name) && c.type === ChannelType.GuildText);
    }
  }
  return null;
};

function isStaff(member) {
  if (!member) return false;
  if (member.permissions.has(PermissionFlagsBits.Administrator)) return true;
  if (member.permissions.has(PermissionFlagsBits.ManageRoles)) return true;
  return ["owner", "admin", "mod"].some((k) => { const role = findRole(member.guild, k); return role && member.roles.cache.has(role.id); });
}

async function log(guild, text) {
  console.log(`[${guild.name}] ${text}`);
  const ch = findChannel(guild, "logs");
  if (ch) await ch.send({ embeds: [new EmbedBuilder().setColor(COLOR.main).setDescription(text).setTimestamp()] }).catch(() => {});
}

// ============================================================
// EMBEDY / PANELE
// ============================================================
function rulesMessage(guild) {
  return {
    embeds: [
      new EmbedBuilder()
        .setColor(COLOR.main)
        .setTitle(`📜 Regulamin klanu ${guild.name}`)
        .setDescription(RULES.join("\n\n"))
        .setThumbnail(guild.iconURL() || null)
        .setFooter({ text: "Nieznajomość regulaminu nie zwalnia z jego przestrzegania • CodMaster" }),
    ],
  };
}

function verifyPanel(guild) {
  return {
    embeds: [
      new EmbedBuilder()
        .setColor(COLOR.main)
        .setTitle("🏴‍☠️ Rekrutacja do klanu")
        .setDescription(
          [
            `Ahoj! Witaj na serwerze klanu **${guild.name}**! ⚔️`,
            "",
            "Chcesz zostać jednym z nas?",
            "**1.** Kliknij **🏴‍☠️ Dołącz do klanu** poniżej",
            "**2.** Wypełnij podanie",
            "**3.** Poczekaj, aż **dowództwo klanu** je zaakceptuje",
            "",
            "📩 Dostaniesz prywatną wiadomość z decyzją (włącz DM od członków serwera).",
          ].join("\n")
        )
        .setThumbnail(guild.iconURL() || null)
        .setFooter({ text: "CodMaster • rekrutacja" }),
    ],
    components: [
      new ActionRowBuilder().addComponents(
        new ButtonBuilder().setCustomId("verify:start").setLabel("Dołącz do klanu").setEmoji("🏴‍☠️").setStyle(ButtonStyle.Success)
      ),
    ],
  };
}

function verifyModal() {
  const input = (id, label, style, placeholder, required = true, max = 200) =>
    new ActionRowBuilder().addComponents(
      new TextInputBuilder()
        .setCustomId(id)
        .setLabel(label)
        .setStyle(style)
        .setPlaceholder(placeholder)
        .setRequired(required)
        .setMaxLength(max)
    );
  return new ModalBuilder()
    .setCustomId("verify:form")
    .setTitle("Podanie do klanu")
    .addComponents(
      input("nick", "Twój nick w grze", TextInputStyle.Short, "np. Kapitan123", true, 32),
      input("age", "Ile masz lat?", TextInputStyle.Short, "np. 15", true, 3),
      input("games", "W jakie gry grasz najczęściej?", TextInputStyle.Short, "np. Minecraft, CS2, Fortnite", true, 100),
      input("source", "Skąd wiesz o klanie?", TextInputStyle.Short, "np. od kolegi, YouTube, TikTok", true, 100),
      input("why", "Dlaczego chcesz dołączyć do klanu?", TextInputStyle.Paragraph, "Napisz kilka słów o sobie i co wniesiesz do klanu", true, 500)
    );
}

// ============================================================
// BEZPIECZEŃSTWO
// ============================================================
// @everyone dostaje tylko podstawowe uprawnienia – resztę dają kanały i role
const SAFE_EVERYONE = [
  PermissionFlagsBits.ViewChannel,
  PermissionFlagsBits.ChangeNickname,
  PermissionFlagsBits.SendMessages,
  PermissionFlagsBits.SendMessagesInThreads,
  PermissionFlagsBits.EmbedLinks,
  PermissionFlagsBits.AttachFiles,
  PermissionFlagsBits.AddReactions,
  PermissionFlagsBits.UseExternalEmojis,
  PermissionFlagsBits.UseExternalStickers,
  PermissionFlagsBits.ReadMessageHistory,
  PermissionFlagsBits.UseApplicationCommands,
  PermissionFlagsBits.Connect,
  PermissionFlagsBits.Speak,
  PermissionFlagsBits.Stream,
  PermissionFlagsBits.UseVAD,
];

const AUTOMOD_PREFIX = "🛡️ CodMaster";

async function applySafety(guild, r) {
  const steps = [];
  try {
    await guild.edit({
      verificationLevel: GuildVerificationLevel.High, // konto z mailem, >5 min na Discordzie, >10 min na serwerze
      explicitContentFilter: GuildExplicitContentFilter.AllMembers, // skanuj media wszystkich
      defaultMessageNotifications: GuildDefaultMessageNotifications.OnlyMentions,
      reason: "CodMaster – bezpieczeństwo",
    });
    steps.push("🔒 Weryfikacja: wysoka • filtr mediów: wszyscy • powiadomienia: tylko @wzmianki");
  } catch (e) {
    steps.push(`⚠️ Ustawienia serwera: ${e.message}`);
  }

  try {
    await guild.roles.everyone.setPermissions(SAFE_EVERYONE, "CodMaster – bezpieczne @everyone");
    steps.push("🔒 @everyone: bez @everyone/@here, bez zaproszeń, bez uprawnień administracyjnych");
  } catch (e) {
    steps.push(`⚠️ @everyone: ${e.message}`);
  }

  // AutoMod (wbudowany w Discorda – działa nawet gdy bot jest offline)
  try {
    const logs = findChannel(guild, "logs");
    const exemptRoles = [r.owner.id, r.admin.id, r.mod.id];
    const alert = logs ? [{ type: AutoModerationActionType.SendAlertMessage, metadata: { channel: logs.id } }] : [];
    const block = (msg) => ({ type: AutoModerationActionType.BlockMessage, metadata: { customMessage: msg } });
    const rules = [
      {
        name: `${AUTOMOD_PREFIX} • wulgaryzmy i obelgi`,
        triggerType: AutoModerationRuleTriggerType.KeywordPreset,
        triggerMetadata: {
          presets: [
            AutoModerationRuleKeywordPresetType.Profanity,
            AutoModerationRuleKeywordPresetType.SexualContent,
            AutoModerationRuleKeywordPresetType.Slurs,
          ],
        },
        actions: [block("Ta wiadomość łamie regulamin klanu 🏴‍☠️"), ...alert],
      },
      {
        name: `${AUTOMOD_PREFIX} • spam`,
        triggerType: AutoModerationRuleTriggerType.Spam,
        actions: [block("Wykryto spam."), ...alert],
      },
      {
        name: `${AUTOMOD_PREFIX} • masowe oznaczanie`,
        triggerType: AutoModerationRuleTriggerType.MentionSpam,
        triggerMetadata: { mentionTotalLimit: 5, mentionRaidProtectionEnabled: true },
        actions: [
          block("Za dużo oznaczeń w jednej wiadomości."),
          { type: AutoModerationActionType.Timeout, metadata: { durationSeconds: 600 } },
          ...alert,
        ],
      },
      {
        name: `${AUTOMOD_PREFIX} • zaproszenia i scam`,
        triggerType: AutoModerationRuleTriggerType.Keyword,
        triggerMetadata: {
          regexPatterns: [
            "(discord\\.gg|discord(app)?\\.com/invite|dsc\\.gg)/\\S+",
            "d[i1l]s?c[o0]r?d[^\\s.]*\\.(gift|gifts|cc|ru|xyz|click|link)",
            "steam[^\\s.]*\\.(ru|cc|xyz|click|gift)",
          ],
          keywordFilter: ["free nitro", "darmowe nitro", "nitro za darmo", "nitro gratis"],
        },
        actions: [block("Linki zaproszeń i podejrzane linki są zablokowane."), ...alert],
      },
    ];
    const existing = await guild.autoModerationRules.fetch();
    let made = 0;
    for (const rule of rules) {
      const payload = {
        ...rule,
        eventType: AutoModerationRuleEventType.MessageSend,
        enabled: true,
        exemptRoles,
        reason: "CodMaster – bezpieczeństwo",
      };
      const old = existing.find((x) => x.name === rule.name);
      if (old) await old.edit(payload);
      else {
        await guild.autoModerationRules.create(payload);
        made++;
      }
    }
    steps.push(`🤖 AutoMod: ${rules.length} reguły aktywne (nowe: ${made}) – alerty na #📝・logi`);
  } catch (e) {
    steps.push(`⚠️ AutoMod: ${e.message}`);
  }
  return steps;
}

// ============================================================
// NAKLEJKI I EMOJI Z KOTAMI 🐱
// ============================================================
const STICKERS = [
  { file: "bleee", name: "Bleee", desc: "Kot pokazuje język" },
  { file: "szok", name: "Szok", desc: "Kot w szoku" },
  { file: "mlem", name: "Mlem", desc: "Mlem mlem" },
  { file: "aaaa", name: "AAAAA", desc: "Kot krzyczy" },
  { file: "co_ty_gadasz", name: "Co ty gadasz", desc: "Kot nie dowierza" },
];

async function ensureExpressions(guild) {
  const steps = [];
  const dir = path.join(__dirname, "assets");
  // limity zależą od poziomu boostów
  const stickerLimit = [5, 15, 30, 60][guild.premiumTier] ?? 5;
  try {
    const have = await guild.stickers.fetch();
    let added = 0;
    for (const st of STICKERS) {
      if (have.some((x) => x.name === st.name)) continue;
      if (have.size + added >= stickerLimit) break;
      const file = path.join(dir, "stickers", `${st.file}.png`);
      if (!fs.existsSync(file)) continue;
      await guild.stickers.create({ file, name: st.name, tags: "cat", description: st.desc, reason: "CodMaster – kocie naklejki" });
      added++;
    }
    steps.push(`🐱 Naklejki z kotami: dodano ${added}`);
  } catch (e) {
    steps.push(`⚠️ Naklejki: ${e.message}`);
  }
  try {
    const have = await guild.emojis.fetch();
    let added = 0;
    const emojiDir = path.join(dir, "emojis");
    for (const f of fs.existsSync(emojiDir) ? fs.readdirSync(emojiDir) : []) {
      if (!f.endsWith(".png")) continue;
      const name = "kot_" + f.replace(/\.png$/, "");
      if (have.some((x) => x.name === name)) continue;
      await guild.emojis.create({ attachment: path.join(emojiDir, f), name, reason: "CodMaster – kocie emoji" });
      added++;
    }
    steps.push(`😹 Emoji z kotami: dodano ${added}`);
  } catch (e) {
    steps.push(`⚠️ Emoji: ${e.message}`);
  }
  return steps;
}

// ============================================================
// /setup – BUDOWA SERWERA
// ============================================================
async function ensureRole(guild, key) {
  const def = ROLES[key];
  let role = findRole(guild, key) || guild.roles.cache.find((r) => (def.old || []).includes(r.name));
  if (role && role.name !== def.name) await role.setName(def.name, "CodMaster – motyw klanowy").catch(() => {});
  if (role && role.permissions.bitfield !== new PermissionsBitField(def.perms).bitfield)
    await role.setPermissions(def.perms, "CodMaster – bezpieczne uprawnienia").catch(() => {});
  if (!role) {
    role = await guild.roles.create({
      name: def.name,
      colors: { primaryColor: def.color },
      hoist: def.hoist,
      permissions: def.perms,
      mentionable: key !== "unverified",
      reason: "CodMaster /setup",
    });
  }
  return role;
}

function overwritesFor(access, guild, r) {
  const V = PermissionFlagsBits.ViewChannel;
  const S = PermissionFlagsBits.SendMessages;
  const C = PermissionFlagsBits.Connect;
  const everyone = guild.roles.everyone.id;
  const me = guild.members.me.id;
  const bot = { id: me, allow: [V, S, C, PermissionFlagsBits.EmbedLinks, PermissionFlagsBits.ManageMessages] };
  switch (access) {
    case "verify":
      return [
        { id: everyone, allow: [V], deny: [S, PermissionFlagsBits.AddReactions] },
        { id: r.verified.id, deny: [V] },
        { id: r.guest.id, deny: [V] },
        { id: r.admin.id, allow: [V] },
        bot,
      ];
    case "readonly":
      return [
        { id: everyone, deny: [V, S] },
        { id: r.verified.id, allow: [V], deny: [S] },
        { id: r.guest.id, allow: [V], deny: [S] },
        { id: r.mod.id, allow: [V, S] },
        bot,
      ];
    case "public":
      return [
        { id: everyone, deny: [V] },
        { id: r.verified.id, allow: [V, S, C] },
        { id: r.guest.id, allow: [V, S, C, PermissionFlagsBits.Speak] },
        bot,
      ];
    case "clan":
      return [
        { id: everyone, deny: [V] },
        { id: r.guest.id, deny: [V] },
        { id: r.verified.id, allow: [V, S, C] },
        bot,
      ];
    case "staff":
      return [
        { id: everyone, deny: [V] },
        { id: r.admin.id, allow: [V, S] },
        { id: r.mod.id, allow: [V, S] },
        bot,
      ];
  }
}

async function runSetup(guild, wipe) {
  const steps = [];
  await guild.channels.fetch();
  await guild.roles.fetch();

  // Role (od najniższej)
  const r = {};
  for (const key of ["unverified", "guest", "verified", "vip", "mod", "admin", "owner"]) r[key] = await ensureRole(guild, key);
  steps.push("✅ Role utworzone");

  // Ustaw kolejność ról tuż pod rolą bota
  try {
    // od dołu: Kandydat = 1 … Lider = 6 (pozycje z cache bywają zdublowane, więc ustawiamy jawnie)
    const order = ["unverified", "guest", "verified", "vip", "mod", "admin", "owner"];
    await guild.roles.setPositions(order.map((k, i) => ({ role: r[k].id, position: i + 1 })));
  } catch {
    steps.push("⚠️ Nie udało się ustawić kolejności ról – przeciągnij rolę bota na samą górę");
  }

  const ourNames = new Set(LAYOUT.flatMap((c) => [c.name, ...(c.old || []), ...c.channels.flatMap((ch) => [ch.name, ...(ch.old || [])])]));
  if (wipe) {
    let removed = 0;
    for (const ch of [...guild.channels.cache.values()]) {
      if (ourNames.has(ch.name)) continue;
      if (ch.id === guild.rulesChannelId || ch.id === guild.publicUpdatesChannelId) continue; // wymagane przez Community
      await ch.delete("CodMaster /setup – czyszczenie").then(() => removed++).catch(() => {});
    }
    steps.push(`🧹 Usunięto stare kanały: ${removed}`);
  }

  // Kategorie i kanały
  for (const [pos, cat] of LAYOUT.entries()) {
    const perms = overwritesFor(cat.access, guild, r);
    const catNames = [cat.name, ...(cat.old || [])];
    let category = guild.channels.cache.find((c) => c.type === ChannelType.GuildCategory && catNames.includes(c.name));
    if (category && category.name !== cat.name) await category.setName(cat.name).catch(() => {});
    if (!category) {
      category = await guild.channels.create({ name: cat.name, type: ChannelType.GuildCategory, permissionOverwrites: perms, position: pos });
    } else {
      await category.permissionOverwrites.set(perms);
      await category.setPosition(pos).catch(() => {});
    }
    for (const def of cat.channels) {
      const type = def.voice ? ChannelType.GuildVoice : ChannelType.GuildText;
      const names = [def.name, ...(def.old || [])];
      let ch = guild.channels.cache.find((c) => names.includes(c.name) && c.type === type);
      if (ch && ch.name !== def.name) await ch.setName(def.name).catch(() => {});
      if (ch && def.topic && ch.topic !== def.topic) await ch.setTopic(def.topic).catch(() => {});
      if (!ch) {
        ch = await guild.channels.create({ name: def.name, type, parent: category.id, topic: def.topic, permissionOverwrites: perms });
      } else {
        await ch.setParent(category.id, { lockPermissions: true }).catch(() => {});
      }
      if (!def.voice && (ch.rateLimitPerUser || 0) !== (def.slowmode || 0)) await ch.setRateLimitPerUser(def.slowmode || 0).catch(() => {});
    }
  }
  await guild.channels.fetch();
  steps.push("✅ Kategorie i kanały gotowe");

  steps.push(...(await applySafety(guild, r)));
  steps.push(...(await ensureExpressions(guild)));

  // Regulamin + panel weryfikacji (czyść stare wiadomości bota i wyślij świeże)
  const repost = async (key, payload) => {
    const ch = findChannel(guild, key);
    if (!ch) return;
    const msgs = await ch.messages.fetch({ limit: 50 }).catch(() => null);
    if (msgs) for (const m of msgs.filter((m) => m.author.id === guild.client.user.id).values()) await m.delete().catch(() => {});
    await ch.send(payload);
  };
  await repost("rules", rulesMessage(guild));
  await repost("verify", verifyPanel(guild));
  steps.push("✅ Regulamin i panel weryfikacji wysłane");

  // Nadaj rolę „Niezweryfikowany” obecnym członkom bez roli zweryfikowanej
  let tagged = 0;
  try {
    const members = await guild.members.fetch();
    for (const m of members.values()) {
      if (m.user.bot) continue;
      if (isStaff(m) && !m.roles.cache.has(r.verified.id)) await m.roles.add(r.verified).catch(() => {});
      else if (!m.roles.cache.has(r.verified.id) && !m.roles.cache.has(r.guest.id) && !m.roles.cache.has(r.unverified.id)) {
        await m.roles.add(r.unverified).then(() => tagged++).catch(() => {});
      }
    }
    steps.push(`✅ Członkowie bez weryfikacji oznaczeni: ${tagged}`);
  } catch {
    steps.push("⚠️ Nie mogę pobrać członków – włącz **Server Members Intent** w Developer Portal");
  }

  await log(guild, "🛠️ Serwer został skonfigurowany komendą `/setup`.");
  return steps;
}

// ============================================================
// KOMENDY
// ============================================================
const commands = [
  new SlashCommandBuilder()
    .setName("setup")
    .setDescription("Zbuduj polski serwer: role, kanały, regulamin i weryfikację")
    .addBooleanOption((o) => o.setName("usun_stare").setDescription("UWAGA: usuń wszystkie inne kanały przed budową").setRequired(false))
    .setDefaultMemberPermissions(PermissionFlagsBits.Administrator),
  new SlashCommandBuilder()
    .setName("panel")
    .setDescription("Wyślij ponownie panel weryfikacji na tym kanale")
    .setDefaultMemberPermissions(PermissionFlagsBits.Administrator),
  new SlashCommandBuilder()
    .setName("regulamin")
    .setDescription("Wyślij regulamin na tym kanale")
    .setDefaultMemberPermissions(PermissionFlagsBits.Administrator),
  new SlashCommandBuilder()
    .setName("ogloszenie")
    .setDescription("Wyślij ładne ogłoszenie na #ogłoszenia")
    .addStringOption((o) => o.setName("tytul").setDescription("Tytuł").setRequired(true).setMaxLength(200))
    .addStringOption((o) => o.setName("tresc").setDescription("Treść (\\n = nowa linia)").setRequired(true).setMaxLength(3500))
    .addBooleanOption((o) => o.setName("ping").setDescription("Oznacz @everyone").setRequired(false))
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageGuild),
  new SlashCommandBuilder()
    .setName("weryfikuj")
    .setDescription("Ręcznie zweryfikuj użytkownika")
    .addUserOption((o) => o.setName("uzytkownik").setDescription("Kogo zweryfikować").setRequired(true))
    .addStringOption((o) =>
      o
        .setName("jako")
        .setDescription("Członek klanu (widzi plany) czy gość (tylko czat i głosowe)")
        .setRequired(false)
        .addChoices({ name: "🏴‍☠️ Członek Klanu", value: "member" }, { name: "🤝 Gość Klanu", value: "guest" })
    )
    .setDefaultMemberPermissions(PermissionFlagsBits.ManageRoles),
  new SlashCommandBuilder().setName("ping").setDescription("Sprawdź czy bot żyje"),
].map((c) => c.toJSON());

// ============================================================
// WERYFIKACJA
// ============================================================
const pending = new Set(); // userId oczekujących podań (w pamięci)

// as = "member" (pełny dostęp, widzi plany klanu) | "guest" (czat i głosowe, bez kategorii ⚔️ KLAN)
async function approve(guild, userId, staffUser, as = "member") {
  const member = await guild.members.fetch(userId).catch(() => null);
  if (!member) return "❌ Ten użytkownik opuścił serwer.";
  const verified = findRole(guild, "verified");
  const guest = findRole(guild, "guest");
  const unverified = findRole(guild, "unverified");
  if (!verified || !guest) return "❌ Brak roli – użyj najpierw `/setup`.";
  const isGuest = as === "guest";
  const give = isGuest ? guest : verified;
  const take = isGuest ? verified : guest;
  await member.roles.add(give, `Zaakceptowane (${isGuest ? "gość" : "członek"}) przez ${staffUser.tag}`);
  await member.roles.remove(take).catch(() => {});
  if (unverified) await member.roles.remove(unverified).catch(() => {});
  pending.delete(userId);

  member
    .send({
      embeds: [
        new EmbedBuilder()
          .setColor(COLOR.ok)
          .setTitle(isGuest ? "🤝 Witaj jako gość klanu!" : "🏴‍☠️ Witaj w klanie!")
          .setDescription(
            isGuest
              ? `Zostałeś przyjęty na serwer **${guild.name}** jako **gość**. Możesz pisać na czacie i wchodzić na kanały głosowe! 💬🔊`
              : `Twoje podanie do klanu **${guild.name}** zostało zaakceptowane. Witamy na pokładzie! ⚔️`
          ),
      ],
    })
    .catch(() => {});

  const welcome = findChannel(guild, "welcome");
  if (welcome) {
    await welcome
      .send({
        content: `${member}`,
        embeds: [
          new EmbedBuilder()
            .setColor(isGuest ? 0x14b8a6 : COLOR.main)
            .setTitle(isGuest ? "🤝 Nowy gość!" : "🏴‍☠️ Nowy członek klanu!")
            .setDescription(
              isGuest
                ? `Przywitajcie **${member.user.username}** – dołącza do nas jako gość! 👋`
                : `Witamy **${member.user.username}** w klanie **${guild.name}**! ⚔️\nJesteś naszym **${guild.memberCount}.** członkiem.`
            )
            .setThumbnail(member.user.displayAvatarURL()),
        ],
      })
      .catch(() => {});
  }
  await log(guild, `✅ ${member} przyjęty jako **${isGuest ? "🤝 Gość" : "🏴‍☠️ Członek"}** przez ${staffUser}.`);
  return null;
}

async function handleInteraction(i) {
  if (!i.inGuild()) return;
  const guild = i.guild;

  // ---------- Komendy ----------
  if (i.isChatInputCommand()) {
    switch (i.commandName) {
      case "ping":
        return i.reply({ content: `🏓 Pong! \`${i.client.ws.ping}ms\``, flags: MessageFlags.Ephemeral });

      case "setup": {
        await i.deferReply({ flags: MessageFlags.Ephemeral });
        try {
          const steps = await runSetup(guild, i.options.getBoolean("usun_stare") ?? false);
          return i.editReply({ content: `🎉 **Gotowe!**\n${steps.join("\n")}` }).catch(() => {});
        } catch (e) {
          console.error(e);
          return i.editReply({ content: `❌ Błąd: \`${e.message}\`\nUpewnij się, że bot ma uprawnienie **Administrator**, a jego rola jest **najwyżej** na liście ról.` }).catch(() => {});
        }
      }

      case "panel":
        await i.channel.send(verifyPanel(guild));
        return i.reply({ content: "✅ Panel wysłany.", flags: MessageFlags.Ephemeral });

      case "regulamin":
        await i.channel.send(rulesMessage(guild));
        return i.reply({ content: "✅ Regulamin wysłany.", flags: MessageFlags.Ephemeral });

      case "ogloszenie": {
        const ch = findChannel(guild, "announcements") || i.channel;
        await ch.send({
          content: i.options.getBoolean("ping") ? "@everyone" : undefined,
          allowedMentions: { parse: i.options.getBoolean("ping") ? ["everyone"] : [] },
          embeds: [
            new EmbedBuilder()
              .setColor(COLOR.main)
              .setTitle(`📢 ${i.options.getString("tytul")}`)
              .setDescription(i.options.getString("tresc").replace(/\\n/g, "\n"))
              .setFooter({ text: `Ogłoszenie od ${i.user.username}`, iconURL: i.user.displayAvatarURL() })
              .setTimestamp(),
          ],
        });
        return i.reply({ content: `✅ Wysłano na ${ch}.`, flags: MessageFlags.Ephemeral });
      }

      case "weryfikuj": {
        const as = i.options.getString("jako") || "member";
        const err = await approve(guild, i.options.getUser("uzytkownik").id, i.user, as);
        return i.reply({ content: err || `✅ Przyjęto jako ${as === "guest" ? "🤝 Gość" : "🏴‍☠️ Członek"}.`, flags: MessageFlags.Ephemeral });
      }
    }
    return;
  }

  // ---------- Przycisk „Dołącz do klanu” ----------
  if (i.isButton() && i.customId === "verify:start") {
    const verified = findRole(guild, "verified");
    if (verified && i.member.roles.cache.has(verified.id))
      return i.reply({ content: "🏴‍☠️ Jesteś już członkiem klanu!", flags: MessageFlags.Ephemeral });
    if (pending.has(i.user.id))
      return i.reply({ content: "⏳ Twoje podanie już czeka na decyzję dowództwa klanu. Cierpliwości!", flags: MessageFlags.Ephemeral });
    return i.showModal(verifyModal());
  }

  // ---------- Formularz wysłany ----------
  if (i.isModalSubmit() && i.customId === "verify:form") {
    const ch = findChannel(guild, "applications");
    if (!ch) return i.reply({ content: "❌ Rekrutacja nie jest skonfigurowana. Poproś lidera o `/setup`.", flags: MessageFlags.Ephemeral });
    const f = (id) => i.fields.getTextInputValue(id);
    const created = Math.floor(i.user.createdTimestamp / 1000);

    await ch.send({
      content: findRole(guild, "admin") ? `${findRole(guild, "admin")} nowe podanie!` : "Nowe podanie!",
      allowedMentions: { roles: findRole(guild, "admin") ? [findRole(guild, "admin").id] : [] },
      embeds: [
        new EmbedBuilder()
          .setColor(COLOR.wait)
          .setTitle("📥 Nowe podanie do klanu")
          .setAuthor({ name: i.user.tag, iconURL: i.user.displayAvatarURL() })
          .setThumbnail(i.user.displayAvatarURL())
          .addFields(
            { name: "👤 Użytkownik", value: `${i.user} (\`${i.user.id}\`)` },
            {
              name: "📅 Konto założone",
              value: `<t:${created}:R>${Date.now() - i.user.createdTimestamp < 7 * 864e5 ? "\n⚠️ **NOWE KONTO – uważaj!**" : ""}`,
              inline: true,
            },
            { name: "🎮 Nick", value: f("nick"), inline: true },
            { name: "🎂 Wiek", value: f("age"), inline: true },
            { name: "🕹️ Gry", value: f("games") },
            { name: "🔎 Skąd wie o klanie", value: f("source") },
            { name: "💬 Dlaczego chce dołączyć", value: f("why") },
            { name: "📌 Status", value: "⏳ Oczekuje na decyzję" }
          )
          .setTimestamp(),
      ],
      components: [
        new ActionRowBuilder().addComponents(
          new ButtonBuilder().setCustomId(`verify:approve:${i.user.id}`).setLabel("Członek").setEmoji("🏴‍☠️").setStyle(ButtonStyle.Success),
          new ButtonBuilder().setCustomId(`verify:guest:${i.user.id}`).setLabel("Gość").setEmoji("🤝").setStyle(ButtonStyle.Primary),
          new ButtonBuilder().setCustomId(`verify:reject:${i.user.id}`).setLabel("Odrzuć").setEmoji("❌").setStyle(ButtonStyle.Danger)
        ),
      ],
    });
    pending.add(i.user.id);
    return i.reply({
      content: "📨 **Podanie wysłane!** Dowództwo klanu wkrótce je sprawdzi. Dostaniesz wiadomość prywatną z decyzją.",
      flags: MessageFlags.Ephemeral,
    });
  }

  // ---------- Akceptuj / Odrzuć (tylko administracja) ----------
  if (i.isButton() && /^verify:(approve|guest|reject):\d+$/.test(i.customId)) {
    if (!isStaff(i.member)) return i.reply({ content: "⛔ Tylko dowództwo klanu może to zrobić.", flags: MessageFlags.Ephemeral });
    const [, action, userId] = i.customId.split(":");

    if (action === "reject") {
      return i.showModal(
        new ModalBuilder()
          .setCustomId(`verify:rejectreason:${userId}`)
          .setTitle("Odrzuć podanie")
          .addComponents(
            new ActionRowBuilder().addComponents(
              new TextInputBuilder()
                .setCustomId("reason")
                .setLabel("Powód odrzucenia")
                .setStyle(TextInputStyle.Paragraph)
                .setRequired(false)
                .setMaxLength(500)
                .setPlaceholder("np. podejrzane konto, brak informacji…")
            )
          )
      );
    }

    await i.deferUpdate();
    const as = action === "guest" ? "guest" : "member";
    const err = await approve(guild, userId, i.user, as);
    if (err) return i.followUp({ content: err, flags: MessageFlags.Ephemeral });
    const label = as === "guest" ? "🤝 Przyjęty jako gość" : "🏴‍☠️ Przyjęty jako członek";
    return i.editReply(closeApplication(i.message, as === "guest" ? 0x14b8a6 : COLOR.ok, `${label} przez ${i.user}`));
  }

  if (i.isModalSubmit() && i.customId.startsWith("verify:rejectreason:")) {
    if (!isStaff(i.member)) return i.reply({ content: "⛔ Tylko dowództwo klanu może to zrobić.", flags: MessageFlags.Ephemeral });
    const userId = i.customId.split(":")[2];
    const reason = i.fields.getTextInputValue("reason") || "Brak podanego powodu";
    pending.delete(userId);
    const user = await i.client.users.fetch(userId).catch(() => null);
    if (user) {
      user
        .send({
          embeds: [
            new EmbedBuilder()
              .setColor(COLOR.bad)
              .setTitle("❌ Podanie do klanu odrzucone")
              .setDescription(`Twoje podanie do klanu **${guild.name}** zostało odrzucone.\n**Powód:** ${reason}\n\nMożesz spróbować ponownie później.`),
          ],
        })
        .catch(() => {});
    }
    await log(guild, `❌ Podanie <@${userId}> odrzucone przez ${i.user}. Powód: ${reason}`);
    if (i.isFromMessage()) return i.update(closeApplication(i.message, COLOR.bad, `❌ Odrzucone przez ${i.user}\n**Powód:** ${reason}`));
    return i.reply({ content: "❌ Odrzucono.", flags: MessageFlags.Ephemeral });
  }
}

function closeApplication(message, color, status) {
  const old = message.embeds[0];
  const embed = EmbedBuilder.from(old).setColor(color);
  const fields = (old.fields || []).map((f) => (f.name === "📌 Status" ? { ...f, value: status } : f));
  embed.setFields(fields);
  const row = ActionRowBuilder.from(message.components[0]);
  row.components.forEach((b) => b.setDisabled(true));
  return { content: null, embeds: [embed], components: [row] };
}

// ============================================================
// KLIENT DISCORD
// ============================================================
const client = new Client({
  intents: [GatewayIntentBits.Guilds, GatewayIntentBits.GuildMembers],
  partials: [Partials.GuildMember],
  presence: {
    status: "online",
    activities: [{ name: "wojny klanów ⚔️", type: ActivityType.Competing }],
  },
});

const ACTIVITIES = [
  () => ({ name: "wojny klanów ⚔️", type: ActivityType.Competing }),
  () => ({ name: "nowe podania do klanu 📥", type: ActivityType.Watching }),
  () => ({ name: `${client.guilds.cache.reduce((a, g) => a + g.memberCount, 0)} członków klanu 🏴‍☠️`, type: ActivityType.Watching }),
  () => ({ name: "rozkazy Lidera 👑", type: ActivityType.Listening }),
];

client.once("clientReady", async () => {
  console.log(`✅ Zalogowano jako ${client.user.tag}`);

  // Nazwa i avatar (Discord limituje zmiany – robimy to tylko gdy trzeba)
  try {
    if (client.user.username.toLowerCase() !== BOT_NAME.toLowerCase()) await client.user.setUsername(BOT_NAME);
  } catch (e) {
    console.warn("⚠️ Nie udało się zmienić nazwy:", e.message);
  }
  try {
    if ((!client.user.avatar || process.env.FORCE_AVATAR === "1") && fs.existsSync(AVATAR_PATH)) {
      await client.user.setAvatar(AVATAR_PATH);
      console.log("🖼️ Ustawiono avatar");
    }
  } catch (e) {
    console.warn("⚠️ Nie udało się ustawić avatara:", e.message);
  }

  // Rejestracja komend na każdym serwerze (działają od razu)
  for (const guild of client.guilds.cache.values()) {
    await guild.commands.set(commands).catch((e) => console.error(`Komendy (${guild.name}):`, e.message));
  }
  console.log(`📝 Komendy zarejestrowane na ${client.guilds.cache.size} serwerach`);
  for (const guild of client.guilds.cache.values()) await autoSetup(guild);

  // Zawsze online + rotacja statusu
  let n = 0;
  const tick = () => client.user.setPresence({ status: "online", activities: [ACTIVITIES[n++ % ACTIVITIES.length]()] });
  tick();
  setInterval(tick, 30_000);
});

// Automatyczna budowa serwera, gdy bot pierwszy raz trafia na serwer bez weryfikacji
// (AUTO_SETUP=0 wyłącza). Nie usuwa żadnych istniejących kanałów.
async function autoSetup(guild) {
  if (process.env.AUTO_SETUP === "0") return;
  await guild.channels.fetch().catch(() => {});
  // FORCE_SETUP=1 – przebuduj układ przy starcie (np. po zmianie motywu)
  if (process.env.FORCE_SETUP !== "1" && findChannel(guild, "verify")) return;
  console.log(`🛠️ Auto-setup: ${guild.name}`);
  try {
    const steps = await runSetup(guild, false);
    console.log(steps.join("\n"));
  } catch (e) {
    console.error(`Auto-setup nieudany (${guild.name}):`, e.message);
  }
}

client.on("guildCreate", async (guild) => {
  console.log(`➕ Dodano do serwera: ${guild.name}`);
  await guild.commands.set(commands).catch(() => {});
  await autoSetup(guild);
});

client.on("guildMemberAdd", async (member) => {
  if (member.user.bot) return;
  const role = findRole(member.guild, "unverified");
  if (role) await member.roles.add(role, "Nowy członek – oczekuje weryfikacji").catch(() => {});
  await log(member.guild, `📥 ${member} dołączył(a) – czeka na weryfikację.`);
});

client.on("guildMemberRemove", (member) => {
  pending.delete(member.id);
  log(member.guild, `📤 **${member.user?.tag ?? member.id}** opuścił(a) serwer.`);
});

client.on("interactionCreate", (i) =>
  handleInteraction(i).catch((e) => {
    console.error("Błąd interakcji:", e);
    if (i.isRepliable() && !i.replied && !i.deferred)
      i.reply({ content: "❌ Coś poszło nie tak.", flags: MessageFlags.Ephemeral }).catch(() => {});
  })
);

client.on("error", (e) => console.error("Błąd klienta:", e));
client.on("shardDisconnect", () => console.warn("⚠️ Rozłączono – discord.js połączy się ponownie automatycznie"));
process.on("unhandledRejection", (e) => console.error("Unhandled:", e));

// ============================================================
// 24/7 – SERWER HTTP + SELF-PING
// ============================================================
const app = express();
const startedAt = Date.now();
app.get("/", (_req, res) =>
  res.json({
    bot: client.user?.tag ?? "łączenie…",
    online: client.isReady(),
    ping: client.ws.ping,
    serwery: client.guilds.cache.size,
    uptime_min: Math.floor((Date.now() - startedAt) / 60000),
  })
);
app.get("/health", (_req, res) => res.status(client.isReady() ? 200 : 503).send(client.isReady() ? "OK" : "NOT READY"));
const PORT = process.env.PORT || 3000;
app.listen(PORT, () => console.log(`🌐 Keep-alive na porcie ${PORT}`));

const SELF_URL = process.env.SELF_PING_URL || process.env.RENDER_EXTERNAL_URL;
if (SELF_URL) {
  setInterval(() => fetch(SELF_URL).catch(() => {}), 4 * 60 * 1000);
  console.log(`🔁 Self-ping: ${SELF_URL}`);
}

client.login(TOKEN);
