# Napoj Helper — mod Fabric 1.21.11 do Strefy Napojowej (anarchia.gg)

Mod tylko po stronie klienta, który **wyświetla informacje**. Niczego nie klika i nie chodzi za Ciebie.

![HUD](release/hud-screenshot.png)

## Instalacja
1. Fabric Loader ≥ 0.17 dla **1.21.11** + **Fabric API** (0.141.x+1.21.11).
2. Wrzuć `release/napoj-helper-1.0.0.jar` do folderu `mods`. W Dawn Client do folderu modów, z którego klient ładuje mody Fabric.

Film z działania: `release/demo.mp4`.

## Co pokazuje HUD
- **Karty eventów** z ikoną, kolorem, odliczaniem i paskiem postępu. Rozwinięta (opis i nagroda) jest tylko karta najbliższego albo trwającego eventu, reszta zajmuje jedną linijkę. Eventy bez znanych godzin są ukryte, dopóki nie trwają (wykrywane ze scoreboarda).
  Domyślne eventy: Łapanie puszek (:15/:45), Miniboss (:00/:30), Event drużynowy, Event 4 i Event 5. Ostatnie trzy czekają, aż uzupełnisz im godziny przez `/napoj event`.
- **Twój czas w strefie** (30 min, ostrzega 5 min i 1 min przed końcem).
- **Napoje** (ze scoreboarda, z ✔) i ile brakuje do celu.
- **Lama** ze scoreboarda: strzałka i dystans.
- **Palety (entity):** mod sam wykrywa palety w świecie, zapisuje je, wyznacza trasę i pokazuje, czy paleta jest dostępna albo za ile wróci. **Sam mierzy czas odnowienia**: entity znika, potem wraca, a mod zapamiętuje, ile to trwało.

## Palety jako entity
Domyślnie paletą jest każde entity, które ma w typie, bloku, nazwie albo tekście słowo `palet` (np. hologram „Paleta z puszkami”).
Jeśli twoje palety nie wykrywają się same:
- celuj w nie i wciśnij **J** (działa dla entity z hitboxem), albo
- wpisz `/napoj skanuj`. Pokaże listę entity obok, a wtedy wpisz `/napoj skanuj ucz <nr>`.
- `/napoj skanuj slowo <słowo>` dodaje lub usuwa słowo kluczowe, a `/napoj skanuj auto` włącza lub wyłącza wykrywanie.

## Okno ustawień (klawisz H albo /napoj gui)
Przeciągasz HUD myszką, a suwakami ustawiasz skalę, przezroczystość tła i liczbę palet na liście. Możesz włączyć tryb kompaktowy i włączać albo wyłączać każdą sekcję i każdy event osobno. Jeśli HUD nie mieści się na ekranie, sam się zmniejsza.

## Eventy
```
/napoj event                                  lista eventów
/napoj event <id> godziny 15,45 08:15 23:45   minuty startu + od/do
/napoj event <id> nazwa|opis|nagroda <tekst>
/napoj event <id> ikona minecraft:diamond
/napoj event <id> trwa <min>                  ile minut trwa
/napoj event <id> slowo <tekst>               słowo na scoreboardzie = event trwa
/napoj event <id> pokaz                       pokaż/ukryj
```

## Scoreboard (działa z Dawn Client)
Mod czyta scoreboard **z danych, które wysyła serwer**, a nie z obrazu na ekranie. Nieważne, gdzie w Dawn przesuniesz scoreboard, jak go przeskalujesz albo czy go schowasz: odczyt działa tak samo.
- **Napoje:** linia ze słowem `napo` (np. „Napoje: 1 234”, „Napoje: 1.2k”). Liczba może też być w następnej linii. Wynik nadpisuje licznik w HUD.
- **Lama:** linia ze słowem `lam`. Kordy mogą być w tej samej albo w następnej linii, jako `x y z` albo `x z`. W HUD pojawia się strzałka i dystans do lamy.
- **Obserwowane linie:** linie z obserwowanymi słowami (event, boss, puszk, palet, strefa, czas) są przepisywane do HUD jako `SB: ...`.
- Tekst czytany jest jak w vanilli, razem z prefiksami i sufiksami drużyn, których serwery używają do linii scoreboarda.

```
/napoj sb                      pokaż, co mod widzi na scoreboardzie + co wykrył
/napoj sb napoje <słowo>       inne słowo dla linii z napojami
/napoj sb lama <słowo>         inne słowo dla linii z lamą
/napoj sb wynik                bierz liczbę z prawej (czerwony wynik), gdy w linii nie ma liczby
/napoj sb obserwuj <słowo>     dodaj/usuń słowo do pokazywania w HUD
/napoj sb linie                pokaż/ukryj linie SB w HUD
/napoj sb on|off
```
Jeśli coś się nie wykrywa, wpisz `/napoj sb`. Pokaże dokładny tekst linii, a wtedy ustawisz właściwe słowo.

## Klawisze (zmienisz w Opcje → Sterowanie → Napoj Helper)
| Klawisz | Akcja |
|---|---|
| J | naucz paletę (celuj w entity) / dodaj blok |
| H | ustawienia HUD |
| O | ręcznie: najbliższa paleta zebrana |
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
