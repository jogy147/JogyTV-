#!/usr/bin/env bash
# Fallback SDK build for local testing, no Android Gradle plugin needed.
set -euo pipefail
ROOT=$(cd "$(dirname "$0")/.." && pwd)
: "${ANDROID_HOME:?Set ANDROID_HOME to Android SDK with platform/build-tools 35}"
: "${GRADLE_HOME:?Set GRADLE_HOME to extracted Gradle 8.9 distribution}"
BT="$ANDROID_HOME/build-tools/35.0.0"; PLATFORM="$ANDROID_HOME/platforms/android-35/android.jar"; GL="$GRADLE_HOME/lib"
WORK="$ROOT/build/sdk-fallback"; OUT="$ROOT/build/sdk-apks"; mkdir -p "$WORK" "$OUT"; cd "$WORK"
fetch(){ [ -s "$2" ] || curl --fail --location --retry 2 "$1" -o "$2.tmp" && { if [ -f "$2.tmp" ]; then mv "$2.tmp" "$2"; fi; }; }
M=https://repo.maven.apache.org/maven2; G=https://dl.google.com/dl/android/maven2
fetch "$M/org/videolan/android/libvlc-all/3.6.2/libvlc-all-3.6.2.aar" libvlc.aar
fetch "$M/com/google/zxing/core/3.5.3/core-3.5.3.jar" zxing.jar
mkdir -p vlc androidx res r classes rclasses dex
unzip -qo libvlc.aar -d vlc
ax(){ local group=${1//.//} name=$2 ver=$3 ext=$4; fetch "$G/$group/$name/$ver/$name-$ver.$ext" "androidx/$name.$ext"; if [ "$ext" = aar ]; then unzip -p "androidx/$name.aar" classes.jar > "androidx/$name.jar"; fi; }
ax androidx.annotation annotation 1.1.0 jar
ax androidx.collection collection 1.0.0 jar
ax androidx.core core 1.0.0 aar
ax androidx.lifecycle lifecycle-livedata-core 2.0.0 aar
ax androidx.lifecycle lifecycle-common 2.0.0 jar
ax androidx.arch.core core-common 2.0.0 jar
ax androidx.arch.core core-runtime 2.0.0 aar
ax androidx.versionedparcelable versionedparcelable 1.0.0 aar
cp -r vlc/res/* res/; cp -r "$ROOT/app/src/main/res/"* res/
sed 's#<manifest xmlns:#<manifest package="de.jogy.tv" xmlns:#;s#<application #<application android:debuggable="true" android:extractNativeLibs="true" #' "$ROOT/app/src/main/AndroidManifest.xml" > AndroidManifest.xml
"$BT/aapt2" compile --dir res -o compiled.zip
"$BT/aapt2" link -I "$PLATFORM" --manifest AndroidManifest.xml --min-sdk-version 23 --target-sdk-version 35 --version-code 13 --version-name 0.3.0 --java r --extra-packages org.videolan -o base.apk compiled.zip
python3 - <<'PY'
import re
s=open('r/org/videolan/R.java').read(); result=['package org.videolan','object R {']
for name,body in re.findall(r'public static final class (\w+) \{(.*?)\n  \}',s,re.S):
 result.append('  object '+name+' {')
 for n,val in re.findall(r'public static final int (\w+)=(0x[0-9a-f]+);',body):result.append(f'    const val {n}: Int = {val}')
 result.append('  }')
result.append('}')
open('R.kt','w').write('\n'.join(result)+'\n')
PY
KSTD="$GL/kotlin-stdlib-1.9.23.jar"; K=(java -cp "$GL/*" org.jetbrains.kotlin.cli.jvm.K2JVMCompiler -no-stdlib -no-reflect -jvm-target 17)
"${K[@]}" -classpath "$PLATFORM:vlc/classes.jar:zxing.jar:$GL/gson-2.10.jar:$KSTD" -d classes "$ROOT/app/src/main/java/de/jogy/tv/"*.kt
"${K[@]}" -classpath "$KSTD" -d rclasses R.kt
(cd classes && zip -qr ../app-classes.jar .); (cd rclasses && zip -qr ../r-classes.jar .)
"$BT/d8" --min-api 23 --lib "$PLATFORM" --output dex app-classes.jar r-classes.jar vlc/classes.jar zxing.jar "$GL/gson-2.10.jar" "$KSTD" androidx/*.jar
KEY="${JOGYTV_DEBUG_KEYSTORE:-$WORK/debug.p12}"
if [ ! -f "$KEY" ]; then keytool -genkeypair -keystore "$KEY" -storetype PKCS12 -storepass android -keypass android -alias androiddebugkey -keyalg RSA -keysize 2048 -validity 10000 -dname 'CN=Android Debug,O=JogyTV,C=DE'; fi
for abi in armeabi-v7a arm64-v8a; do
 mkdir -p "package-$abi/lib/$abi"; cp base.apk "package-$abi/app.apk"; cp dex/classes.dex "package-$abi/"; cp -r vlc/assets "package-$abi/"; cp vlc/jni/"$abi"/*.so "package-$abi/lib/$abi/"
 mkdir -p "package-$abi/assets/licenses"; cp "$ROOT/THIRD_PARTY.md" "$ROOT/LICENSE" "package-$abi/assets/licenses/"; for license in LGPL-2.1 Apache-2.0; do [ ! -f "/usr/share/common-licenses/$license" ] || cp "/usr/share/common-licenses/$license" "package-$abi/assets/licenses/"; done
 (cd "package-$abi" && zip -qr app.apk classes.dex lib assets)
 "$BT/zipalign" -f 4 "package-$abi/app.apk" "package-$abi/aligned.apk"
 "$BT/apksigner" sign --ks "$KEY" --ks-pass pass:android --key-pass pass:android --ks-key-alias androiddebugkey --out "$OUT/JogyTV-0.3.0-$abi.apk" "package-$abi/aligned.apk"
 "$BT/apksigner" verify --verbose "$OUT/JogyTV-0.3.0-$abi.apk"
done
