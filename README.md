# Lyrics HUD (Minecraft 1.21.1, Fabric)

Napisy z piosenki granej w Spotify, w formie pigułki na ekranie. Menu: **prawy Shift**.

## Wymagania
- Windows 10 lub 11 i aplikacja Spotify na tym samym komputerze (wystarczy darmowe konto)
- Minecraft 1.21.1, Fabric Loader 0.16+, Fabric API (wersja dla 1.21.1)

## 1. Zbudowanie pliku .jar

### Przez GitHub (nic nie instalujesz)
1. Załóż nowe repozytorium na github.com.
2. Wgraj do niego CAŁĄ zawartość tego folderu, łącznie z folderem `.github`.
3. Zakładka **Actions** -> **build** (jeśli nie ruszyło samo: **Run workflow**).
4. Po zielonym zakończeniu pobierz **lyricshud-jar**, rozpakuj i weź `lyricshud-1.1.0.jar`
   (nie ten z `-sources`).

### Na komputerze
Zainstaluj JDK 21 i Gradle 8.14.3, w folderze projektu wpisz `gradle build`.
Plik pojawi się w `build/libs/`.

Wrzuć `.jar` i Fabric API do folderu `mods`.

## 2. Spotify
Nic nie trzeba konfigurować: włącz aplikację Spotify, puść piosenkę i wejdź do gry.
Status widać w menu w zakładce **Spotify**.

Mod odczytuje utwór z systemowych kontrolek multimediów Windows. W tym celu uruchamia w tle
PowerShell ze skryptem `config/lyricshud-media.ps1` (z `-ExecutionPolicy Bypass`), który tylko
czyta dane. Możesz go otworzyć i sprawdzić. Antywirus może o niego zapytać.

## Menu
- **Wygląd**: styl (Wyspa, Prostokąt, Szkło, Sam tekst), sposób zaznaczania słowa, wielkość,
  szerokość, zaokrąglenie, czcionka, cień, synchronizacja (plus = napisy wcześniej)
- **Pozycja**: suwaki i gotowe ustawienia; można też przeciągać napisy myszą
- **Kolory**: każdy element osobno (RGB + krycie lub HEX `#AARRGGBB`) oraz motywy
- **Elementy**: okładka, paski, tytuł, FPS, ping, ukrywanie przy pauzie

FPS i ping chowają się, gdy z boku pigułki brakuje na nie miejsca.

## Ograniczenia
- Napisy pochodzą z darmowej bazy https://lrclib.net. Nie każda piosenka je ma;
  wtedy widać tytuł i wykonawcę.
- Baza ma czasy całych linijek, więc podświetlanie słów jest szacowane.
- Paski dźwięku to animacja, nie analiza dźwięku.
- Nie działa z odtwarzaczem Spotify w przeglądarce ani z muzyką graną na telefonie.
- Jeśli napisy się spóźniają lub spieszą, popraw je suwakiem **Synchro**.

## Czcionka
Poppins, licencja SIL OFL 1.1 (`assets/lyricshud/font/OFL.txt`).
