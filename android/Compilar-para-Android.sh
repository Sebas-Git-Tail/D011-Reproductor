#!/bin/bash
# Compila D011 para Android (Kotlin) y deja D011-<versión>.apk en ../Salida/ (o en $SALIDA).
# Corre las pruebas antes. Firma con la misma clave que Android-Manager y Bodrio
# (~/.android/android-manager.keystore), así hay una sola clave para guardar. Se corre en la PC.
set -euo pipefail
cd "$(dirname "$(realpath "$0")")"
export ANDROID_HOME="${ANDROID_HOME:-$HOME/Android/Sdk}"
export JAVA_HOME="${JAVA_HOME:-/usr/lib/jvm/java-17-openjdk}"
HERRAMIENTAS=$(ls -d "$ANDROID_HOME"/build-tools/* | sort -V | tail -1)
CLAVE="$HOME/.android/android-manager.keystore"
SALIDA="${SALIDA:-../Salida}"

echo "sdk.dir=$ANDROID_HOME" > local.properties
./gradlew --no-daemon --console=plain testReleaseUnitTest assembleRelease

VERSION=$(grep -oP 'versionName = "\K[0-9.]+' app/build.gradle.kts)
APK="$SALIDA/D011-$VERSION.apk"
mkdir -p "$SALIDA"
# La versión anterior pasa a ~/Repo/Legacy/D011 (si existe esa carpeta)
for viejo in "$SALIDA"/D011-[0-9]*.apk; do
    if [ -e "$viejo" ] && [ "$viejo" != "$APK" ] && [ -d ~/Repo/Legacy ]; then
        mkdir -p ~/Repo/Legacy/D011 && mv "$viejo" ~/Repo/Legacy/D011/
    fi
done
"$HERRAMIENTAS/zipalign" -f -p 4 app/build/outputs/apk/release/app-release-unsigned.apk "$APK"
"$HERRAMIENTAS/apksigner" sign --ks "$CLAVE" --ks-pass "file:$CLAVE.pass" "$APK"
rm -f "$APK".idsig
"$HERRAMIENTAS/apksigner" verify --print-certs "$APK" | grep -m1 SHA-256
ls -la "$APK"
