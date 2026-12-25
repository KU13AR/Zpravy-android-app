# Zprávy

Osobní Android čtečka zpravodajských webů. Aktuální verze je 0.8.2. Vytvořil Kuba, vibe coded with Claude.

## Co umí
- Záložky s celými weby, řazení tažením, složky a přejíždění prstem mezi weby
- Blokování reklam se seznamem, který se sám aktualizuje
- Oddělené přihlášení pro každý web a anonymní režim
- Videa včetně chráněných (DRM) a přes celou obrazovku
- Horní lišta, která se při čtení schová, a nastavitelná velikost menu
- Tmavý režim, volitelně i pro weby bez vlastní tmavé verze
- Export do PDF: čistý článek, nebo celá stránka bez reklam
- České weby z Mapy médií NFNŽ a katalog světových médií z Wikidat

Návrh, struktura a důležitá rozhodnutí jsou v `CLAUDE.md`.

## Sestavení
Potřeba je Android SDK a Java 21 (Java 25 z Android Studia s Gradle 8.11.1 nefunguje).

```powershell
$env:JAVA_HOME = "$env:USERPROFILE\.jdks\jbr-21.0.13.1"
.\gradlew assembleDebug
```

APK najdete v `app/build/outputs/apk/debug/`. Instaluje se přes starší verzi, data zůstanou.

## Sestavení na GitHubu
Actions → „Sestavit APK“ → Run workflow. Spouští se jen ručně.

**Pozor:** takové APK je podepsané jiným klíčem než APK z počítače, takže ho přes už nainstalovanou
aplikaci nejde nainstalovat. Odinstalováním staré verze přijdete o přihlášení, složky i nastavení.

## Použité části jiných autorů
- [Readability.js](https://github.com/mozilla/readability) od Mozilly (Apache 2.0)
- [StevenBlack/hosts](https://github.com/StevenBlack/hosts), stahuje se za běhu
- České weby: [Mapa médií](https://github.com/nfnz/mapamedii), Nadační fond nezávislé žurnalistiky (NFNŽ), licence [ODC-BY](https://opendatacommons.org/licenses/by/1-0/), stahuje se za běhu
- Katalog médií z [datahub.io](https://datahub.io/core/news-outlets) (Wikidata, CC0), stahuje se za běhu
