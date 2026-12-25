# Zprávy – osobní čtečka zpravodajských webů (Android)

Aplikace pro vlastní potřebu (instalace APK mimo Google Play, cílový telefon Pixel 10 Pro).
Komunikuj se mnou česky. UI aplikace je česky.

## Technologie
- Kotlin, Jetpack Compose (Material 3), minSdk 26, targetSdk 35
- WebView + androidx.webkit (profily WebView: `ProfileStore`, `WebViewCompat.setProfile`)
- Readability.js 0.6.0 od Mozilly (`assets/readability.js`, Apache 2.0) na rozpoznání článku
- Žádné další knihovny bez zeptání. Žádný backend, žádné API klíče.

## Stav
Verze 0.8.2 (České weby se všemi kategoriemi, bez samostatných Doporučených) jde sestavit. Před změnami chování nebo vzhledu se zeptej.

Sestavení: `gradlew assembleDebug`, `JAVA_HOME` = `%USERPROFILE%\.jdks\jbr-21.0.13.1`.
Java 25 z Android Studia s Gradle 8.11.1 nefungovala.

## Vzhled (podle vzoru)
- Tmavá horní lišta `BarColor` s názvem „Zprávy“, vpravo ikony: Sdílet · Obnovit · Maska (anonymní režim) · ⋮
- Pod ní řádek záložek webů na `TabBarColor`: nevybraná záložka = červený tučný text (`Accent`),
  vybraná = bílý text s červeným podtržením. Záložky se posouvají vodorovně.
- Složka v záložkách má ikonu složky. Weby otevřené složky jsou ve druhém, o něco nižším řádku.
- Při čtení dolů se horní lišta zasune a zůstanou jen záložky, při posunu nahoru se vysune.
  U webu ve složce se zasune i hlavní řádek a zůstane jen řádek složky (když není schovaný).
- Pod záložkami tenký ukazatel načítání stránky.

## Strom menu
```
HLAVNÍ OBRAZOVKA
├─ Horní lišta: Název · Sdílet · Obnovit · Maska · ⋮
├─ Záložky zapnutých webů
│   ├─ klepnutí na aktivní záložku → úvodní stránka webu
│   ├─ podržet a pustit → Pamatovat přihlášení, Blokovat reklamy, Velikost písma… (jen pro tento web), Zapomenout přihlášení,
│   │    Přesunout do složky, Skrýt z lišty (hláška s Vrátit), Upravit web… (detail), Odebrat web… s potvrzením (u složky: Přejmenovat, Smazat složku)
│   ├─ podržet a táhnout → změna pořadí
│   └─ klepnutí na složku → druhý řádek s jejími weby (dalším klepnutím se schová)
├─ Stránka webu: přejetí doleva/doprava → další/předchozí web
└─ ⋮ Menu: Exportovat do PDF (náhled: Článek/Celá stránka, S obrázky/Bez) · Otevřít v prohlížeči (otevřený článek)
     · Přidat a upravit weby · Nastavení

PŘIDAT A UPRAVIT WEBY
├─ Nová složka
├─ Weby a složky ve stejném pořadí jako v liště (zaškrtnutí = v záložkách, tažení za ≡ = pořadí i složka,
│    klepnutí → detail, u složky přejmenovat a smazat)
└─ + Přidat web → České weby (Mapa médií NFNŽ) | Weby ze světa (Wikidata/Datahub) | Zadat ručně (stačí adresa)
     Náhled (s tlačítkem Přidat), po přidání hláška s Otevřít

DETAIL WEBU: název, úvodní stránka (i jazyková verze), kategorie, složka,
  Pamatovat přihlášení, Blokovat reklamy, Zapomenout přihlášení, Odebrat web
  (přepínače a složka platí hned, texty se ukládají; Zpět se na neuložené zeptá a vrací tam, odkud se přišlo)

NASTAVENÍ: po spuštění otevřít (poslední web / první záložku), blokování reklam + aktualizace seznamu (ruční i automatická), výchozí „pamatovat přihlášení“
  pro nové weby, stav podpory profilů, tmavý režim, ztmavit i ostatní weby, velikost písma na webech, velikost hlavního menu, aktualizace katalogu, o aplikaci
```

## Klíčová rozhodnutí
- **Profily WebView** (`Profiles.kt`): každý web má vlastní cookies/úložiště.
  - `src_<id>` = pamatované přihlášení (trvalé), `eph_<id>` = bez pamatování (smaže se při dalším startu),
    `anon_<čas>` = anonymní okno (smaže se po zavření).
  - Profil se musí nastavit hned po vytvoření WebView, před `loadUrl`.
  - Profil nejde smazat, dokud ho používá WebView → `Profiles.delete` ho při chybě odloží na další start.
  - Bez podpory `MULTI_PROFILE` vše běží ve výchozím profilu a anonymní režim se nenabízí.
- **Jazyk webu** se ukládá sám v cookies profilu; uživatel může také nastavit jazykovou verzi úvodní stránky.
- **Blokování reklam** (`AdBlocker.kt`): blokuje podle domén (vestavěný `assets/adhosts.txt` +
  stažený StevenBlack/hosts). Hlavní stránku (`isForMainFrame`) neblokuje nikdy.
  Seznam se obnovuje při startu, když je starší než 7 dní, jen přes neměřené připojení (ETag, aspoň
  10 000 domén, po chybě další pokus za den). Bez WorkManageru.
  Web s vypnutým blokováním má povolené cookies třetích stran (kvůli předplatnému).
- **Výchozí weby** (`DefaultSites` v `Model.kt`): 8 českých webů po první instalaci. Kdo aktualizuje a seznam nemá
  uložený, dostane původních 11 (`beforeUpdate`). Samostatná volba Doporučené byla zrušena, vše je v Českých webech.
- **České weby** (`CzechMedia.kt`): JSON z https://github.com/nfnz/mapamedii (ODC-BY, vždy uvést zdroj).
  Hodnocení A–C se záměrně neukazuje, netýká se důvěryhodnosti. Stahování obou seznamů řeší `Dataset.kt`.
- **Katalog** (`Catalog.kt`): CSV z https://datahub.io/core/news-outlets (Wikidata, CC0,
  aktualizace měsíčně). Sloupce se hledají podle názvu v hlavičce. Zaniklá média se vyřazují.
  Náhled webu z katalogu se otevírá v anonymním okně. Názvy zemí a jazyků se odvozují z `Locale`,
  ne z názvu země v CSV (u médií z více zemí nesedí ke kódu). Obnoví se při otevření po 30 dnech.
- **Jen https** (`SiteWebView.kt`): každá adresa `http://` se při načtení převede na `https://`, uložená
  adresa zůstává. Nešifrované http se nepovoluje a chyby certifikátu se neobcházejí. Když se web
  nenačte, ukáže se vlastní obrazovka (Zkusit znovu, Otevřít v prohlížeči).
- **Lišta** (`Bar.kt`, `TabStrip.kt`): jediné pořadí webů a složek v `bar_v1`, nezávislé na kategoriích.
  Je v něm i vypnutý web, aby si držel místo. Pořadí v `sources_v2` nic neznamená.
  `reconcile` ji srovná se seznamem webů. Aplikace sama žádnou složku nevytváří.
- **Řazení ve správě webů** (`ManageList.kt`): gesto patří celému seznamu (řádek může při posouvání zmizet), tažený
  řádek se kreslí nad ním. Složka má na konci řádek `EndRow`, podle něj se pozná „poslední ve složce“ a „těsně pod ní“.
  Pro TalkBack mají řádky akce Posunout nahoru/dolů.
- **Tmavý režim** (`Theme.kt`): jen podle přepínače, ne podle systému. Weby ho poznají z motivu aktivity
  (`isLightTheme` → `prefers-color-scheme`), ostatní zůstanou světlé.
  Volitelně (`darkenSites`, výchozí vypnuto) je ztmaví WebView samo (algorithmic darkening), u jednoho webu jde
  vypnout (`Source.darken`, volba je vidět, jen když je ztmavování zapnuté). Export je vždy světlý.
- **Zpět na hlavní obrazovce** aplikaci jen schová (`moveTaskToBack`), aby se neztratila rozečtená stránka.
- **Hlášky s tlačítkem** (`notify` v `MainActivity.kt`): Vrátit, Otevřít, jednorázová nápověda k záložkám.
- **Přejíždění** (`SwipeHost.kt`): gesto se stránce vezme, jen když je jasně vodorovné, nezačalo u kraje
  displeje a stránka přes JavaScript potvrdí, že pod prstem není nic posuvného. V nejistotě se nepřepíná.
- **Horní lišta** (`SlidingHeader.kt`): schování řídí svislý tah v `SwipeHost`. Obsah mění výšku jen jednou
  za schování, ne během animace.
- **Velikost hlavního menu** (`MenuScale` v `TabStrip.kt`): mění `LocalDensity` lišty, záložek a jejich nabídek.
  Násobí se s nastavením Androidu, ostatní obrazovky se řídí jen Androidem.
- **Video**: celá obrazovka (`FullscreenVideo.kt`), z oprávnění webu se povoluje jen DRM (kamera, mikrofon
  nikdy). Po klepnutí na stránku smí video začít i se zpožděním, samo od sebe ne
  (hlídá `MEDIA_GUARD_JS`, zámek ve WebView zpožděné spuštění odmítal). Blokované reklamy vrací
  chybu 403, ne prázdný úspěch, aby přehrávače na reklamu nečekaly.
- **Úprava pro export** (`assets/export.js`, `Export.kt`, `ExportScreen.kt`): pracuje s kopií stránky, otevřená
  stránka se nemění. „Článek“ = Readability + vlastní šablona, „Celá stránka“ = kopie bez reklam, prázdných
  rámečků, plovoucích lišt a oken s cookies. Náhled je samostatné WebView se stejným profilem a **bez
  JavaScriptu** (obsah je z cizího webu), tiskne se přímo z něj. Žádná pravidla pro jednotlivé weby.
- **Export**: jen PDF přes systémový tisk („Uložit jako PDF“) a Sdílet. Žádné nahrávání na
  justpaste.it ani jiné veřejné služby (autorská práva, neoficiální API).
- Stav se ukládá do SharedPreferences (`zpravy`). WebView se drží v `WebViewCache` (jedno na web).

## Nápady na později (nedělat bez zeptání)
- Pull-to-refresh
- Režim čtení (jen text článku), uložit na později
