#!/usr/bin/env bash
# Compila e assina o APK: bash build.sh
set -e; cd "$(dirname "$0")"
unset JAVA_TOOL_OPTIONS _JAVA_OPTIONS
J=/usr/lib/android-sdk/platforms/android-23/android.jar
[ -s segredo.txt ] || { echo "Crie segredo.txt com a senha da chave de assinatura (veja o README)."; exit 1; }
rm -rf obj out gen; mkdir -p obj out gen entrega
aapt package -f -m -J gen -M AndroidManifest.xml -S res -I $J
javac -Xlint:none --release 8 -encoding utf8 -cp $J -d obj src/br/luan/scancam/*.java gen/br/luan/scancam/R.java
dalvik-exchange --dex --min-sdk-version=26 --output=out/classes.dex obj
aapt package -f -M AndroidManifest.xml -S res -A assets -I $J -F out/u.apk
(cd out && aapt add u.apk classes.dex >/dev/null)
zipalign -f 4 out/u.apk out/a.apk
[ -f k.jks ] || keytool -genkeypair -keystore k.jks -storepass "$(cat segredo.txt)" -keypass "$(cat segredo.txt)" -alias k -keyalg RSA -keysize 2048 -validity 9000 -dname CN=ScanCam
apksigner sign --ks k.jks --ks-pass file:segredo.txt --out entrega/ScanCam.apk out/a.apk
apksigner verify entrega/ScanCam.apk && echo ASSINADO
rm -f entrega/*.idsig
