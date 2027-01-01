# Ochrana osobních údajů — MySync 1.6.1

MySync je nezávislá Android aplikace pro osobní synchronizaci původních sportovních FIT souborů. Nepoužívá vlastní server, účty autora, reklamní SDK ani analytiku. Není produktem Garmin nebo Intervals.icu.

## Jaké údaje se zpracovávají

- API klíče zadané uživatelem a krátkodobý Garmin token: uloženy soukromě a šifrovaně AES-GCM pomocí Android Keystore.
- Seznamy aktivit, jejich identifikátory, názvy, data, typ sportu, souhrnné údaje a stav přenosu: lokální historie, přehled, stav ověřování a deduplikace v privátním Android úložišti. Tyto údaje nejsou navíc šifrované aplikačním klíčem.
- FIT: originál může obsahovat zdravotní a sportovní údaje, polohu, identifikátory zařízení a další metriky. Pro běžnou synchronizaci se originál stáhne z Garmin a odešle na odpovídající existující aktivitu Intervals.icu. Průzkumník pracuje lokálně v paměti s originálem nebo s uživatelem vybraným souborem.
- Při výslovném sdílení se vytvoří dočasný FIT v soukromé cache (max. 64 MiB dohromady). Při dalším spuštění či sdílení se odstraňují soubory starší 24 h a odvolá se jejich URI oprávnění. Ruční vyčištění je dostupné v nastavení. Nejde o garantovanou časovou expiraci na pozadí. Příjemce může již předaný soubor uchovat.
- Export přes výběr cílového souboru Androidu může být uložen v jiné aplikaci nebo cloudu, podle uživatelova výběru.

## Přenos

API komunikace používá povolené HTTPS endpointy Garmin Personal API a Intervals.icu. Garmin dostane svůj klíč/token, Intervals svůj API klíč a originální FIT. Uživatel souhlasí s přenosem nastavením vlastních klíčů a automatické/ruční synchronizace. Služby mají samostatné zásady: [Garmin](https://www.garmin.com/en-GB/privacy/connect/) a [Intervals.icu](https://www.intervals.icu/privacy-policy/). Externí prohlížeč, zvolená sportovní aplikace a případný samostatně připojený MCP server nejsou součástí MySync. MySync MCP server nepoužívá.

## Odstranění dat a řízení přístupu

Nastavení umožňuje odebrat klíče a data účtu (zachovat volby), smazat všechna lokální data (obnovit nastavení), vyčistit dočasné FIT soubory, vypnout plánování nebo upravit sporty. Při změně kterékoli hodnoty klíče se lokální data předchozího účtu odstraní. Odebrání lokálních klíčů je neodvolává u poskytovatelů; k revokaci použij Garmin a Intervals. Žádné místní smazání neodstraní aktivity ze služeb, exporty nebo již převzaté soubory. Standardní Android zálohování aplikace je vypnuté. Reset v nastavení Androidu nebo odinstalování odstraní soukromá data aplikace. Nelze slíbit forenzní neobnovitelnost smazaných dat na všech zařízeních.

Oprávnění: INTERNET, ACCESS_NETWORK_STATE, RECEIVE_BOOT_COMPLETED, POST_NOTIFICATIONS (volitelná oznámení). Aplikace nepoptává přístup k poloze telefonu, mikrofonu, kameře, kontaktům ani plošnému úložišti.

## Kontakt

Dotazy k ochraně soukromí směřuj vlastníkovi veřejného GitHub projektu Fikus2601/MySync---Public. Neuváděj API klíče, FIT soubory ani soukromé údaje ve veřejných issues. Toto je technické vysvětlení chování aplikace, ne garance právního souladu pro komerční distribuci.

Při ručním hromadném ověření aplikace stáhne původní FIT soubory z obou služeb pouze ke srovnání v operační paměti. Do místní evidence uloží výsledek a metadata aktivity, nikoli stažené FIT soubory. Kontrola nemění data v Garmin Connect ani Intervals.icu.

Skrytí položky z historie nemění technickou evidenci potřebnou pro ověření aktivity. Skryté záznamy podléhají stejnému limitu 500 výsledků a smazání dat účtu jako ostatní záznamy.

Kontrola podezření na záměnu tepu a kadence probíhá lokálně v paměti při otevření FIT souboru. Aplikace tyto výsledky neodesílá žádné službě ani nemění originální soubor.
