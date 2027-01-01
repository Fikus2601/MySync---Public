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
