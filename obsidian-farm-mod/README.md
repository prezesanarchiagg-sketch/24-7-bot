# ObsiFarm — automatyczna farma obsydianu na portalu (Fabric 1.21.11)

Mod po stronie klienta, który gra za ciebie:

1. `/home farma`: home stoi tuż przed portalem.
2. Wchodzi w portal i czeka, aż przeniesie.
3. Po drugiej stronie wychodzi z portalu na bok, na platformę (z wciśniętym shiftem, żeby nie spaść).
4. Rozbija obsydianową ramę od góry do dołu, a dolny rząd kopie na końcu, stojąc tuż obok, żeby wyłapać, co wypadnie.
5. Zbiera obsydian, ale tylko z bezpiecznego podłoża (nigdy nad lawą ani nad przepaścią).
6. Wraca `/home farma` i powtarza. Gra przy każdym przejściu tworzy po tamtej stronie nową ramę.
7. Przy pełnym ekwipunku: `/home skrzynki`, wykłada obsydian do skrzynek i beczek obok (shift-klik) i wraca na farmę. Kiedy skrzynka jest pełna, bierze następną.

Film z testu: `release/demo.mp4`.

> ⚠️ To jest bot/makro. Jeśli regulamin serwera zabrania makr, grozi za to ban. Używasz na własne ryzyko.

## Ustawienie
1. Wrzuć `release/obsidian-farm-1.0.0.jar` do `mods` (potrzebne Fabric API).
2. Na serwerze: stań tuż przed portalem i wpisz `/sethome farma`, potem przy skrzynkach `/sethome skrzynki`.
3. Weź na pasek kilof diamentowy albo netherytowy (najlepiej Efficiency V).
4. Wciśnij **K** albo wpisz `/obsi start`. **K** ponownie zatrzymuje bota.

## Komendy
```
/obsi start | stop | status
/obsi home <nazwa>              home przed portalem (domyślnie: farma)
/obsi skrzynki <nazwa|off>      home przy skrzynkach (domyślnie: skrzynki)
/obsi komenda home {name}       inny format komendy, np. "warp {name}" albo "home {name}"
/obsi wolne <sloty>             odkładaj, gdy wolnych slotów ≤ tyle (domyślnie 0)
/obsi hp <min>                  poniżej tylu HP: /home i stop (domyślnie 10)
/obsi narozniki                 kop / pomijaj narożniki ramy
/obsi item dodaj|usun <id>      co odkładać (domyślnie obsidian, crying_obsidian)
/obsi hud | reset
```

## Bezpieczeństwo
- Za mało HP: wpisuje `/home` i staje.
- Wpadnięcie do lawy albo ogień: natychmiast `/home` i nowy cykl.
- Śmierć albo rozłączenie: stop.
- Otwarte okno (czat, ekwipunek): pauza.
- Brak teleportu po `/home` 4 razy z rzędu: stop z komunikatem.
- Wszystkie skrzynki pełne: stop.

## Test
`./gradlew runClientGameTest` buduje świat z portalem i skrzynkami, a zamiast `/home` używa `/tp`. Bot sam robi 3 pełne cykle (Overworld → Nether → kopanie → powrót → skrzynki), a test sprawdza, czy obsydian trafił do skrzynek.
Z `-Dobsi.demo=true` zapisuje klatki, z których `tools/make_video.py` robi film.
Wynik testu: 3 cykle, 15 obsydianu w skrzynkach. Portal w Netherze wygenerował się nad morzem lawy, więc część bloków ramy wpadła w lawę. Przy portalu stojącym na ziemi strat będzie mniej.
