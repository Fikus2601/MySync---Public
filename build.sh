#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
: "${ANDROID_HOME:?Nastav ANDROID_HOME na Android SDK}"
if [[ "${1:-}" != "--unsigned" ]]; then
  : "${KS:?Nastav cestu k trvalému podpisovému klíči MySync}"
  : "${PASS:?Nastav heslo klíče, nikdy ho nevkládej do GitHubu}"
fi
bt="${BT:-$ANDROID_HOME/build-tools/35.0.0}"
jar="${JAR:-$ANDROID_HOME/platforms/android-35/android.jar}"
rm -rf build/local
out=build/local; mkdir -p "$out/generated" "$out/classes" "$out/dex"
manifest=app/src/main/AndroidManifest.xml
"$bt/aapt" package -f -m -J "$out/generated" -M "$manifest" -S app/src/main/res -I "$jar" -F "$out/raw.apk"
if command -v javac >/dev/null 2>&1; then javac_cmd=(javac); else javac_cmd=(java -m jdk.compiler/com.sun.tools.javac.Main); fi
mapfile -t sources < <(find app/src/main/java "$out/generated" -name '*.java' -print)
"${javac_cmd[@]}" -encoding UTF-8 -source 8 -target 8 -classpath "$jar" -d "$out/classes" "${sources[@]}"
(cd "$out/classes"; zip -qr ../classes.jar .)
"$bt/d8" --min-api 29 --lib "$jar" --output "$out/dex" "$out/classes.jar"
(cd "$out/dex"; "$bt/aapt" add ../raw.apk classes.dex)
"$bt/zipalign" -f 4 "$out/raw.apk" "$out/aligned.apk"
if [[ "${1:-}" == "--unsigned" ]]; then
  cp "$out/aligned.apk" "$out/MySync-1.5.5-unsigned.apk"
  exit 0
fi
"$bt/apksigner" sign --ks "$KS" --ks-key-alias mysync --ks-pass env:PASS --out "$out/MySync-1.5.5.apk" "$out/aligned.apk"
"$bt/apksigner" verify --verbose "$out/MySync-1.5.5.apk"
