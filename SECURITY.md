# Security policy / Bezpečnost MySync

## Podporované verze
První veřejná verze je 1.5.4. Starší soukromé verze nejsou v tomto repozitáři a nemají poskytovanou veřejnou bezpečnostní podporu.

## Hlášení
Využij soukromé hlášení zranitelnosti na GitHubu (pokud je aktivní), jinak kontaktuj vlastníka Fikus2601 a požádej o neveřejný způsob předání. Nezveřejňuj tokeny, API klíče, autentizační hlavičky, skutečné FIT soubory, identifikátory reálných aktivit nebo citlivé údaje v issue. Popiš verzi, dopad a bezpečný syntetický reprodukční scénář. Neprováděj testy na cizích účtech či datech.

## Ochrany a limity
- Android Keystore, AES-256-GCM, standardní TLS ověřování serveru, žádné nešifrované HTTP nebo přesměrování autentizovaných API požadavků, explicitní allowlist domén/cest.
- Neexportovaný provider se záměrně uděleným čtecím URI oprávněním; JobService je chráněn systémovým oprávněním.
- FIT/ZIP limit 24 MB, limity záznamů, exportu a cache, ochrana před běžnou CSV formula injection. CRC není kryptografický důkaz původu.
- Žádné externí runtime SDK, žádný server autora. Není to záruka proti kompromitovanému OS, root přístupu či chybám poskytovatelů.
- Automatické regresní testy, základní sken tajemství v Git historii a CI sestavení. Nejde o nezávislý penetrační test ani certifikaci.
- Přístupové klíče je nutné chránit jako hesla, při podezření na kompromitaci je obnovit u poskytovatele.
- Repo obsahuje pouze syntetické testovací údaje. Do Git nepřidávej skutečné FIT, klíče, tokeny, logy ani testovací data z účtů.
- Pro oficiální podepsané vydání použij trvalý privátní podpisový klíč; vždy publikuj SHA-256 hotového podepsaného APK a otisk veřejného certifikátu. CI unsigned APK nikdy neoznačuj za instalační verzi.

Viz [PRIVACY.md](PRIVACY.md).
