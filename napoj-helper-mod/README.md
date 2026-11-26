# Napoj Helper — mod Fabric 1.21.11 do Strefy Napojowej (anarchia.gg)

Mod tylko po stronie klienta, który **wyświetla informacje**. Niczego nie klika i nie chodzi za Ciebie.

![HUD](release/hud-screenshot.png)

## Instalacja
1. Fabric Loader ≥ 0.17 dla **1.21.11** + **Fabric API** (0.141.x+1.21.11).
2. Wrzuć `release/napoj-helper-1.0.0.jar` do folderu `mods`. W Dawn Client do folderu modów, z którego klient ładuje mody Fabric.

## Co pokazuje HUD
- godzinę i odliczanie do **puszek** (:15 / :45, 8:15–23:45) oraz „TRWA” z licznikiem złapanych `x/20`,
- odliczanie do **minibossa** (:00 / :30, 8:30–23:30), strzałkę i dystans do jego spawnu,
- **timer sesji 30 min** (ostrzega 5 min i 1 min przed końcem),
- ile masz napojów i ile brakuje do najbliższego celu,
- **trasę po paletach**: kolejność, dystans, strzałkę do następnej i odliczanie do odnowienia każdej palety.

Na minutę przed eventem i bossem dostajesz alert na czacie i dźwięk.

## Klawisze (zmienisz w Opcje → Sterowanie → Napoj Helper)
| Klawisz | Akcja |
|---|---|
| P | zapisz paletę (blok na celowniku) |
| O | najbliższa paleta zebrana (startuje odliczanie, +1 do licznika) |
| I | start/stop timera sesji |
| U | pokaż/ukryj HUD |

## Komendy
```
/napoj                         pomoc
/napoj paleta dodaj [nazwa]    | kordy x y z | lista | usun <nr> | reset | wyczysc
/napoj respawn <sek>           czas odnowienia palety (0 = do następnego eventu)
/napoj boss ustaw|usun         zapisz spawn bossa w miejscu, gdzie stoisz
/napoj sesja start|stop|zostalo <min>
/napoj napoje <ile>            | napoje dodaj <ile>
/napoj zlapane <n>             popraw licznik złapań w evencie
/napoj cel dodaj <cena> <nazwa> | cel usun <nazwa>
/napoj stac                    na co Cię stać i ile brakuje
/napoj budzet <zł>             ile kodów, minut i napojów (min/max) za tyle zł
/napoj plan                    najlepsze godziny wejścia (puszki + boss w 30 min)
/napoj trasa                   pełna trasa z kordami i ETA
/napoj regex <wzór|off>        automatyczne liczenie napojów z wiadomości na czacie
/napoj hud [x y]               on/off albo pozycja
```

## Dane
Wszystko jest zapisane w `config/napojhelper.json`: palety, boss, cele, godziny eventów i limity. Plik możesz edytować i wysłać kumplom, żeby mieli te same palety.
Godziny i limity wzięto z regulaminu promocji (puszki :15/:45, max 20 złapań, max 4 aktywne, boss TOP3 64/48/32). Jeśli serwer je zmieni, popraw config.

## Budowanie
```
./gradlew build                 # jar w build/libs
./gradlew runClientGameTest     # test z zrzutem HUD-u (wymaga ekranu / xvfb)
```
