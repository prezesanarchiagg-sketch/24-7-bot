// Scary Baboon Discord bot: one run sets up and tidies the server, then exits.
// Safe to run again and again: it only creates what is missing, edits its own messages,
// and posts each update-log entry once. It never deletes channels, roles or messages.
//
// Needs the env var DISCORD_TOKEN (the bot's token). Optional: GUILD_ID (otherwise the first server the bot is in).
import { readFileSync } from 'node:fs';
import { fileURLToPath } from 'node:url';
import path from 'node:path';
import {
  Client, GatewayIntentBits, ChannelType, PermissionFlagsBits, EmbedBuilder,
  GuildScheduledEventEntityType, GuildScheduledEventPrivacyLevel, ActionRowBuilder, ButtonBuilder, ButtonStyle,
} from 'discord.js';

const here = path.dirname(fileURLToPath(import.meta.url));
const data = JSON.parse(readFileSync(path.join(here, '..', 'docs', 'updates.json'), 'utf8'));
const SITE = data.site;
const PLAY = SITE + 'play.html';
const THUMB = SITE + 'thumbnail.jpg';
const ICON = path.join(here, '..', 'mustard-halls', 'gorilla-hunt-icon.png');
const MUSTARD = 0xd6c55c, BLOOD = 0xc8261a, PINK = 0xff4f7a, GREEN = 0x1f6b35;

const token = process.env.DISCORD_TOKEN;
// the game used to be called Gorilla Hunt: messages posted under the old name still count as ours
const sameTag = (t, want) => !!t && (t === want || t === want.replace(/^Scary Baboon · /, 'Gorilla Hunt · '));
if (!token) { console.log('No DISCORD_TOKEN secret yet, nothing to do.'); process.exit(0); }

const RULES = [
  'No duping gold, items or Gorilla Tokens.',
  'No cheating, hacks, mods, exploits or editing your save.',
  'Found a bug that gives you an advantage? Report it in #bug-reports, don\'t use it.',
  'No promoting other games.',
  'Be respectful in chat and voice: no bullying, hate or harassment.',
  'Never share personal info, yours or anyone\'s.',
  'No spamming the chat or voice chat.',
  'No offensive names.',
  'Don\'t pretend to be the owner or Media.',
  'No trading items or accounts for real money.',
];
const DISCORD_RULES = [
  'Follow Discord\'s Terms of Service and Community Guidelines. You must be 13 or older.',
  'Be kind. No hate speech, slurs, bullying, threats or drama.',
  'No NSFW, gore outside the game, or shock content.',
  'No spam, walls of text, emoji spam or mass pinging.',
  'No advertising other servers, games or channels, here or in DMs. Media share their own Scary Baboon content in #live-now.',
  'Use the right channel: clips in #clips, bugs in #bug-reports, ideas in #suggestions, private codes in #find-players.',
  'Keep it in English or Polish so everyone can understand.',
  'No begging for Media, gold, items or roles.',
  'No impersonating staff, Media or the bot.',
  'Don\'t share private server codes of people who didn\'t ask you to.',
  'Listen to staff. If you think a decision is wrong, ask in a calm DM.',
  'Ban evasion with another account = permanent ban.',
];

// 🎄 Christmas: some channel and category names get a festive look until January 7 (the bot finds them by either name)
const XMAS = Date.now() < Date.UTC(2027, 0, 7);
const XMAS_NAMES = { '📢 INFO': '🎅 INFO', '🦍 SCARY BABOON': '🎄 SCARY BABOON', '🎥 MEDIA': '⛄ MEDIA', '🔊 VOICE': '🔔 VOICE',
  '👋-welcome': '🎅-welcome', '💬-general': '🎄-general', '🎮-find-players': '🎁-find-players', '🎬-clips': '⛄-clips', 'Lobby': '🎄 Lobby', 'Hunt Squad': '❄️ Hunt Squad' };
const season = n => (XMAS && XMAS_NAMES[n]) || n;
const otherName = n => XMAS ? n : (Object.entries(XMAS_NAMES).find(([, v]) => v === n) || [])[0];
// What the server should look like. `lock` = only staff can post.
const LAYOUT = [
  { category: '🚪 START HERE', channels: [
    { name: '🔓-start-here', topic: 'Press ✅ on the message below to unlock the server.', gate: true, key: 'gate' },
  ]},
  { category: '📢 INFO', channels: [
    { name: '👋-welcome', topic: 'Start here.', lock: true, key: 'welcome' },
    { name: '📜-rules', topic: 'Read these before you play.', lock: true, key: 'rules' },
    { name: '📣-announcements', topic: 'Big news about Scary Baboon.', lock: true, key: 'news' },
    { name: '🛠-update-log', topic: 'Every game update, posted by the bot.', lock: true, key: 'log' },
    { name: '🎉-events', topic: 'Upcoming events and updates.', lock: true, key: 'events' },
    { name: '📱-tiktok-proof', topic: 'Follow Scary Baboon on TikTok, then post a screenshot + your game code (GH-XXXXXX) here. An admin approves it.', key: 'tiktok', slow: 60 },
    { name: '🎫-tickets', topic: 'Need help from the staff? Press a button below to open a private ticket.', lock: true, key: 'tickets' },
    { name: '✅-verify', topic: 'Post your code from the DISCORD board in the game lobby (looks like GH-AB12CD) to get Verified and free rewards.', key: 'verify', slow: 15 },
  ]},
  { category: '🦍 SCARY BABOON', channels: [
    { name: '💬-general', topic: 'Talk about anything (follow the rules).' },
    { name: '📈-levels', topic: 'Chat to earn XP and coins. Press the buttons to see your level, the top 10, or send your coins to the game as gold.', lock: true, key: 'levels' },
    { name: '🏆-ranked', topic: 'Season leaderboard. In the game go to the 🏆 RANKED board in the lobby → COPY CODE and post it here. Your game must be linked in #✅-verify.', key: 'ranked', slow: 30 },
    { name: '🤖-ask-ai', topic: 'Ask the Scary Baboon AI anything about the game, in any language. You can also @mention the bot anywhere or DM it.', slow: 10 },
    { name: '🎮-find-players', topic: 'Looking for people to hunt with? Post your private server code here.' },
    { name: '🎬-clips', topic: 'Your best kills, escapes and scares.', key: 'clips' },
    { name: '🐛-bug-reports', topic: 'Something broken? Make a post: what happened and on which device.', key: 'bugs', forum: true },
    { name: '💡-suggestions', topic: 'Ideas for the game. One idea per post.', forum: true },
  ]},
  { category: '🎥 MEDIA', channels: [
    { name: '🔴-live-now', topic: 'Media: post here when you go live.', mediaPost: true },
    { name: '🎥-media-chat', topic: 'For Media only.', mediaOnly: true },
  ]},
  { category: '🛡 STAFF', channels: [
    { name: '🛡-staff-chat', topic: 'Owner, Admins and Moderators only.', staffOnly: true },
    { name: '🛡-admin-approvals', topic: 'TikTok screenshots to approve. React ✅ to approve or ❌ to deny.', key: 'approvals', staffOnly: true },
    { name: '🔒-accounts', topic: 'Owner only: game accounts (email, sign-up, last login). Never share this.', key: 'accounts', ownerOnly: true },
    { name: '🎫-ticket-log', topic: 'Closed tickets with the full chat (transcript).', key: 'ticketlog', staffOnly: true },
    { name: '🛡-mod-log', topic: 'AutoMod posts here every message it blocks.', key: 'modlog', staffOnly: true },
  ]},
  { category: '🎫 TICKETS', channels: [] },   // private ticket channels are made here by the verify bot
  { category: '🔊 VOICE', channels: [
    { name: 'Lobby', voice: true },
    { name: 'Hunt Squad', voice: true },
  ]},
];
// Ranks, highest first. `old` = earlier names, renamed in place so nobody loses a role.
const P = PermissionFlagsBits;
const MOD_PERMS = [P.KickMembers, P.ModerateMembers, P.ManageMessages, P.MuteMembers, P.DeafenMembers, P.MoveMembers, P.ManageNicknames, P.ViewAuditLog, P.ManageThreads];
const ROLES = [
  { name: '👑 Owner', color: 0xffd54a, hoist: true, key: 'owner', perms: [P.Administrator] },
  { name: '⚔️ Admin', color: 0xe2452f, hoist: true, key: 'admin', perms: [P.Administrator] },
  { name: '🛡 Moderator', color: 0x3fc1d4, hoist: true, key: 'mod', perms: MOD_PERMS },
  { name: '🎥 Media', color: PINK, hoist: true, key: 'media' },
  { name: '🪙 Token Holder', color: 0xffd54a, hoist: true, key: 'token' },
  { name: '🏆 Event Winner', color: 0xff9f1a, hoist: true, key: 'winner' },
  { name: '✅ Verified Gamer', old: ['✅ Verified'], color: 0x5865f2, hoist: true, key: 'verified' },
  { name: '📱 TikTok Follower', old: ['📱 TikTok Fan'], color: 0xfe2c55, hoist: true, key: 'tiktok' },
  { name: '🐛 Bug Hunter', color: 0x7dff8a, hoist: false, key: 'bug' },
  { name: '🎬 Clipper', color: 0xb14bff, hoist: false, key: 'clipper' },
  { name: '🧪 Beta Tester', color: 0x2affd5, hoist: false, key: 'beta' },
  { name: '🦍 Player', color: 0x9ff0a8, hoist: false, key: 'player' },
];
const STAFF = ['owner', 'admin', 'mod'];

const client = new Client({ intents: [GatewayIntentBits.Guilds] });
await client.login(token);
await new Promise(r => client.once('clientReady', r));

const guilds = await client.guilds.fetch();
const gid = process.env.GUILD_ID || guilds.first()?.id;
if (!gid) { console.error('The bot is not in any server yet. Invite it first.'); await client.destroy(); process.exit(1); }
const guild = await client.guilds.fetch(gid);
console.log('Server:', guild.name);
const me = await guild.members.fetchMe();
const everyone = guild.roles.everyone;

// ---- roles ----
await guild.roles.fetch();
const roles = {};
for (const r of ROLES) {
  let role = guild.roles.cache.find(x => x.name === r.name) || guild.roles.cache.find(x => (r.old || []).includes(x.name));
  if (role && role.name !== r.name) { await role.setName(r.name).catch(e => console.log('rename', r.name, e.message)); console.log('renamed to', r.name); }
  if (!role) {
    try { role = await guild.roles.create({ name: r.name, color: r.color, hoist: r.hoist, permissions: r.perms || [], reason: 'Scary Baboon ranks' }); }
    catch (e) { console.log(`::warning::${r.name}: made without its permissions (${e.message}). Give it permissions in Server Settings > Roles.`); role = await guild.roles.create({ name: r.name, color: r.color, hoist: r.hoist, permissions: [], reason: 'Scary Baboon ranks' }); }
    console.log('created role', r.name);
  }
  roles[r.key] = role;
}
// order them under the bot's own role, highest rank first
try {
  const top = me.roles.highest.position;
  await guild.roles.setPositions(ROLES.map((r, i) => ({ role: roles[r.key].id, position: Math.max(1, top - 1 - i) })));
} catch (e) { console.log('role order skipped:', e.message); }
// normal members can't ping @everyone / @here (staff with Administrator still can)
try {
  for (const r of [everyone, roles.player, roles.verified, roles.tiktok, roles.media, roles.token, roles.winner, roles.bug, roles.clipper, roles.beta].filter(Boolean)) {
    if (r.permissions.has(PermissionFlagsBits.MentionEveryone)) { await r.setPermissions(r.permissions.remove(PermissionFlagsBits.MentionEveryone), 'No @everyone pings for normal members'); console.log('removed @everyone pings from', r.name); }
  }
} catch (e) { console.log('::warning::Could not remove @everyone pings from the roles:', e.message); }
// the server owner always gets the Owner rank
try { const owner = await guild.fetchOwner(); if (!owner.roles.cache.has(roles.owner.id)) { await owner.roles.add(roles.owner); console.log('gave the owner rank'); } } catch (e) { console.log('owner rank:', e.message); }

// the bot needs Timeout Members to mute people who misuse the AI: give it the Moderator rank
try { if (!me.roles.cache.has(roles.mod.id)) { await me.roles.add(roles.mod, 'So the bot can time out people who misuse the AI'); console.log('gave the bot the Moderator rank'); } } catch (e) { console.log('::warning::Could not give the bot the Moderator rank:', e.message); }
// ---- channels ----
const all = await guild.channels.fetch();
const byName = (name, type) => all.find(c => c && c.name === name && (type === undefined || c.type === type));
const ch = {};
let pos = 0;
for (const group of LAYOUT) {
  const catName = season(group.category);
  let cat = byName(catName, ChannelType.GuildCategory) || byName(group.category, ChannelType.GuildCategory) || byName(XMAS_NAMES[group.category], ChannelType.GuildCategory)
    || [group.category, XMAS_NAMES[group.category]].filter(Boolean).map(n => byName(n.replace('SCARY BABOON', 'GORILLA HUNT'), ChannelType.GuildCategory)).find(Boolean);
  if (!cat) cat = await guild.channels.create({ name: catName, type: ChannelType.GuildCategory, reason: 'Scary Baboon setup' });
  else if (cat.name !== catName) { await cat.setName(catName).catch(e => console.log('rename', catName, e.message)); console.log('renamed category to', catName); }
  try { await cat.setPosition(pos++); } catch {}
  for (const c of group.channels) {
    const type = c.voice ? ChannelType.GuildVoice : c.forum ? ChannelType.GuildForum : ChannelType.GuildText;
    const want = season(c.name), lowered = want.toLowerCase();
    let chan = byName(c.voice ? want : lowered, type) || byName(c.voice ? c.name : c.name.toLowerCase(), type) || (XMAS_NAMES[c.name] ? byName(c.voice ? XMAS_NAMES[c.name] : XMAS_NAMES[c.name].toLowerCase(), type) : null);
    if (chan && chan.name !== (c.voice ? want : lowered)) { await chan.setName(want).catch(e => console.log('rename', want, e.message)); console.log('renamed to', want); }
    // one entry per role/member: merge allow and deny lists
    const ow = new Map();
    const put = (id, allow = [], deny = []) => { const o = ow.get(id) || { id, allow: [], deny: [] }; o.allow.push(...allow); o.deny.push(...deny); if (id === guild.ownerId) o.type = 1; ow.set(id, o); };
    put(me.id, [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.SendMessages, PermissionFlagsBits.EmbedLinks, PermissionFlagsBits.ManageMessages, PermissionFlagsBits.ReadMessageHistory, PermissionFlagsBits.AddReactions, ...(c.key === 'news' ? [PermissionFlagsBits.MentionEveryone] : [])]);
    if (c.lock) put(everyone.id, [], [PermissionFlagsBits.SendMessages, PermissionFlagsBits.CreatePublicThreads]);
    if (c.forum) put(roles.player.id, [PermissionFlagsBits.SendMessages, PermissionFlagsBits.SendMessagesInThreads, PermissionFlagsBits.ReadMessageHistory]);
    if (c.mediaPost) { put(everyone.id, [], [PermissionFlagsBits.SendMessages]); put(roles.media.id, [PermissionFlagsBits.SendMessages]); }
    if (c.staffOnly) { put(everyone.id, [], [PermissionFlagsBits.ViewChannel]); for (const k of STAFF) put(roles[k].id, [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.SendMessages, PermissionFlagsBits.ReadMessageHistory, PermissionFlagsBits.AddReactions]); }
    if (c.ownerOnly) { put(everyone.id, [], [PermissionFlagsBits.ViewChannel]); put(guild.ownerId, [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.ReadMessageHistory]); }
    if (c.mediaOnly) { put(everyone.id, [], [PermissionFlagsBits.ViewChannel]); put(roles.media.id, [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.SendMessages]); }
    // the gate: until you press ✅ in #start-here you only see that one channel
    if (c.gate) put(everyone.id, [PermissionFlagsBits.ViewChannel, PermissionFlagsBits.ReadMessageHistory, PermissionFlagsBits.AddReactions], [PermissionFlagsBits.SendMessages]);
    else if (!c.staffOnly && !c.mediaOnly && !c.ownerOnly) { put(everyone.id, [], [PermissionFlagsBits.ViewChannel]); put(roles.player.id, [PermissionFlagsBits.ViewChannel]); }
    if (!c.voice) put(everyone.id, [], [PermissionFlagsBits.MentionEveryone]);
    const overwrites = [...ow.values()];
    if (!chan) {
      try { chan = await guild.channels.create({ name: want, type, parent: cat.id, topic: c.topic, permissionOverwrites: overwrites, rateLimitPerUser: c.slow || 0, reason: 'Scary Baboon setup' }); }
      catch (e) { for (const o of overwrites) o.deny = o.deny.filter(x => x !== PermissionFlagsBits.MentionEveryone); chan = await guild.channels.create({ name: want, type, parent: cat.id, topic: c.topic, permissionOverwrites: overwrites, rateLimitPerUser: c.slow || 0, reason: 'Scary Baboon setup' }); }
      console.log('created', want);
    } else {
      if (chan.parentId !== cat.id) await chan.setParent(cat.id, { lockPermissions: false });
      if (!c.voice && c.topic && chan.topic !== c.topic) await chan.setTopic(c.topic);
      if (c.slow && chan.rateLimitPerUser !== c.slow) await chan.setRateLimitPerUser(c.slow).catch(() => {});
      try { await chan.permissionOverwrites.set(overwrites); }
      catch (e) { console.log('overwrites for', c.name, e.message, '- retrying without the ping rule'); for (const o of overwrites) o.deny = o.deny.filter(x => x !== PermissionFlagsBits.MentionEveryone); await chan.permissionOverwrites.set(overwrites); }
    }
    if (c.key) ch[c.key] = chan;
  }
}

// ---- the bot's own profile ----
try { if (!client.user.avatar) { await client.user.setAvatar(readFileSync(ICON)); console.log('bot avatar set'); } } catch (e) { console.log('avatar skipped:', e.message); }
// (the bot's bio is set by verify.mjs)
// ---- server look ----
try { await guild.setSystemChannel(ch.welcome.id); } catch {}
try { if (!guild.icon) await guild.setIcon(readFileSync(ICON), 'Scary Baboon icon'); } catch (e) { console.log('icon skipped:', e.message); }
// 🎄 Christmas look for the server: name and icon (back to normal after January 7)
try {
  const base = guild.name.replace(/^🎄\s*/, '').replace(/\s*·\s*Merry Christmas.*$/i, '').replace(/gorilla\s*hunt/i, 'Scary Baboon').trim() || 'Scary Baboon';
  const want = XMAS ? `🎄 ${base} · Merry Christmas` : base;
  if (guild.name !== want) { await guild.setName(want, 'Season'); console.log('server name:', want); }
  const XICON = path.join(here, 'xmas-icon.png');
  if (XMAS && !guild.icon?.startsWith('a_')) { await guild.setIcon(readFileSync(XICON), 'Christmas icon'); console.log('server icon: Christmas'); }
  else if (!XMAS && process.env.RESET_ICON === '1') await guild.setIcon(readFileSync(ICON), 'Normal icon');
} catch (e) { console.log('season look skipped:', e.message); }

// ---- the bot's own pinned messages (edited in place, never duplicated) ----
async function upsert(channel, tag, embed) {
  embed.setFooter({ text: 'Scary Baboon · ' + tag });
  const msgs = await channel.messages.fetch({ limit: 50 });
  const mine = msgs.find(m => m.author.id === client.user.id && sameTag(m.embeds[0]?.footer?.text, 'Scary Baboon · ' + tag));
  if (mine) { await mine.edit({ embeds: [embed] }); return mine; }
  const sent = await channel.send({ embeds: [embed] });
  try { await sent.pin(); } catch {}
  return sent;
}
await upsert(ch.welcome, 'welcome', new EmbedBuilder().setColor(MUSTARD)
  .setTitle('🦍 Welcome to SCARY BABOON')
  .setDescription(`A free 3D horror game for PC and phone. Monster gorillas hunt you through endless yellow halls, and they rip your arms off.\n\n**▶ Play:** ${PLAY}\n**📲 Apps (Android, PC, Mac, Linux, iPhone):** ${SITE}#apps\n**🌐 Website:** ${SITE}\n\nRead ${ch.rules} first, then say hi in the general chat.\n\n**🎁 Free rewards:** verify in ${ch.verify} to get the ${roles.verified} role, a Discord fur, a Discord cap, 2 badges and 500 gold in the game.`)
  .setImage(THUMB));
await upsert(ch.rules, 'rules', new EmbedBuilder().setColor(BLOOD)
  .setTitle('🎮 Game rules')
  .setDescription(RULES.map((r, i) => `**${i + 1}.** ${r}`).join('\n')));
await upsert(ch.rules, 'discord-rules', new EmbedBuilder().setColor(0x5865f2)
  .setTitle('💬 Discord rules')
  .setDescription(DISCORD_RULES.map((r, i) => `**${i + 1}.** ${r}`).join('\n')));
await upsert(ch.rules, 'punishments', new EmbedBuilder().setColor(0x2b2618)
  .setTitle('⚖️ What happens if you break them')
  .setDescription('**1st time:** a warning.\n**2nd time:** a timeout (1 hour to 1 day).\n**3rd time:** a kick, or losing Media and items in the game.\n**Serious things** (hate, threats, cheating, sharing personal info, scams): an instant ban.\n\nStaff can skip steps when it\'s needed. By being here you agree to these rules.'));
await upsert(ch.rules, 'roles', new EmbedBuilder().setColor(PINK)
  .setTitle('🏷️ Ranks')
  .setDescription([
    '**Staff**',
    `${roles.owner} the owner of Scary Baboon.`,
    `${roles.admin} runs the server with the owner.`,
    `${roles.mod} keeps chat safe: warnings, timeouts, kicks. Can approve TikTok screenshots.`,
    '',
    '**Earned**',
    `${roles.media} creators: 100+ TikTok followers and 100+ YouTube subscribers, posting Scary Baboon. Only the owner gives it.`,
    `${roles.token} found one of the 3 Gorilla Tokens.`,
    `${roles.winner} won a server event.`,
    `${roles.verified} linked the game to Discord in ${ch.verify}. Free rewards in the game.`,
    `${roles.tiktok} follows Scary Baboon on TikTok (proof in ${ch.tiktok}). Free rewards in the game.`,
    `${roles.bug} reported a real bug in ${ch.bugs || '#bug-reports'}.`,
    `${roles.clipper} posts great clips in ${ch.clips || '#clips'}.`,
    `${roles.beta} tests new updates early.`,
    `${roles.player} everyone who pressed ✅ in ${ch.gate}.`,
    '',
    '_Ask staff in DMs if you think you earned a rank. Begging for ranks = no rank._',
  ].join('\n')));

await upsert(ch.verify, 'verify', new EmbedBuilder().setColor(0x5865f2)
  .setTitle('✅ Get Verified, get free rewards')
  .setDescription([
    '**1.** Open Scary Baboon and go to the **DISCORD** board in the lobby (front wall, right side).',
    '**2.** Post the code it shows here, and start the message with ' + `${client.user}` + ', like: ' + `${client.user}` + ' `GH-AB12CD`',
    '**3.** The bot gives you the ' + roles.verified + ' role and deletes your message so nobody copies your code.',
    '**4.** Back in the game, press **CHECK** on the board.',
    '',
    '**🎁 Rewards:** Discord Blurple fur (glows) · Discord Cap · ✔ next to your name · 💬 Discord Member + ✅ Verified badges · 500 gold',
    '',
    '_It can take a couple of minutes. One Discord account can verify up to 3 devices._',
  ].join('\n'))
  .setImage(SITE + 'banners/discord.jpg'));

await upsert(ch.tiktok, 'tiktok', new EmbedBuilder().setColor(0xfe2c55)
  .setTitle('📱 Follow us on TikTok, get rewards')
  .setDescription([
    '**1.** Follow Scary Baboon on TikTok: https://vm.tiktok.com/ZN8H5PTMK/',
    '**2.** Take a screenshot that shows you follow.',
    '**3.** Post the screenshot here. In the same message write ' + `${client.user}` + ' and **your game code** (it\'s on the SOCIALS board in the lobby, TIKTOK tab), like: ' + `${client.user}` + ' `GH-AB12CD`',
    '**4.** An admin checks it. When it\'s approved, press **CHECK** on the board in the game.',
    '',
    '**🎁 Rewards:** TikTok Glitch fur (hacker effect) · TikTok Glitch Cap · 📱 TikTok Fan badge · **2000 gold** · ' + roles.tiktok + ' role',
    '',
    '_Fake or edited screenshots = no rewards and a ban._',
  ].join('\n')));
await upsert(ch.approvals, 'approvals', new EmbedBuilder().setColor(0x2b2618)
  .setTitle('🛡 Admin approvals')
  .setDescription('The bot posts every TikTok screenshot from ' + ch.tiktok + ' here.\nCheck it shows the account **follows Scary Baboon**, then react **✅** to approve (2000 gold, fur, cap, badge, role) or **❌** to deny. Only the Owner, Admins and Moderators count.'));

const gateMsg = await upsert(ch.gate, 'gate', new EmbedBuilder().setColor(MUSTARD)
  .setTitle('🦍 Welcome to the Scary Baboon Discord!')
  .setDescription('To see the rest of the server, press the **✅** reaction under this message.\n\nBy pressing it you agree to follow the rules (you can read them once you\'re in).\nThe bot unlocks every channel for you within about 20 seconds.')
  .setImage(THUMB));
if (!gateMsg.reactions.cache.get('✅')?.me) await gateMsg.react('✅').catch(() => {});

// ---- the levels panel with buttons (the verify bot answers the button presses) ----
{
  const lv = await upsert(ch.levels, 'levels', new EmbedBuilder().setColor(0xffd54a).setTitle('📈 Levels · chat, level up, get gold')
    .setDescription(['Every minute you chat on the server you get **XP** and **🪙 3 coins** (up to 300 coins a day).', 'Every new level gives a **coin bonus** (50 × the level).', '',
      '**💰 Cash out:** link your game first in ' + ch.verify + ', then press **SEND COINS TO GAME**. Every coin = **1 gold** in Scary Baboon.', 'In the game press **CHECK** on the DISCORD board to get it.', '', '_Spamming doesn\'t help: XP only counts once a minute._'].join('\n')));
  const row = new ActionRowBuilder().addComponents(
    new ButtonBuilder().setCustomId('lv_me').setStyle(ButtonStyle.Primary).setLabel('📊 My level'),
    new ButtonBuilder().setCustomId('lv_top').setStyle(ButtonStyle.Secondary).setLabel('🏆 Top 10'),
    new ButtonBuilder().setCustomId('lv_ex').setStyle(ButtonStyle.Success).setLabel('💰 Send coins to game'));
  if (!lv.components?.length) await lv.edit({ components: [row] });
}
// ---- ranked intro (the verify bot keeps the leaderboard message under it) ----
await upsert(ch.ranked, 'ranked', new EmbedBuilder().setColor(0xff7a1a).setTitle('🏆 Ranked · Season 1')
  .setDescription(['Every hunt gives or takes **rank points (RP)**: survive +30, monster win +20 (+6 per kill), monster loses −15, die −12.', '',
    '🥉 Bronze → 🥈 Silver (300) → 🥇 Gold (700) → 💠 Platinum (1200) → 💎 Diamond (1800) → 🦍 **Gorilla King** (2600)', '',
    '**Get on the leaderboard:**', '1. Link your game in ' + ch.verify + '.', '2. In the game go to the **🏆 RANKED** board in the lobby and press **COPY CODE**.', '3. Paste the code here. Post it again whenever you rank up.', '',
    '_Season 1 ends on March 1. Everyone gets gold for their best tier._'].join('\n')));
// ---- invite rewards panel (the verify bot answers the buttons) ----
{
  const iv = await upsert(ch.levels, 'invites', new EmbedBuilder().setColor(0x57f287).setTitle('👥 Invite friends · 1000 gold each')
    .setDescription(['Every friend you invite to this server = **💰 1000 gold** in Scary Baboon!', '',
      '1. Press **GET MY INVITE LINK** and send the link to your friends.', '2. When a friend joins with it and stays **1 hour**, you get 1000 gold.', '3. Link your game in ' + ch.verify + ' and press **CHECK** on the DISCORD board in the game.', '',
      '_Only new friends count: their Discord account must be at least 7 days old and they can\'t have been on the server before. Up to 10 rewards a day. Alt accounts = ban._'].join('\n')));
  const row = new ActionRowBuilder().addComponents(
    new ButtonBuilder().setCustomId('inv_link').setStyle(ButtonStyle.Success).setLabel('🔗 Get my invite link'),
    new ButtonBuilder().setCustomId('inv_me').setStyle(ButtonStyle.Primary).setLabel('👥 My invites'),
    new ButtonBuilder().setCustomId('inv_top').setStyle(ButtonStyle.Secondary).setLabel('🏆 Top inviters'));
  if (!iv.components?.length) await iv.edit({ components: [row] });
  if (!me.permissions.has(PermissionFlagsBits.ManageGuild)) console.log('::warning::The bot needs the MANAGE SERVER permission to see who invited new members (invite rewards). Give it in Server Settings > Roles.');
}
// ---- support tickets panel (the verify bot answers the buttons and makes the private channels) ----
{
  const tk = await upsert(ch.tickets, 'tickets', new EmbedBuilder().setColor(0x3fc1d4).setTitle('🎫 Need help? Open a ticket')
    .setDescription(['Press a button below. You fill in a short form, and the bot opens a **private channel** that only **you and the staff** can see.', '',
      '🐛 **Bug report**: something in the game is broken',
      '🛡 **Report a player**: cheating, hacking, bullying, scams',
      '💰 **Gold / account help**: missing gold, items, Discord link or login problems',
      '❓ **Other**: anything else', '',
      '_One open ticket at a time. When it\'s solved, press 🔒 Close and you get a copy of the chat by DM. Please don\'t open tickets for fun._'].join('\n')));
  const row = new ActionRowBuilder().addComponents(
    new ButtonBuilder().setCustomId('tk_open_bug').setStyle(ButtonStyle.Danger).setLabel('🐛 Bug report'),
    new ButtonBuilder().setCustomId('tk_open_report').setStyle(ButtonStyle.Primary).setLabel('🛡 Report a player'),
    new ButtonBuilder().setCustomId('tk_open_gold').setStyle(ButtonStyle.Success).setLabel('💰 Gold / account'),
    new ButtonBuilder().setCustomId('tk_open_other').setStyle(ButtonStyle.Secondary).setLabel('❓ Other'));
  if (!tk.components?.length) await tk.edit({ components: [row] });
  if (!me.permissions.has(PermissionFlagsBits.ManageChannels)) console.log('::warning::The bot needs the MANAGE CHANNELS permission to open tickets. Give it in Server Settings > Roles.');
}
// ---- take back posts the owner asked to remove ----
for (const id of data.retracted || []) {
  const tag = 'Scary Baboon · update:' + id;
  for (const c of [ch.log, ch.news]) {
    const msgs = await c.messages.fetch({ limit: 100 });
    for (const m of msgs.values()) if (m.author.id === client.user.id && sameTag(m.embeds[0]?.footer?.text, tag)) { await m.delete().catch(() => {}); console.log('removed', id, 'from', c.name); }
  }
}
// ---- update log: every entry gets a banner, buttons and W / L voting ----
const buttons = () => [new ActionRowBuilder().addComponents(
  new ButtonBuilder().setStyle(ButtonStyle.Link).setLabel('▶ Play').setURL(PLAY),
  new ButtonBuilder().setStyle(ButtonStyle.Link).setLabel('🌐 Website').setURL(SITE),
  new ButtonBuilder().setStyle(ButtonStyle.Link).setLabel('📜 Update log').setURL(SITE + '#updates'),
  new ButtonBuilder().setStyle(ButtonStyle.Link).setLabel('📲 Get the app').setURL(SITE + '#apps'))];
const logMsgs = await ch.log.messages.fetch({ limit: 100 });
const mineByTag = new Map(logMsgs.filter(m => m.author.id === client.user.id).map(m => [(m.embeds[0]?.footer?.text || '').replace(/^Gorilla Hunt · /, 'Scary Baboon · '), m]));
const updEmbed = (u, tag) => new EmbedBuilder().setColor(MUSTARD).setTitle('🛠 ' + u.title)
  .setDescription(u.items.map(i => '• ' + i).join('\n') + '\n\n**Is this update a W or an L?** Vote below 👇')
  .setImage(SITE + 'banners/' + u.id + '.jpg').setFooter({ text: tag }).setTimestamp(new Date(u.date + 'T12:00:00Z'));
async function wl(m) { for (const e of ['🇼', '🇱']) if (!m.reactions.cache.get(e)?.me) await m.react(e).catch(() => {}); }
for (const u of data.updates) {
  const tag = 'Scary Baboon · update:' + u.id;
  const old = mineByTag.get(tag);
  if (old) {
    if (!old.embeds[0]?.image || !old.components?.length) { await old.edit({ embeds: [updEmbed(u, tag)], components: buttons() }); console.log('upgraded', u.id); }
    await wl(old);
    continue;
  }
  const m = await ch.log.send({ embeds: [updEmbed(u, tag)], components: buttons() });
  await wl(m);
  console.log('posted update', u.id);
}

// ---- big announcements (updates.json "announce"): posted once in #announcements with @everyone.
// The verify bot then DMs every member a copy. ----
if (data.announce?.id) {
  const A = data.announce, tag = 'Scary Baboon · announce:' + A.id;
  const msgs = await ch.news.messages.fetch({ limit: 50 });
  if (!msgs.find(m => m.author.id === client.user.id && sameTag(m.embeds[0]?.footer?.text, tag))) {
    const m = await ch.news.send({ content: '@everyone ' + A.ping, allowedMentions: { parse: ['everyone'] },
      embeds: [new EmbedBuilder().setColor(0xe2263a).setTitle(A.title).setDescription(A.text).setImage(SITE + 'banners/' + A.image).setFooter({ text: tag }).setTimestamp(new Date()),
        ...(A.more || []).slice(0, 9).map(x => new EmbedBuilder().setColor(0xe2263a).setTitle(x.title).setDescription(x.text).setImage(SITE + 'banners/' + x.image))],
      components: buttons() });
    for (const e of A.react || []) await m.react(e).catch(() => {});
    console.log('announced', A.id);
  }
}
// ---- server emojis, animated emojis, stickers and soundboard sounds (made from the game's own models and sounds) ----
{
  const A = path.join(here, 'assets');
  const canExpr = me.permissions.has(P.ManageGuildExpressions) || (P.CreateGuildExpressions && me.permissions.has(P.CreateGuildExpressions));
  if (!canExpr) console.log('::warning::The bot needs the "Manage Expressions" (or "Create Expressions") permission to add the Scary Baboon emojis, stickers and sounds. Give its role that permission in Server Settings > Roles, then run the sync again.');
  else {
    const EMOJIS = ['gh_feral', 'gh_ripsaw', 'gh_jaw', 'gh_meathook', 'gh_butcher', 'gh_bonebreaker', 'gh_nutcracker', 'gh_surgeon', 'gh_gorilla', 'gh_patient', 'gh_nurse', 'gh_surgeonspin', 'gh_jumpscare', 'gh_run'];
    const have = await guild.emojis.fetch().catch(() => null);
    if (have) for (const n of EMOJIS) {
      if (have.find(e => e.name === n)) continue;
      const file = ['gh_surgeonspin', 'gh_jumpscare', 'gh_run'].includes(n) ? n + '.gif' : n + '.png';
      try { await guild.emojis.create({ attachment: `data:image/${file.endsWith('.gif') ? 'gif' : 'png'};base64,` + readFileSync(path.join(A, 'emojis', file)).toString('base64'), name: n, reason: 'Scary Baboon emojis' }); console.log('emoji added :' + n + ':'); }
      catch (e) { console.log('::warning::emoji ' + n + ': ' + e.message); }
    }
    const STICKERS = [
      { file: 'trust_me_doc', name: 'Trust Me Im A Doctor', tags: 'syringe', description: 'The Surgeon says relax.' },
      { file: 'youre_next', name: 'Youre Next', tags: 'smiling_imp', description: 'The Feral picked you.' },
      { file: 'gg_ez', name: 'GG EZ', tags: 'gorilla', description: 'Survived the hunt.' },
      { file: 'run', name: 'RUN', tags: 'runner', description: 'The Jaw is coming.' },
      { file: 'shot_time', name: 'Shot Time', tags: 'syringe', description: 'The Nurse has your shot.' },
    ];
    const st = await guild.stickers.fetch().catch(() => null);
    if (st) for (const s of STICKERS) {
      if (st.find(x => x.name === s.name)) continue;
      try { await guild.stickers.create({ file: { attachment: readFileSync(path.join(A, 'stickers', s.file + '.png')), name: s.file + '.png' }, name: s.name, tags: s.tags, description: s.description, reason: 'Scary Baboon stickers' }); console.log('sticker added', s.name); }
      catch (e) { console.log('::warning::sticker ' + s.name + ': ' + e.message); }
    }
    const SOUNDS = [
      { file: 'roar', name: 'Monster Roar', emoji: '👹' }, { file: 'jumpscare', name: 'Jumpscare', emoji: '😱' },
      { file: 'kill', name: 'Caught!', emoji: '🩸' }, { file: 'heartbeat', name: 'Heartbeat', emoji: '💓' },
      { file: 'chop', name: 'Cleaver Chop', emoji: '🔪' }, { file: 'flatline', name: 'Flatline', emoji: '🏥' },
      { file: 'levelup', name: 'Level Up', emoji: '⭐' }, { file: 'cheese', name: 'Cheese Pull', emoji: '🧀' },
    ];
    const sb = await client.rest.get(`/guilds/${guild.id}/soundboard-sounds`).catch(e => { console.log('::warning::soundboard: ' + e.message); return null; });
    if (sb) for (const s of SOUNDS) {
      if ((sb.items || []).find(x => x.name === s.name)) continue;
      try {
        const b64 = readFileSync(path.join(A, 'sounds', s.file + '.mp3')).toString('base64');
        await client.rest.post(`/guilds/${guild.id}/soundboard-sounds`, { body: { name: s.name, sound: 'data:audio/mpeg;base64,' + b64, volume: 1, emoji_name: s.emoji }, reason: 'Scary Baboon sounds' });
        console.log('sound added', s.name);
      } catch (e) { console.log('::warning::sound ' + s.name + ': ' + e.message); }
    }
  }
}
// ---- the upcoming event ----
const ev = data.event;
if (ev && new Date(ev.end) > new Date()) {
  const events = await guild.scheduledEvents.fetch();
  let se = events.find(x => x.name === ev.name);
  const fields = {
    name: ev.name, description: ev.description,
    scheduledStartTime: new Date(ev.start), scheduledEndTime: new Date(ev.end),
    privacyLevel: GuildScheduledEventPrivacyLevel.GuildOnly,
    entityType: GuildScheduledEventEntityType.External, entityMetadata: { location: SITE },
  };
  const evImg = ev.image ? SITE + 'banners/' + ev.image : THUMB;
  if (!se) { se = await guild.scheduledEvents.create({ ...fields, image: evImg, reason: 'Scary Baboon event' }); console.log('created event'); }
  else await se.edit(fields);
  await upsert(ch.events, 'event:' + ev.name, new EmbedBuilder().setColor(GREEN)
    .setTitle(ev.name).setImage(SITE + 'banners/' + (ev.image || 'christmas.jpg'))
    .setDescription(`${ev.description}\n\n🕛 <t:${Math.floor(new Date(ev.start) / 1000)}:F> (<t:${Math.floor(new Date(ev.start) / 1000)}:R>)\n🔔 Press **Interested** on the event so Discord reminds you.\n${se.url}`));
}

// ---- optional cleanup of channels that are not part of the layout (see cleanup.json) ----
let cleanup = { mode: 'off' };
try { cleanup = JSON.parse(readFileSync(path.join(here, 'cleanup.json'), 'utf8')); } catch {}
if (cleanup.mode === 'list' || cleanup.mode === 'delete') {
  const keepNames = new Set(LAYOUT.flatMap(g => [g.category, season(g.category), ...g.channels.flatMap(c => [c.name, season(c.name)].map(n => c.voice ? n : n.toLowerCase()))]));
  const keepIds = new Set((cleanup.keep || []).map(String));
  const now = await guild.channels.fetch();
  const only = (cleanup.only || []).map(x => x.toLowerCase());
  const old = [...now.values()].filter(c => c && !/^ticket-\d+/.test(c.name) && !keepNames.has(c.name) && !keepIds.has(c.id) && c.id !== guild.rulesChannelId && c.id !== guild.publicUpdatesChannelId && (!only.length || only.some(o => c.name.toLowerCase().includes(o))));
  // delete channels before their (now empty) categories
  old.sort((a, b) => (a.type === ChannelType.GuildCategory) - (b.type === ChannelType.GuildCategory));
  for (const c of old) {
    if (cleanup.mode === 'list') { console.log('OLD:', c.type === ChannelType.GuildCategory ? '[category]' : '#', c.name, c.id); continue; }
    try { await c.delete('Scary Baboon cleanup (asked by the owner)'); console.log('deleted', c.name); } catch (e) { console.log('could not delete', c.name, '-', e.message); }
  }
  if (!old.length) console.log('No old channels.');
}

// ---- tidy up: duplicate channels, channels outside any category ----
{
  const now = await guild.channels.fetch();
  const staffCat = byName('🛡 STAFF', ChannelType.GuildCategory);
  // a forum replaced the old text channel of the same name: remove the text one if nobody wrote in it
  for (const g of LAYOUT) for (const c of g.channels.filter(x => x.forum)) {
    const dup = [...now.values()].find(x => x && x.type === ChannelType.GuildText && x.name === c.name.toLowerCase());
    if (!dup) continue;
    const msgs = await dup.messages.fetch({ limit: 50 }).catch(() => null);
    const people = msgs ? msgs.filter(m => !m.author.bot).size : 1;
    if (!people) { await dup.delete('Duplicate of the forum with the same name').then(() => console.log('deleted duplicate #' + dup.name)).catch(e => console.log('duplicate', dup.name, e.message)); }
    else { await dup.setName(dup.name + '-old').catch(() => {}); await dup.permissionOverwrites.edit(everyone, { SendMessages: false }).catch(() => {}); if (staffCat) await dup.setParent(staffCat.id, { lockPermissions: false }).catch(() => {}); console.log('::notice::#' + dup.name + ' has messages, so it was renamed to -old, locked and moved to STAFF instead of deleted'); }
  }
  // loose channels (no category) go to STAFF, hidden from normal members, still open to staff and bots
  if (staffCat) for (const c of now.values()) {
    if (!c || c.parentId || c.type === ChannelType.GuildCategory) continue;
    try {
      await c.setParent(staffCat.id, { lockPermissions: false });
      await c.permissionOverwrites.edit(everyone, { ViewChannel: false });
      for (const k of STAFF) await c.permissionOverwrites.edit(roles[k], { ViewChannel: true, SendMessages: true, ReadMessageHistory: true });
      for (const r of guild.roles.cache.values()) if (r.managed) await c.permissionOverwrites.edit(r, { ViewChannel: true, SendMessages: true, EmbedLinks: true, ReadMessageHistory: true });
      console.log('moved #' + c.name + ' into STAFF');
    } catch (e) { console.log('move', c.name, e.message); }
  }
}

// ---- AutoMod (Discord's own, works even when the bot is offline). Staff and admins are never blocked. ----
{
  const am = await guild.autoModerationRules.fetch().catch(e => { console.log('::warning::AutoMod: ' + e.message); return null; });
  if (am) {
    const alert = ch.modlog ? [{ type: 2, metadata: { channel: ch.modlog.id } }] : [];
    const block = msg => ({ type: 1, metadata: { customMessage: msg } });
    const exempt = [roles.owner, roles.admin, roles.mod].filter(Boolean).map(r => r.id);
    const BAD_PL = ['kurw*', '*kurwa*', 'chuj*', '*chuj', 'jeba*', 'jebi*', 'jebany*', 'wyjeb*', 'zajeb*', 'pierdol*', '*pierdol*', 'pizd*', 'skurwysyn*', 'skurwiel*', 'cwel*', 'ciota*', 'dziwk*', 'szmat*', 'spierdalaj*', 'wypierdalaj*', 'debil*', 'kutas*', 'fiut*'];
    const RULES_AM = [
      { name: '🦍 Bad words (English)', triggerType: 4, triggerMetadata: { presets: [1, 2, 3] },
        actions: [block('Watch your language 🦍 Be kind in the Scary Baboon server.'), ...alert] },
      { name: '🦍 Bad words (Polish)', triggerType: 1, triggerMetadata: { keywordFilter: BAD_PL },
        actions: [block('Bez przekleństw 🦍 Watch your language in the Scary Baboon server.'), ...alert] },
      { name: '🦍 Links to other servers and scams', triggerType: 1,
        triggerMetadata: { keywordFilter: ['*free nitro*', '*nitro free*', '*darmowe nitro*', '*steam gift*', '*@everyone nitro*'],
          regexPatterns: ['(discord\\.gg|discord(app)?\\.com/invite|dsc\\.gg)/[a-z0-9-]+', 'st[e3]+am[ck]omm?un[il1]t[yi]\\.(ru|co|net|org)', 'grabify|iplogger'],
          allowList: ['discord.gg/cDUvWbwFdx', 'discord.gg/cduvwbwfdx'] },
        actions: [block('No ads or links to other servers, and no "free nitro" stuff 🦍'), ...alert] },
      { name: '🦍 Anti-link', triggerType: 1, exemptExtra: [roles.media?.id].filter(Boolean),
        triggerMetadata: { regexPatterns: ['https?://\\S+', '\\bwww\\.\\S+', '\\b[a-z0-9-]+\\.(com|net|org|ru|xyz|gg|io|ly|me|co|tk|top|link|click|app|site|online|shop)/\\S*'],
          allowList: ['*prezesanarchiagg-sketch.github.io*', '*discord.gg/cDUvWbwFdx*', '*tiktok.com*', '*youtube.com*', '*youtu.be*', '*tenor.com*', '*giphy.com*', '*cdn.discordapp.com*', '*media.discordapp.net*'] },
        actions: [block('No links please 🦍 Only the game website, TikTok and YouTube links are allowed.'), ...alert] },
      { name: '🦍 Spam', triggerType: 3, triggerMetadata: {}, actions: [block('That looks like spam 🦍'), ...alert] },
    ];
    for (const r of RULES_AM) {
      const old = [...am.values()].find(x => x.name === r.name) || [...am.values()].find(x => x.triggerType === r.triggerType && (r.triggerType === 3 || r.triggerType === 4));
      const body = { name: r.name, eventType: 1, triggerType: r.triggerType, triggerMetadata: r.triggerMetadata, actions: r.actions, enabled: true, exemptRoles: [...exempt, ...(r.exemptExtra || [])], reason: 'Scary Baboon AutoMod' };
      try {
        if (old) { const { triggerType, ...edit } = body; await old.edit(edit); console.log('automod updated:', r.name); }
        else { await guild.autoModerationRules.create(body); console.log('automod created:', r.name); }
      } catch (e) { console.log('::warning::AutoMod', r.name + ':', e.message); }
    }
    // mention spam: Discord allows only one such rule, so update the one that exists
    const ms = [...am.values()].find(x => x.triggerType === 5);
    const msBody = { name: '🦍 Mention spam', eventType: 1, triggerMetadata: { mentionTotalLimit: 5, mentionRaidProtectionEnabled: true }, actions: [block('Too many pings 🦍'), ...alert], enabled: true, exemptRoles: exempt, reason: 'Scary Baboon AutoMod' };
    try { if (ms) { if (ms.enabled) console.log('automod mention spam: kept', ms.name); else await ms.setEnabled(true); } else await guild.autoModerationRules.create({ ...msBody, triggerType: 5 }); console.log('automod mention spam ok'); } catch (e) { console.log('::warning::AutoMod mention spam:', e.message); }
  }
}
// ---- audit: print the whole server so the owner can see what's there ----
{
  const now = await guild.channels.fetch(), rl = await guild.roles.fetch();
  const cats = [...now.values()].filter(c => c && c.type === ChannelType.GuildCategory).sort((a, b) => a.position - b.position);
  const kids = p => [...now.values()].filter(c => c && c.type !== ChannelType.GuildCategory && c.parentId === p).sort((a, b) => a.position - b.position);
  console.log('AUDIT channels:');
  for (const c of kids(null)) console.log('AUDIT   (no category)', c.name, c.type);
  for (const k of cats) { console.log('AUDIT [' + k.name + ']'); for (const c of kids(k.id)) console.log('AUDIT   ', c.name, c.type); }
  console.log('AUDIT roles:', [...rl.values()].sort((a, b) => b.position - a.position).map(r => `${r.name}${r.managed ? '(bot)' : ''}`).join(' | '));
  try { const am = await guild.autoModerationRules.fetch(); console.log('AUDIT automod:', [...am.values()].map(r => r.name + (r.enabled ? '' : '(off)')).join(' | ') || 'none'); } catch (e) { console.log('AUDIT automod: cannot read', e.message); }
  console.log('AUDIT members:', guild.memberCount);
}
console.log('Done.');
await client.destroy();
