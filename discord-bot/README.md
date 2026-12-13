# 🤖 CodMaster – polski bot Discord (Unstable SMP)

Bot który **sam buduje ładny polski serwer** i ma **weryfikację zatwierdzaną przez administrację**.

## ✨ Co robi
- `/setup` – tworzy role, kategorie, kanały (z emoji), regulamin i panel weryfikacji
- **Weryfikacja**: nowa osoba widzi tylko `#✅・weryfikacja` → klika przycisk → wypełnia formularz (nick MC, wiek, skąd zna serwer, dlaczego chce dołączyć) → podanie trafia na `#📥・podania-weryfikacja` → admin klika **✅ Akceptuj** albo **❌ Odrzuć** (z powodem) → użytkownik dostaje DM z decyzją
- `/ogloszenie` – ładne ogłoszenia, `/weryfikuj @ktoś` – ręczna weryfikacja, `/panel`, `/regulamin`, `/ping`
- Status zawsze **online** z rotującą aktywnością, logi na `#📝・logi`
- Avatar z Unstable SMP (`assets/avatar.png`) i nazwa `codmaster` ustawiają się same

## 🏗️ Układ serwera
| Kategoria | Kanały | Kto widzi |
|---|---|---|
| 🔐 WERYFIKACJA | ✅・weryfikacja | tylko niezweryfikowani |
| 📌 INFORMACJE | 📜・regulamin, 📢・ogłoszenia, 👋・powitania, 🎉・eventy | zweryfikowani (tylko czytanie) |
| 💬 OGÓLNE | 💬・czat-ogólny, 🖼️・media, 😂・memy, 🤖・komendy | zweryfikowani |
| ⚔️ UNSTABLE SMP | ⚔️・unstable-smp, 🎬・klipy, 🤝・szukam-ekipy, 💡・propozycje | zweryfikowani |
| 🔊 KANAŁY GŁOSOWE | Pogadanki, Granie #1/#2, Muzyka, AFK | zweryfikowani |
| 🛡️ ADMINISTRACJA | 📥・podania-weryfikacja, 🛠️・admin-czat, 📝・logi | administracja + moderatorzy |

Role: 👑 Właściciel, 🛡️ Administracja, 🔨 Moderator, 💎 VIP, ✅ Zweryfikowany, ⏳ Niezweryfikowany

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
3. Gotowe 🎉 Nadaj sobie rolę 👑 Właściciel.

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
