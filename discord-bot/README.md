# 🏴‍☠️ CodMaster – polski bot Discord dla klanu

Bot który **sam buduje ładny polski serwer klanowy** i ma **rekrutację zatwierdzaną przez dowództwo klanu**.

## ✨ Co robi
- `/setup` – tworzy klanowe role, kategorie, kanały (z emoji), regulamin klanu i panel rekrutacji
  (stare kanały/role z poprzedniej wersji są przemianowywane, nic się nie dubluje)
- **Rekrutacja**: kandydat widzi tylko `#📝・rekrutacja` → klika **🏴‍☠️ Dołącz do klanu** → wypełnia podanie (nick, wiek, gry, skąd zna klan, dlaczego chce dołączyć) → podanie trafia na `#📥・podania-do-klanu` → dowództwo klika **🏴‍☠️ Członek** (pełny dostęp), **🤝 Gość** (tylko czat i głosowe, bez planów klanu) albo **❌ Odrzuć** (z powodem) → kandydat dostaje DM z decyzją
- `/ogloszenie`, `/weryfikuj @ktoś jako:Członek/Gość` (ręczne przyjęcie lub awans gościa), `/panel`, `/regulamin`, `/ping`
- **Bezpieczeństwo** (robi to `/setup`): poziom weryfikacji *wysoki*, filtr mediów dla wszystkich, powiadomienia tylko o @wzmiankach, okrojone uprawnienia `@everyone` (bez @everyone/@here i zaproszeń), slowmode na czatach, ostrzeżenie o **nowych kontach** w podaniach oraz 4 reguły **AutoMod** (wulgaryzmy/obelgi, spam, masowe oznaczanie + timeout, linki zaproszeń i scam „free nitro”) z alertami na `#📝・logi`
- **Kocie naklejki i emoji** 🐱 – 5 naklejek (`assets/stickers`) i 10 emoji `:kot_…:` (`assets/emojis`), zdjęcia z [cataas.com](https://cataas.com)
- Status zawsze **online**, logi na `#📝・logi`, sam ustawia nazwę `codmaster` i avatar z `assets/avatar.png`

## 🏗️ Układ serwera
| Kategoria | Kanały | Kto widzi |
|---|---|---|
| 🔐 REKRUTACJA | 📝・rekrutacja | tylko kandydaci |
| 📌 INFORMACJE | 📜・regulamin-klanu, 📢・ogłoszenia, 👋・nowi-członkowie, 🏆・turnieje-i-eventy | członkowie i goście (tylko czytanie) |
| 💬 OGÓLNE | 💬・czat-klanu, 🖼️・media, 😂・memy, 💡・propozycje, 🤖・komendy | członkowie i goście |
| ⚔️ KLAN | ⚔️・wojny-klanów, 🎯・taktyka, 🤝・szukam-składu, 📅・treningi, 🎬・klipy, 🏅・osiągnięcia | **tylko członkowie** (goście nie widzą planów) |
| 🔊 KANAŁY GŁOSOWE | 🍻 Kajuta Klanu, ⚔️ Wojna #1/#2, 🎯 Trening, 🎵 Muzyka, 💤 AFK | członkowie i goście |
| 🛡️ DOWÓDZTWO | 📥・podania-do-klanu, 🛠️・narady-dowództwa, 📝・logi | dowództwo (Lider, Zastępcy, Oficerowie) |

Role: 👑 Lider Klanu, 🛡️ Zastępca Lidera, ⚔️ Oficer, 💎 Weteran, 🏴‍☠️ Członek Klanu, 🤝 Gość Klanu, ⏳ Kandydat

---

## 🚀 Instalacja (krok po kroku)

### 1. Stwórz bota
1. Wejdź na https://discord.com/developers/applications → **New Application** → nazwa: `codmaster`
2. Zakładka **Bot**:
   - **Reset Token** → skopiuj token (NIKOMU go nie pokazuj!)
   - Włącz **SERVER MEMBERS INTENT** ✅ (bez tego nie działa nadawanie ról nowym osobom)
   - (opcjonalnie) wgraj `assets/avatar.png` jako ikonę – bot i tak ustawi go sam przy pierwszym starcie
3. Zakładka **OAuth2 → URL Generator**: zaznacz `bot` + `applications.commands`, uprawnienia: **Administrator**
4. Otwórz wygenerowany link i dodaj bota na swój serwer

### 2. Hosting 24/7 (Render – za darmo)
1. https://render.com → **New → Web Service** → wybierz to repo
2. **Root Directory**: `discord-bot`
3. **Build Command**: `npm install` • **Start Command**: `npm start`
4. **Environment** → dodaj `DISCORD_TOKEN` = twój token
5. Deploy ✅ – bot sam pinguje swój adres co 4 min (`RENDER_EXTERNAL_URL`), więc nie zasypia.
   Dla pewności dodaj adres z Render do https://uptimerobot.com (monitor HTTP co 5 min).

(Albo w repo jest `render.yaml` → **New → Blueprint** i tylko wklejasz token.)

### 3. Zbuduj serwer
1. Na Discordzie: **Ustawienia serwera → Role** → przeciągnij rolę bota **codmaster** na **samą górę**
2. Wpisz `/setup` (opcja `usun_stare: True` usuwa wszystkie stare kanały – ostrożnie!)
3. Gotowe 🎉 Nadaj sobie rolę 👑 Lider Klanu.

### Lokalnie
```bash
cd discord-bot
npm install
DISCORD_TOKEN=twoj_token npm start
```

## ⚙️ Zmienne środowiskowe
| Nazwa | Opis |
|---|---|
| `DISCORD_TOKEN` | **wymagane** – token bota |
| `BOT_NAME` | nazwa bota (domyślnie `codmaster`) |
| `SELF_PING_URL` | adres do self-pingu, jeśli nie Render |
| `FORCE_AVATAR` | `1` = wymuś ponowne ustawienie avatara |
| `AUTO_SETUP` | `0` = nie buduj serwera automatycznie po dodaniu bota |
| `FORCE_SETUP` | `1` = przebuduj układ przy każdym starcie |
