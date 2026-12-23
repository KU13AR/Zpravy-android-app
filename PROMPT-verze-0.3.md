# Zadání: Zprávy, verze 0.3

Nejdřív si přečti `CLAUDE.md` a stávající kód v `app/src/main/java/cz/mojezpravy`.
Verze 0.2 už jde sestavit. Všechny změny níže jsou schválené, i když je `CLAUDE.md`
vede jako nápady na později.

Postupuj v pořadí částí 1 až 6 a po každé projekt sestav.

## Obecná pravidla
- Nepřidávej nové knihovny a neměň vzhled ani chování nad rámec zadání.
- Po aktualizaci aplikace musí zůstat uložené weby, jejich nastavení i přihlášení.
- Zachovej oddělené profily webů, `WebViewCache` a tlačítko Zpět.
- Zobrazený web a označená záložka musí vždy souhlasit.
- Přepnutí webu nesmí znovu načíst stránku ani ztratit místo v článku.
- Pokud něco nejde udělat spolehlivě, řekni mi to.

## 1. Oprava adres a katalogu webů

### Weby s chybou ERR_CLEARTEXT_NOT_PERMITTED
Příčina: 42 % webů v katalogu má adresu `http://`, kterou Android v aplikaci blokuje.
Ve vzorku 120 z nich jich 99 fungovalo přes `https://`, 9 jen přes `http://` a 12 vůbec.

- Adresy `http://` převáděj na `https://`: v náhledu, při přidání z katalogu i ručně,
  u už uložených webů a u odkazů na stránkách.
- Změna adresy u uloženého webu nesmí smazat jeho přihlášení ani nastavení.
- Nešifrované `http://` v aplikaci nepovoluj.
- Když se web nenačte, ukaž místo systémové chyby česky srozumitelnou obrazovku
  s tlačítky Zkusit znovu a Otevřít v prohlížeči (tam s původní adresou).
  Chyby certifikátu nikdy neobcházej.

### Špatné názvy zemí
Příčina: `Catalog.countries()` bere název podle prvního média v dané zemi. Když to médium
patří do více zemí, použije se název jiné země. Česko se tak zobrazuje jako „Belgium“
a USA jako „Czech Republic“. Špatně je 23 zemí a název se při přidání webu uloží i jako
jeho kategorie.

- Název země urči z jejího kódu, česky (`Locale`). Zaniklý kód `SU` vynech.
- Země seřaď podle české abecedy (`Collator`), ne podle počtu zdrojů. Počet nech v závorce.
- Předvybrané zůstane Česko. Do výběru země přidej hledání, zemí je skoro 190.
- Přidej položku „Bez uvedené země“ (99 médií, která teď nejde ve výběru najít).
- Kategorie už uložených webů sám neměň. Upozorni mě, ať si je zkontroluju v detailu webu.

### Jazyky
- Jazyky zobraz česky, seřazené podle abecedy, s počtem webů. První zůstane „Všechny jazyky“.
- Přidej „Neuvedený jazyk“: chybí u 32 % médií, takže při výběru jazyka teď zmizí.
- Jazyk porovnávej celý, ne jen jako část textu.

### Seznam webů
- Zruš omezení na 300 výsledků (USA mají přes 2 500 médií).
- Weby dál řaď podle známosti. Stejný web se stejnou adresou ukaž v zemi jen jednou.

## 2. Automatická aktualizace blokování reklam
- Po startu aplikace na pozadí zkontroluj stáří seznamu. Když je starší než 7 dní nebo
  ještě nebyl stažen, stáhni nový. Bez WorkManageru a dalších knihoven.
- Automaticky stahuj jen přes neměřené připojení (Wi-Fi). Případné oprávnění
  `ACCESS_NETWORK_STATE` je schválené.
- Stahování nesmí zdržet start ani načítání webů. Nezměněný seznam nestahuj znovu (ETag).
- Nový seznam použij, jen když je v pořádku (aspoň 10 000 domén). Jinak nech ten starý.
- Při chybě nic nehlas, zkus to znovu nejdřív za den.
- V Nastavení přidej přepínač „Aktualizovat automaticky“ (výchozí zapnuto) a datum poslední
  aktualizace. Ruční tlačítko zůstane a funguje i přes mobilní data.
- Katalog webů aktualizuj při jeho otevření, když je starší než 30 dní. Mezitím ukaž
  uloženou verzi.

## 3. Ikona aplikace
Zdroj: `podklady/ikona.png` (512×512, průhledné pozadí).

- Vytvoř adaptivní ikonu: obrázek v popředí, pod ním jednobarevné bílé pozadí.
- Obrázek zmenši tak, aby se nic neořízlo v kruhu ani v jiném tvaru ikony, hlavně
  nápis NEWS a rohy cedulky. Neměň jeho barvy ani poměr stran.
- V `AndroidManifest.xml` nahraď dosavadní systémovou ikonu `ic_menu_agenda`.
- Přidej jednobarevnou verzi pro tematické ikony Androidu (glóbus a cedulka NEWS).
- Název pod ikonou zůstane „Zprávy“.
- Ukaž mi náhled ikony v kruhu.

## 4. Vlastní pořadí záložek a přetahování

### Pořadí
- Lišta má vlastní uložené pořadí, nezávislé na kategoriích (dnes ho určuje `groupedOrder()`).
- Při aktualizaci převezmi současné pořadí, aby se na první pohled nic nezměnilo.
- Nově přidaný nebo zapnutý web se zařadí na konec lišty.
- Šipky ve Spravovat weby mění pořadí jen v seznamu kategorií, ne v liště.

### Ovládání
- Klepnutí na název webu přepne přímo na něj, i když není sousední.
- Klepnutí na už aktivní záložku webu otevře jeho úvodní stránku (jako dosud).
- Po dlouhém podržení telefon krátce zavibruje a záložka se mírně zvedne:
  - puštění bez pohybu otevře nabídku (jako dosud),
  - tažení do stran záložku přesouvá, ostatní plynule uhýbají a nabídka se neotevře.
- Přetahovat jde všechny záložky, nejen aktivní.
- U kraje displeje se lišta při přetahování sama posouvá.
- Pořadí se uloží hned po puštění. Přesun nepřepne otevřený web.
- Rychlý tah po liště ji dál jen posouvá.
- Lišta se sama posune tak, aby byla aktivní záložka celá vidět, při každém přepnutí webu.

## 5. Volitelné složky v liště
Podobné jako složky v záložkách prohlížeče na PC, s vlastními názvy.

### Složky jsou jen možnost navíc
- Aplikace sama žádnou složku nevytvoří, ani při prvním spuštění, ani po aktualizaci.
- Bez složek vypadá lišta stejně jako dosud.
- Nově přidaný web se objeví jako samostatná záložka, ne ve složce.
- Složka je v liště, jen když obsahuje aspoň jeden zapnutý web. Jinak je vidět jen
  ve Spravovat weby.

### Vzhled a otevření
- Složka je v liště mezi weby, má ikonu složky a svůj název.
- Klepnutí na složku ji označí a pod hlavní lištou ukáže druhý vodorovný řádek s jejími
  weby. Zároveň otevře web, který jsem v ní měl naposledy, poprvé ten první.
- Druhý řádek má stejný styl jako záložky, jen je o něco nižší, a jde posouvat do strany.
- Označená je složka v horním řádku i aktivní web ve druhém. Oba řádky se samy posunou
  tak, aby bylo označené vidět.
- Další klepnutí na otevřenou složku druhý řádek schová nebo znovu ukáže, web zůstane.
- Při přechodu na web mimo složku druhý řádek zmizí.

### Správa
- Ve Spravovat weby jde složku vytvořit, přejmenovat a smazat.
- Dlouhé podržení složky v liště nabídne Přejmenovat a Smazat složku.
- Web jde do složky přidat, přesunout do jiné nebo vyndat v detailu webu a v nabídce
  po dlouhém podržení webu („Přesunout do složky“). Odtud jde založit i novou složku.
- Web je nejvýš v jedné složce. Složky nejdou vkládat do sebe.
- Vyndaný web se v liště zařadí hned za složku. Po smazání složky zůstanou její weby
  v liště na jejím místě a nesmažou se.
- Přetahování z části 4 funguje i pro složky v horním řádku a pro weby ve druhém řádku.
  Přetažením se web do složky ani z ní nepřesune, k tomu slouží nabídka.
- Stávající kategorie (Česko, Svět…) nech beze změny, složky ukládej zvlášť.

## 6. Přepínání webů přejetím prstu po stránce
- Přejetí doleva = další web, přejetí doprava = předchozí web. Klepnutí na záložky funguje dál.
- Pořadí odpovídá liště včetně webů uvnitř složek. Složku není třeba rozbalit, a za jejím
  posledním webem se pokračuje další položkou lišty.
- Při přejetí do složky se objeví její druhý řádek, při odchodu z ní zmizí.
- Stránka se plynule posouvá s prstem. Při krátkém tahu se vrátí zpět.
- Na prvním a posledním webu se dál nic nepřepne.

Přepnutí se nesmí spustit:
- při svislém nebo šikmém posouvání článku,
- při zvětšené stránce, dokud jde posouvat do strany,
- při posouvání fotogalerie nebo jiného vodorovného prvku na webu,
- při systémovém gestu Zpět od kraje displeje.

## Dokončení
1. Zvyš verzi na 0.3 (`versionCode` 3).
   V Nastavení → O aplikaci zobraz tyto tři řádky (první jako nadpis), číslo verze
   ber automaticky z aplikace, ne napevno v textu:
   - Zprávy 0.3
   - Vytvořil Kuba · vibe coded with Claude
   - Osobní čtečka zpravodajských webů s blokováním reklam.
2. Sestav projekt příkazem `gradlew assembleDebug`. `JAVA_HOME` nastav na
   `%USERPROFILE%\.jdks\jbr-21.0.13.1`. Java 25 z Android Studia s Gradle 8.11.1 nefunguje.
3. Aktualizuj `CLAUDE.md`: stav, strom menu, klíčová rozhodnutí a nápady na později.
4. Napiš mi česky, co jsi změnil, co není ověřené na telefonu a co mám vyzkoušet.
   Přidej cestu k novému APK.
