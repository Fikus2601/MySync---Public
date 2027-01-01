# MySync 1.6.1

Datum aktualizace 1. 1. 2027

MySync synchronizuje originální FIT soubory sportovních aktivit z Garmin Connect do existujících aktivit v Intervals.icu. Je určená pro Android 10 a novější. Pravidelná synchronizace funguje bez počítače a bez vlastního serveru.

## Nově ve verzi 1.6.1

- **Kontextová detekce cadence lock:** nejméně 60 s a 80 % vzorků v toleranci ±4 bpm tvoří kandidáta, nikoli automaticky varování. Při chůzi samotná shoda (i s plnou kadencí a vysokou korelací) nestačí.
- Okolní 30sekundové bloky porovnávají rozdíl tepu nejméně 10 bpm, podobnou kadenci (±5 jednotek FIT), rychlost (±0,35 m/s nebo 12 %), a dostupný odhad sklonu (±5 procentních bodů). Pro přímou kadenci při chůzi lze využít až 90 s souvislého okolí a navazující opakování při podobném pohybu. Zastavení a mezery nepřemosťuje.
- Běh a cyklistika dále vyhodnocují přímou i dvojnásobnou kadenci. Dlouhodobá dynamická shoda (120 s, shoda ≥85 %, rozsah ≥8, korelace ≥0,8) sama znamená nanejvýš podezření. Vysoké podezření vyžaduje kontext, stabilní rychlost a potvrzení oběma hranami nebo dynamickou shodou; chybějící údaje nesmí být prezentovány jako ověřený sklon.
- Karta odlišuje samotnou shodu, podezření a vysoké podezření, vysvětluje okolní rozdíl tepu, stabilitu pohybu a případné opakování. Heuristika nemůže záznam potvrdit jako chybný ani určit konkrétní vadný snímač.

## Nově ve verzi 1.6

- **Chůze** je pátý samostatný sport (Garmin walking, FIT sport 11, Intervals Walk). Synchronizace chůze je ve výchozím stavu vypnutá. Ve filtrech Aktivit lze chůzi zobrazit a prozkoumat její originální FIT i při vypnuté synchronizaci. Turistika (Hike) zůstává samostatný nepodporovaný sport.
- **Průzkumník FIT → Přehled → Tep a kadence · cadence lock** porovnává spárované časové řady standardního tepu a kadence u chůze, běhu a cyklistiky. Testuje přímou kadenci i dvojnásobek (FIT může ukládat frekvenci cyklů kroku). Kontrola vyžaduje platný CRC, jednu relaci a alespoň 60 s spárovaného času s 15 vzorky; mezery přes 10 s odděluje.
- Graf ukáže tep a vhodný násobek kadence, čas podezřelých úseků, shodu a dostupné snímače. FIT nepřepisuje.
- Staré denní přehledy nemají záznamy chůze, proto se při aktualizaci načtou znovu za vybrané období. Přenosy, klíče, nastavení a historie zůstávají zachovány.

## Nově ve verzi 1.5.7

- Při přejetí záznamu historie doleva se pod posouvanou kartou odkrývá červené pozadí s bílým košem a textem **Smazat**. Krátké gesto kartu vrátí zpět; delší gesto ji skryje a nabídne dvousekundové vrácení.
- Karta **Kompletnost aktivit** na hlavní obrazovce využívá stejný výběr období a sportu jako Aktivity. Filtr stavu mění pouze seznam, ne jmenovatel kompletnosti. Chybějící denní přehledy se načtou při vstupu do těchto obrazovek, pokud jsou dostupné obě služby; tlačítko obnovení umožňuje aktualizovat data ručně.
- Nastavení rozsahu automatické synchronizace a podporovaných sportů se tím nemění.

## Nově ve verzi 1.5.6

- Výběr období, sportu a stavu v Aktivitách se automaticky ukládá. Relativní období se posouvá podle aktuálního data, vlastní rozsah zůstává stejný. Ani vstup z přehledu výběr neresetuje.
- Starý záznam přenosu lze skrýt z historie přejetím doleva nebo dlouhým podržením. Na dvě sekundy se zobrazí možnost **Vrátit zpět**. Originální aktivita, potvrzení FIT, čekající kontroly a technická evidence chyby zůstávají nedotčeny. Nový výsledek synchronizace se zobrazí jako nový záznam.
- Veřejná varianta používá neutrální ikony služeb; osobní varianta s původními logy není publikována v tomto repozitáři.

## Nově ve verzi 1.5.5

- V záložce **Aktivity** zvol období a sport a stiskni **Ověřit všechny neověřené**. MySync nejprve obnoví seznam a u jednoznačně spárovaných neověřených aktivit porovná originální FIT Garmin s originálem uloženým v Intervals (GET /activity/{id}/file, nikoli vygenerovaný export). Přenos se nespouští.
- Shodný soubor a potvrzená analýza obnoví místní evidenci. Pokud analýza ještě neproběhla, zůstane čekající kontrola. Odlišné či nedostupné soubory zůstanou neověřené; důvod je v detailu a historii. Odlišnost byte po bytu sama o sobě neprokazuje, které metriky chybí.
- Pokud jsou nalezeny odlišné soubory, souhrn nabídne samostatnou synchronizaci období s potvrzením. Synchronizace se řídí povolenými sporty, nikoli filtrem přehledu; již evidované přenosy standardně přeskočí. Hromadné ověření je pouze čtení.
- Synchronizace, hromadné ověření a kontrola čekajícího zpracování mají společný ukazatel průběhu: zpracováno/celkem, aktuální aktivita, výsledky, čas a orientační odhad zbývající doby po prvních dvou aktivitách. Počáteční načítání nemá známý počet aktivit. Rozhraní během operace aktualizuje jen tento panel; seznamy se obnoví po skončení.
- **Zastavit** nepřeruší již odeslaný síťový požadavek; další aktivita se nezačne a průběžně uložená potvrzení zůstanou. Již přijaté FIT soubory čekající na zpracování zkontroluje další synchronizace. Ruční kontrola čekajícího zpracování zpracuje nejvýše 25 požadavků v jednom kole.
- Aktualizace z 1.5.4 zachovává podpisový klíč, balíček i uložená nastavení.

## Instalace a první spuštění

1. Stáhni podepsané APK a nainstaluj jej. Android může vyžadovat povolení instalace z konkrétní aplikace, například Google Disku.
2. V Nastavení otevři Zadat nebo změnit API klíče.
3. Zadej Garmin Connect Personal API klíč a Intervals.icu API klíč. Klíče zůstávají zašifrované v úložišti aplikace pomocí Android Keystore. Nejsou obsažené v APK ani v repozitáři.
4. Na přehledu stiskni Ověřit připojení. Obě služby musí odpovědět na autentizovaný požadavek.
5. Stiskni Synchronizovat nyní. Výchozí období zahrnuje dnešek a šest předchozích dnů.
6. V historii ověř výsledek a otevři dokončenou aktivitu v Garmin Connect nebo Intervals. Vlastní metriky může Intervals z originálního FIT doplnit podle tvého nastavení.

**Důležité při přechodu z verzí 1.0–1.5.3:** původní podpisový klíč není dostupný. Oficiální 1.5.4 je podepsaná novým trvalým klíčem. Android nepovolí přímou aktualizaci starého podpisu; nejprve odinstaluj původní MySync a následně nainstaluj 1.5.4. Před odinstalováním si zajisti oba API klíče a případné požadované exporty. Místní historie a nastavení budou odstraněny, aktivity v Garminu a Intervals zůstanou beze změny. Budoucí aktualizace musí používat tentýž nový podpis. Nepoužívej náhodně podepsané sestavení třetích stran.

MySync je neoficiální open-source projekt pod licencí [MIT](LICENSE), bez garance nezávislé bezpečnostní certifikace. Před instalací zkontroluj kontrolní součet a veřejný otisk certifikátu v [CHECKSUMS.md](CHECKSUMS.md). GitHub Actions sestavuje nepodepsaný artefakt pouze pro kontrolu kompilace, nikoli instalační vydání.

## Synchronizace

- Stávající oficiální propojení Garmin Connect → Intervals.icu ponech zapnuté.
- MySync při kontrole načte aktivity obou služeb. V Nastavení → Synchronizované sporty vyber nezávisle běh (silnice, trail, pás), cyklistiku (silnice, MTB, gravel, virtuální i indoor jízdy, elektrokola a další cyklistické typy), plavání (bazén a otevřená voda) a silové cvičení a chůze. Ve výchozím stavu je zapnutý pouze běh, také po aktualizaci z 1.0.
- Výběr se uplatní při další kontrole, ruční i automatické. Vypnutí sportu nemění historii ani již přenesené aktivity; vypnutí všech sportů pozastaví plánované přenosy. Multisport, samostatné kardio a jiné sporty nejsou podporovány.
- Odpovídající aktivitu hledá podle přesného Garmin ID a původu GARMIN_CONNECT. Při duplicitním ID se nic nepřepisuje.
- Originál stáhne přes Garmin Personal API, ověří CRC, typ sportu, čas zahájení (tolerance 3 s), délku trvání (5 s, elapsed time nebo odpovídající timer time) a vzdálenost (20 m, pokud je relevantní). Silový trénink vzdálenost nepotřebuje, indoor cyklistika může mít nulovou vzdálenost. Nepodporovaný, vícesekční nebo neúplný FIT odmítne. U bazénového plavání navíc dovolí shodu začátku a délky skutečného časového záznamu, pokud je tento záznam konzistentní s FIT relací (rozdíl nejvýše 60 s) a s časovou osou Intervals (nadále tolerance 5 s pro dobu a 3 s pro start). Ostatní sportovní a bezpečnostní kontroly zůstávají stejné. Historie při nesouladu uvádí konkrétní hodnoty a rozdíl.
- U existující aktivity použije POST /api/v1/activity/{id}/file. Ručně upravené intervaly a vlastní pole ponechá. Samostatnou aktivitu nevytváří.
- Aktivity zatím neimportované Intervals zůstanou v čekajících. Výsledky úspěšných přenosů se evidují lokálně podle dvojice ID. Pokud chceš přenos opakovat, v dialogu Synchronizovat období zvol Znovu přenést i již synchronizované aktivity.
- Rozsah ruční kontroly je maximálně jeden rok a nejvýše 20 stran z Garmin API (99 aktivit na stranu). Pro rozsáhlou historii použij kratší období.
- V historii se vede až 500 posledních výsledků a chyb. Při výpadku služby se další zápis neprovede, další periodická kontrola zkusí nezpracované aktivity znovu.
- Originální FIT se přenáší beze změny včetně všech známých i neznámých metrik. MySync nevyžaduje ani nezakládá vlastní položky v Intervals.

## Kontrola zpracování

Po úspěšném nahrání aplikace uloží potvrzení přenosu a požadavek na ověření do lokálního úložiště. Pomocí GET /api/v1/activity/{id} ověří identitu aktivity, stav `analyzed` (u nového FIT musí být novější než před nahráním), a případnou chybu synchronizace. Pokud je nový soubor shodný s existujícím, stačí potvrzení již provedené analýzy.

- **Hotovo**: nový originální FIT přenesen, analýza potvrzena.
- **Již aktuální**: server ponechal identický FIT a jeho analýza je potvrzena.
- **Čeká na zpracování**: analýza zatím není potvrzena nebo kontrolní API dočasně neodpovídá. Při další synchronizaci se aktivita kontroluje bez stahování a nahrávání FIT. Stav přetrvá restart aplikace.
- **Chyba zpracování**: explicitní chyba Intervals či nesoulad identity, nebo výsledek nebyl potvrzen do 24 hodin (při nejbližší kontrole). Jde i o chybu ověření, nikoliv nutně chybu samotného přenosu. Podrobnost vysvětlí důvod.
- Tlačítko Ověřit zpracování v přehledu a historii zkontroluje čekající nebo chybové aktivity bez nového přenosu. Jedna kontrola zpracuje nejvýše 25 starších záznamů, ruční kontrola respektuje nastavení Wi-Fi.
- Kontrola zpracování je nezávislá na konkrétních vlastních metrikách. Při vypnutí automatických přenosů nebo všech sportů zůstává k dispozici ruční kontrola.
- Úspěšné přenosy z předchozích verzí zůstávají v historii, bez zpětného tvrzení o nové kontrole. Pro nový test starého FIT použij ruční období s volbou Znovu přenést; server může identický FIT ponechat beze změny. Uživatelský příkaz „Znovu zpracovat soubor“ je jiná operace a MySync jej nepředstírá.

Při aktualizaci na 1.3 se dřívější výpisy metrik v historii nahradí obecným popisem. Staré nepotvrzené kontroly se opět zařadí k ověření podle obecného pravidla (bez opakovaného nahrávání). Skutečné chyby samotného přenosu a jejich diagnostika zůstávají. Úspěch potvrzuje zpracování souboru podle API, nikoli výpočet nebo dostupnost každé uživatelské metriky.

## Zkratky do dalších aplikací

- Na přehledu otevře klepnutí na ikonu Garmin Connect nebo Intervals.icu příslušnou nainstalovanou aplikaci, případně web. V Nastavení → Otevírání odkazů lze vybrat Subintervals (výchozí), Intervals.icu nebo Webový prohlížeč. Volba je trvalá a platí také v historii a detailu aktivity. Pokud vybraná aplikace není dostupná, použije se přímo prohlížeč, nikoli druhá sportovní aplikace.
- V historii a detailu aktivity otevřou tlačítka Garmin a Intervals s malými ikonami přesnou aktivitu v příslušné službě. Subintervals používá ověřený nativní odkaz `subintervals://activity/{id}`; pokud jej nelze otevřít, použije se web. Při volbě oficiálního Intervals.icu otevře ikona nainstalovanou aplikaci, ale odkaz na konkrétní aktivitu od verze 1.5.3 vždy směřuje do prohlížeče na `https://intervals.icu/activities/{id}`. Diagnostika na telefonu potvrdila, že testované nativní odkazy v Intervals.icu 1.2 neotevírají požadovaný detail. Volba Web používá prohlížeč pro ikonu i aktivitu. Web otevře obecný prohlížeč; pokud žádný není vybrán jako výchozí a je jich více, nabídne se jejich výběr. Pokud žádný není k dispozici, odkaz se neotevře. Chování Garmin Connect zůstává stejné.
- Zkratky neobsahují API klíče, pouze standardní webovou adresu a ID aktivity. Přihlášení zajišťuje cílová aplikace nebo prohlížeč.

## Kompletnost aktivit (1.4)

- Na úvodním přehledu je stav za posledních sedm kalendářních dní. Nová záložka Aktivity porovnává seznamy Garmin a Intervals, i když historie MySync zatím žádný přenos neeviduje.
- Rozsah: dnes, 7, 30, 90 dní a vlastní období do jednoho roku. Výchozí filtr respektuje povolené sporty; pouze pro čtení lze zobrazit všechny čtyři podporované sporty nebo jednotlivý sport. Přenosy se nadále řídí nastavením sportů.
- Garmin je jmenovatel kontroly: jedinečná ID záznamů podporovaných sportů (ruční aktivity jsou vyloučeny). Intervals je počet těchto aktivit s alespoň jedním odpovídajícím Garmin ID a původem GARMIN_CONNECT. Nezapočítávají se jiné zdroje, Intervals-only položky jsou zobrazeny zvlášť. Duplicita různých Intervals ID či nesoulad sportu je chyba, nikoli potvrzený FIT.
- Hotovo znamená uložené potvrzení přenosu a analýzy pro konkrétní dvojici ID a nezjištěnou novější chybu. Samotné pole analyzed, existence aktivity v Intervals nebo dřívější příznak done nestačí. Starší potvrzení verze 1.2 a 1.3 se převezmou z dochovaných ověřených záznamů; starší nebo nezaznamenané originály budou konzervativně označeny jako FIT neověřen. Kontrola nepřepočítává každou metriku ani neporovnává hash souboru na serveru.
- Stavy: Hotovo, Čeká na zpracování, Chybí v Intervals, FIT neověřen, Chyba a Pouze v Intervals. Procento je podíl potvrzeného zpracování ze zaznamenaných Garmin aktivit. Při neúplném pokrytí období se procento nezobrazuje; prázdný den není vydáván za 100 %.
- Obnovit přehled pouze čte seznamy, nespouští přenosy. Přehled se aktualizuje také ze seznamů načtených při běžné synchronizaci. Při kontrole kratšího období končícího dnes se pro přehled načte alespoň sedm dní, rozsah samotných přenosů se nemění.
- Denní snímky se ukládají lokálně, nejvýše 740 naposledy načtených dní; data lze prohlížet i offline. Zobrazuje se rozsah pokrytí a čas aktualizace, neúspěšná kontrola nenahradí poslední úspěšný přehled. Změna kteréhokoli API klíče odstraní historii, frontu ověřování, denní snímky, potvrzení a dočasné sdílené FIT soubory předchozího účtu. Volby uživatele a vzhled zůstávají.
- Detail aktivity ukazuje jednotlivé fáze přenosu, diagnostiku a odkazy do Garminu a Intervals/Subintervals. Tlačítko Synchronizovat aktivitu vyžaduje potvrzení, znovu načte shodu a přenese výhradně zvolený originální FIT po standardní bezpečnostní validaci. U chybějících či nejednoznačných importů se žádná nová aktivita nevytváří.
- Přehled neobsahuje uložené FIT soubory ani GPS trasy – zatím jen nezbytné identifikátory, názvy, data, sport, souhrn a stav. Průzkumník v 1.5 načítá soubor pouze na vyžádání.

## Průzkumník FIT (1.5)

- Aktivity → detail → Prozkoumat FIT soubor načte původní záznam z Garmin Connect na vyžádání. Uložení a sdílení zachovává přesné bajty rozbaleného originálu. Přenos i kontrola používají existující Garmin Personal API klíč; průzkumník nevolá žádnou změnu aktivity.
- Aktivity → Otevřít vlastní FIT soubor pracuje i bez API klíčů a internetu. Přijímá FIT nebo ZIP s jediným FIT. Limit 24 MB po rozbalení, nejvýše 2 miliony zpráv a 8 milionů hodnot; nepodporované vícedílné soubory a strukturálně poškozené soubory jsou odmítnuty. Nesouhlas CRC je zřetelně označen, pokud lze strukturu jinak přečíst.
- Přehled počítá typy zpráv, record záznamy a kombinace message/field/developer index s reálnými hodnotami. Katalog vybraných veřejně popsaných polí identifikuje běžné sportovní metriky; ostatní zobrazuje podle ID a skutečného drátového typu. Vývojářská pole s popisem jsou dekódována z field_description, nepopsané formáty zachovávají raw hex. Mapování SSL a staminy bylo ověřeno na vzorových Garmin FIT; u dalších proprietárních polí (např. VO₂max) se neodhaduje jednotka ani význam.
- Metriky: hledání, kategorie, detail s platností jednotlivých hodnot, statistikou skalárních čísel, zjednodušeným grafem podle pořadí record, technickými parametry a jednotlivými hodnotami stránkovaně. Nula je platnou hodnotou, pokud daný FIT typ nulu nevyhrazuje jako sentinel.
- Kontrola kvality odlišuje nezaznamenaná pole, chybějící a neplatné hodnoty, neznámý formát, úplná data a konstantní průběhy vybraných metrik. Konstantní průběh je pouze podnět k prověření, nikoliv diagnóza vadného snímače. Pokrytí je vztažené k počtu zpráv daného typu, ne ke skutečné délce aktivity.
- Snímače: dostupná metadata file_id/device_info, typ připojení, firmware, baterie, produkt a index. Opakované záznamy se seskupují; různé identifikátory mohou patřit různým logickým záznamům stejného zařízení. Sériová čísla jsou v přehledu maskována; raw data zůstávají dostupná v metrikách a exportu. Evidence snímače nedokazuje původ konkrétní metriky.
- Porovnání: zvol druhý FIT/ZIP z telefonu, například export z Intervals. Porovnává přítomnost a pokrytí polí, nikoli časově zarovnané hodnoty. Developer fields se párují jen podle identifikátoru aplikace a popisu.
- CSV přehled, CSV hodnot vybraného pole a CSV všech zaznamenaných polí. Každý CSV export je omezen na 64 MiB a lze jej přerušit; při přerušení nebo překročení limitu může cílový soubor zůstat neúplný. Soubor se zpracovává v paměti, sdílení explicitně vytváří dočasnou privátní kopii (celkem nejvýše 64 MiB, odstranění a odvolání oprávnění starých kopií při příštím spuštění/sdílení; lze odstranit i v nastavení). Data mohou obsahovat GPS, zdravotní informace a identifikátory. MySync neprovádí editaci FIT.
- Nezávislý čtecí dekodér používá omezený katalog veřejných faktických identifikátorů FIT; nepřebírá ani nedistribuuje Garmin SDK. Nepočítá virtuální odvozená pole z nahromaděných bitových komponent, jejich skutečné raw hodnoty ale zůstávají dostupné.

## Automatizace a Android

Výchozí interval je 30 minut, automatizace je zapnutá až po uložení obou klíčů. Android JobScheduler naplánuje přenosy s požadavkem na síť a uchovává plán i po restartu. Termín kontroly není garantovaný, Android ji může odložit kvůli baterii nebo síti. Při explicitním vynuceném ukončení aplikace v nastavení Androidu ji znovu otevři.

Na Samsungu případně v nastavení baterie zvol pro MySync režim bez omezení nebo ji vyjmi z uspávání. Při první instalaci povol oznámení, pokud je chceš dostávat.

## Vzhled

Systémový, světlý a tmavý režim. Pastelové motivy modrý, zelený, fialový, oranžový a červený. Vlastní modrá a červená identifikační grafika služeb nevyužívá jejich oficiální loga. Odkazy fungují stejně.

## Soukromí a bezpečnost (1.5.4)

- Nastavení → Soukromí a lokální data → Smazat všechna lokální data smaže klíče, lokální historii, přehled, frontu ověřování, nastavení, dočasné sdílené soubory a odvolá jejich URI oprávnění. Automatizace se vypne. Nemaže vzdálené aktivity ani dříve vyexportované kopie.
- Odstranit klíče a data účtu provede totéž pro data účtu, ale zachová uživatelské volby vzhledu a sportů. Při změně klíče se pročistí data předchozího účtu; zadání stejných klíčů je zachová.
- Autorizované API požadavky jsou povoleny pouze na HTTPS Garmin Personal API a Intervals API. Neprovádí se přesměrování. MySync nemá vlastní vzdálený server ani analytické SDK.
- Nezávislé napojení na MCP server nebo ChatGPT je volitelné a pro MySync není nutné. Služby mají vlastní podmínky a zásady ochrany soukromí, za jejichž použití odpovídá uživatel.
- Podrobnosti viz [PRIVACY.md](PRIVACY.md) a [SECURITY.md](SECURITY.md). Garmin Personal API je určené pro osobní využití; před komerčním nebo víceu­živatelským nasazením ověř příslušná pravidla a schválený typ integrace.

## Sestavení

Projekt je kompatibilní s Android Studio (AGP 8.7.3, SDK 35). Pro nezávislé sestavení bez Gradle lze spustit `build.sh` s Android SDK a JDK, zip a proměnnými ANDROID_HOME, KS (cesta ke keystore), PASS (heslo). Volitelné BT a JAR přepisují cesty k Android build-tools a android.jar. Výstup je `build/local/MySync-1.6.1.apk`. Pro kontrolní sestavení bez podpisu spusť `bash build.sh --unsigned`; výstup je `build/local/MySync-1.6.1-unsigned.apk`, který není určený k instalaci.

**Podpisový klíč a heslo nikdy neukládej do GitHubu, běžného zdrojového ZIPu ani do veřejné složky Google Disku.** Uchovej samostatnou privátní zálohu.

## Ověření

`bash test.sh` spustí syntetické regresní testy bez Androidu. Volitelné argumenty jsou lokální cesty k FIT/ZIP souborům, které se do zdrojového repozitáře neukládají. Ve veřejném repozitáři jsou jen syntetické testovací údaje. Sestavení a podpis ověřuj samostatně pro každý vydaný artefakt. Verze 1.3 testuje přechody stavů, migraci popisků, validaci odkazů a zachování všech bajtů originálního FIT nezávisle na metrikách. Verze 1.3.1 přidává kontrolu formátu nativních odkazů Subintervals a odmítnutí neplatných ID. Verze 1.4 přidává regresní kontrolu párování, výpočtu kompletnosti, stavů, duplicit, ručních záznamů a bezpečného výběru jediné aktivity. Verze 1.5 ověřuje i dekódování, CRC, známé a neznámé typy, vývojářská pole, nulové a neplatné hodnoty, komprimovaný čas, export, kontrolu kvality a snímače. Volitelně `bash test.sh original-beh.zip plavani.zip intervals-beh.fit` ověří obecné vlastnosti vlastních souborů. Verze 1.5.1 testuje výchozí volbu, všechny kombinace cíle a dostupnosti včetně přesného webového fallbacku a vyloučení sportovních aplikací z výběru prohlížečů. Verze 1.5.3 ověřuje všechny kombinace voleb, prokliků a dostupnosti aplikací, včetně povinného přímého webového detailu při volbě oficiálního Intervals.icu; ověřuje také neplatná ID a nedostupný prohlížeč. Testy nenahrazují instalaci aktualizace na skutečný telefon, živé API a ověření nativních prokliků.

## Zdroje

- FIT protokol a veřejné identifikátory: https://developer.garmin.com/fit/protocol/ a https://github.com/garmin/fit-python-sdk (profil 21.225, vybrané faktické parametry; nikoli SDK kód).
- Garmin Personal API: https://developer.garmin.com/gc-developer-program/personal/personal-api/
- Intervals API: https://intervals.icu/api-docs.html
- Nahrazení FIT: https://forum.intervals.icu/t/api-upload-a-file-onto-an-existing-activity-and-a-new-activity-webhook-for-api-key-users/132953
- Čtení streamů: https://forum.intervals.icu/t/access-activities-streams-via-api/101065
- Názvy služeb patří příslušným vlastníkům. MySync není oficiální ani sponzorovanou aplikací těchto služeb. Ikony jsou vlastní grafika projektu.
