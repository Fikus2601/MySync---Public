# Přehled změn

## 1.6.1 – 1. 1. 2027
- Kontextová heuristika cadence lock: samotná shoda při chůzi již není varováním, vyhodnocuje se i tep v okolí, rychlost, kadence a dostupný sklon.
- Rozpoznání navazujících epizod poloviční kadence bez přemosťování přerušení záznamu. Vysvětlení důvodu a samostatný neutrální stav pro nepotvrzenou shodu.
- Rozšířené syntetické regresní testy, ochrana proti falešným varováním a zachování podpory běhu a cyklistiky.

## 1.6 – 1. 1. 2027
- Chůze jako samostatný sport v nastavení, přehledech, filtrech, validaci FIT a průzkumníku. Výchozí synchronizace vypnutá.
- Heuristika cadence lock pro chůzi, běh a cyklistiku, graf tepu a kadence, podezřelé úseky a přehled snímačů. Bez úprav souboru.
- Nová verze denní cache obsahuje i chůzi; místní potvrzení přenosu a historie se zachovávají.

## 1.5.7 – 1. 1. 2027
- Swipe historie odkrývá červenou plochu, bílou ikonu koše a text Smazat; krátký pohyb neodstraní položku.
- Kompletnost hlavního přehledu respektuje období a sporty z Aktivit; filtr stavu statistiku nemění.
- Na hlavním přehledu je možné obnovit údaje za vybrané období. Funkce periodické synchronizace zůstává stejná.

## 1.5.6 – 1. 1. 2027
- Uložení filtrů Aktivit napříč spuštěními, včetně vlastního rozsahu.
- Přejetí doleva nebo dlouhé podržení skryje vybraný záznam historie; vrácení do 2 sekund.
- Technická potvrzení, stav zpracování a data v obou službách beze změny.
- Osobní sestavení používá původní loga, veřejný zdrojový kód neutrální ikony.

## 1.5.5 – 1. 1. 2027
- Hromadná kontrola neověřených originálních FIT ve vybraném období a sportech pouze čtením z obou služeb.
- Shoda skutečných bajtů po rozbalení gzip potvrzuje identitu originálu; odlišnost nebo chyba nevyvolá přepis, výsledek je v historii a detailu.
- Sdílený ukazatel průběhu synchronizace, kontroly FIT a čekající analýzy s počty, časem, orientačním odhadem, bezpečným zastavením a souhrnem.
- Během operace se nepřekresluje celý obsah záložky při každé změně stavu, historie nebo aktivity.
- Zachován trvalý podpis verze 1.5.4.

## 1.5.4 – 1. 1. 2027
- Začátek čisté veřejné historie s výhradně syntetickými testovacími daty; licence MIT a bezpečnostní dokumentace.
- Změna klíče nebo odstranění účtu čistí místní osobní data; úplný reset, odvolání přístupů ke sdíleným FIT a limit jejich cache.
- Přímé HTTPS požadavky pouze na povolené prvo­stranné API domény a cesty.
- Omezení velikosti CSV exportu, možnost přerušení a dodatečné limity zpracování FIT.
- Vlastní modré/červené ikony služeb namísto nepodložených licencí jejich log.
- Nový trvalý podpis vydání; přechod z 1.5.3 vyžaduje odinstalování.

## 1.5.3 – 31. 12. 2026
- Oficiální Intervals.icu: logo nadále otevírá aplikaci; historie a detail aktivity vždy otevírají přesný detail ve webovém prohlížeči. Testované nativní odkazy neotevřely správnou aktivitu.
- Subintervals zůstává výchozí a otevírá nativní detail s webovým fallbackem; volba Web a Garmin beze změny.
- Upřesněna informace v nastavení a doplněny regresní testy směrování.

## 1.5.2 – 31. 12. 2026
- Oprava odkazu na detail aktivity pro oficiální Intervals.icu: HTTPS cesta obsahuje prefix /app/ podle manifestu APK 1.2.
- Webový fallback zachovává přesnou původní adresu /activities/{id}; Subintervals, Garmin, volba cíle a spouštění logem beze změny.

## 1.5.1 – 31. 12. 2026
- Nastavení preferovaného cíle Intervals: Subintervals (výchozí), Intervals.icu nebo pouze web.
- Volba se ukládá do telefonu a platí pro logo služby i detail aktivity z historie a přehledu aktivit.
- Pokud vybranou aplikaci nebo konkrétní detail nelze otevřít, odkaz směřuje přímo do prohlížeče; nepoužije se jiná sportovní aplikace.
- Zachováno otevírání Garminu, podpis a všechny funkce verze 1.5.

## 1.5 – 31. 12. 2026
- Průzkumník originálního FIT v detailu aktivity, offline otevření vlastního FIT/ZIP, uložení a sdílení souboru beze změny.
- Přehled zpráv a polí, CRC, vyhledávání a kategorie, technické parametry, grafy, jednotlivé raw hodnoty a CSV.
- Kontrola kvality dat včetně dechové frekvence, SSL, nulových hodnot a konstantních průběhů.
- Přehled metadat zapisujícího zařízení a snímačů, baterie, firmware, protokolu a indexů.
- Porovnání dostupnosti a pokrytí polí dvou lokálních souborů; neznámá pole a developer data zůstávají dostupná.
- Dekodér oddělený od synchronizace, zachovaný podpis, API klíče, nastavení a funkce 1.4.

## 1.4 – 31. 12. 2026
- Přehled kompletnosti za sedm dní a samostatná záložka Aktivity se skutečnými seznamy Garmin a Intervals, výběrem období a sportu.
- Jednoznačné párování podle původu a Garmin ID, šest stavů včetně neověřeného FIT a chybějícího importu.
- Offline denní snímky, čas načtení a upozornění na neúplná nebo neaktuální data.
- Detail aktivity, stav jednotlivých fází, prokliky a bezpečná ruční synchronizace pouze vybrané aktivity.
- Trvalé potvrzení zpracování nezávislé na omezené délce historie, zachovaný podpis a funkce 1.3.1.

## 1.3.1 – 31. 12. 2026
- Přímý detail v Subintervals přes vlastní schéma `subintervals://activity/{id}`; stávající HTTPS a webové odkazy jako záloha.
- Malá loga Garmin Connect a Intervals.icu na tlačítkách historie a posledních synchronizací.
- Zachování identifikátoru, podpisu, nastavení, historie a synchronizační logiky 1.3.

## 1.3 – 31. 12. 2026
- Univerzální kontrola zpracování souboru bez závislosti na vlastních metrikách; kompletní originální FIT zůstává beze změny.
- Obecné výsledky Hotovo, Již aktuální, Čeká na zpracování a Chyba zpracování. Zjednodušení starších záznamů, opakování nevyřešených kontrol bez nového FIT.
- Loga v přehledu fungují jako zkratky do Garmin Connect a Intervals. Přednost Subintervals, následně oficiální aplikace Intervals a web.
- Tlačítka Garmin a Intervals u konkrétních aktivit; pokus otevřít detail nativně s přesným webovým odkazem jako záložní variantou.
- Zachování podpisu, klíčů, sportů, barevných motivů a opravy validace plavání z 1.2.1.

## 1.2.1 – 31. 12. 2026
- Oprava validace bazénového plavání: při rozdílném čase relace a časového záznamu přijme přesnou shodu časové osy (v rámci stávajících tolerancí), pokud je záznam konzistentní s FIT relací.
- Zachování kontroly Garmin ID, zdroje, sportu, startu a vzdálenosti. Přesná chybová hlášení s hodnotami a odchylkami.
- Regresní test bazénového plavání s odlišnou časovou osou; běh a ostatní sporty beze změny.

## 1.2 – 31. 12. 2026
- Ověření nové analýzy Intervals po úspěšném nahrazení FIT; odlišení přenosu od zpracování.
- Zelený, žlutý a červený stav v historii a počty čekajících/chybných ověření.
- Kontrola SSL, SSL %, Staminy, aerobního/anaerobního efektu a VO2 Max podle přítomnosti dat v původním FIT.
- Trvalá fronta odložených kontrol, opakování při následující synchronizaci a ruční kontrola bez dalšího nahrávání FIT.
- Volitelná kontrola vlastních metrik; oznámení po potvrzení zpracování.
- Zachování nastavení, historie, sportů a trvalého podpisu.

## 1.1 – 31. 12. 2026
- Běh, cyklistika, plavání a silový trénink s nezávislými přepínači; výchozí pouze běh.
- Stejný filtr pro ruční a automatické přenosy, pozastavení automatizace bez vybraného sportu.
- Kontrola typu FIT, délky trvání a shody vzdálenosti podle sportu; posilovna bez vzdálenosti a indoor cyklistika s nulovou vzdáleností.
- Přehled aktivních sportů na hlavní obrazovce, obecné popisky a historie pro všechny podporované aktivity.
- Stejný identifikátor a podpis jako 1.0 pro zachování klíčů a nastavení.

## 1.0 – 31. 12. 2026
- Přejmenování FIT Sync na MySync, samostatný identifikátor a trvalý podpis 1.0.
- Autentizovaná kontrola Garminu a Intervals, loga služeb a přehled stavu.
- Lokální šifrované ukládání API klíčů a časově omezeného tokenu.
- Automatická synchronizace běhů za vybrané období a ruční synchronizace od/do.
- Lokální historie, deduplikace a stav čekajících aktivit.
- Režim podle systému, světlý a tmavý, pět pastelových motivů.
- Nastavení intervalu, Wi-Fi a oznámení, odkazy do Intervals.
- Bezpečná výměna souboru na existující aktivitě, validace FIT a regresní testy.

## 0.1 – 31. 12. 2026
- Testovací FIT Sync: Garmin Personal API, ruční náhrada FIT ověřené aktivity.
- Ověřená dostupnost ztráty rychlosti při kroku a poměru ztráty přes Intervals MCP.
