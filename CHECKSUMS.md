# MySync 1.5.7 – veřejné sestavení

- Verze 1.5.7 (versionCode 24), balíček cz.mysync.app, Android 10+.
- Veřejný zdrojový kód používá neutrální ikony služeb. Osobní podepsaná varianta s původními ikonami není zde publikována.
- [GitHub Actions build 9](https://github.com/Fikus2601/MySync---Public/actions/runs/53127719043), commit `5802b2c390bbb2699f94e4f013122caf4e691583`: bezpečnostní sken, 268 automatických kontrol a sestavení nepodepsané APK prošly.
- Grafické odkrývání akce při gestu bylo ověřeno kompilací a testy délky posunu; vizuální test na fyzickém telefonu zbývá.

---

# MySync 1.5.6 – veřejné sestavení

- Verze 1.5.6 (versionCode 23), balíček cz.mysync.app, Android 10+.
- Veřejný zdrojový kód používá neutrální ikony služeb. Osobní podepsaná varianta s původními ikonami není zde publikována.
- [GitHub Actions build 7](https://github.com/Fikus2601/MySync---Public/actions/runs/53126530302), commit `49d2e5c949038f5e08a1596d79845795d5bb409b`: bezpečnostní sken, 260 automatických kontrol a sestavení nepodepsané APK prošly.
- Nová gesta a ukládání filtrů zatím nebyly ověřeny na fyzickém telefonu.

---

# MySync 1.5.5 – ověření vydání

- Verze: 1.5.5 (versionCode 22), balíček cz.mysync.app, Android 10+
- APK: MySync-1.5.5.apk
- Velikost: 123360 B
- SHA-256 APK: `902044bd82c275e880069460233925b27b8ea873722df22da79b00390161b754`
- SHA-256 veřejného certifikátu: `20a37d508bad483ac1dac431fbdd8540ad2d03e51c56ae42a26c64d65473b7ce` (shodný s verzí 1.5.4)
- Podpis: RSA 3072, APK Signature Scheme v2/v3
- Zdrojové sestavení: commit `470570cd7aa4c7aa0d8fac2c23a912398b1e2a`, [GitHub Actions build 5](https://github.com/Fikus2601/MySync---Public/actions/runs/53117780331).
- 248 automatických testů a základní sken Git historie prošly lokálně i v CI. APK sestaveno v CI bez soukromých klíčů, digest artefaktu ověřen a APK podepsáno offline s ověřením certifikátu a schémat v2/v3. Google Disk vrací shodný SHA-256 souboru. Nejde o nezávislou certifikaci; nový průběh nebyl testován na fyzickém telefonu ani na živém účtu uživatele.

Příklady ověření:

```powershell
Get-FileHash .\MySync-1.5.5.apk -Algorithm SHA256
```

```bash
sha256sum MySync-1.5.5.apk
apksigner verify --verbose --print-certs MySync-1.5.5.apk
```

Přechod z 1.5.4 je běžná aktualizace bez odinstalování.

---

# MySync 1.5.4 – ověření vydání

- Verze: 1.5.4 (versionCode 21), balíček cz.mysync.app, Android 10+
- APK: MySync-1.5.4.apk
- Velikost: 119459 B
- SHA-256 APK: `cf299d0fc9480c0a1a3f0e882e74bc10ec93d71c9ffb2adf5db2e7f051755c4a`
- SHA-256 veřejného certifikátu: `20a37d508bad483ac1dac431fbdd8540ad2d03e51c56ae42a26c64d65473b7ce`
- Podpis: RSA 3072, APK Signature Scheme v2/v3
- Zdrojové sestavení: commit `8c464214c4d09272022149945138353662238065`, [GitHub Actions build 3](https://github.com/Fikus2601/MySync---Public/actions/runs/53115132510).
- 232 automatických testů a základní sken Git historie prošly na CI i lokálně. APK sestaveno v CI bez soukromých klíčů a podepsáno offline nástrojem apksigner z ověřeného Android SDK 35.0.0. Integrita podpisu ověřena apksigner a nezávislou kontrolou schémat v2/v3. Nejedná se o nezávislou certifikaci či test na fyzickém telefonu.

Příklady ověření:

```powershell
Get-FileHash .\MySync-1.5.4.apk -Algorithm SHA256
```

```bash
sha256sum MySync-1.5.4.apk
apksigner verify --verbose --print-certs MySync-1.5.4.apk
```

Od 1.5.4 je použit nový trvalý podpis. Při přechodu z 1.5.3 a starších je potřeba původní aplikaci odinstalovat a znovu nastavit API klíče.
