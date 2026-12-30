#!/bin/sh
# 构建脚本：aapt2 + javac + d8 + apksigner
# 按本机环境修改下面的工具路径与签名参数
set -e

APP="$(cd "$(dirname "$0")/app" && pwd)"
OUT="$(cd "$(dirname "$0")" && pwd)/out"

# 需要根据本机环境修改
AAPT2="${AAPT2:-aapt2}"
ANDROID_JAR="${ANDROID_JAR:-$ANDROID_HOME/platforms/android-34/android.jar}"
D8="${D8:-$ANDROID_HOME/build-tools/34.0.0/lib/d8.jar}"
APKSIGNER="${APKSIGNER:-$ANDROID_HOME/build-tools/34.0.0/lib/apksigner.jar}"
KEYSTORE="${KEYSTORE:-$HOME/.android/debug.keystore}"
KS_PASS="${KS_PASS:-android}"
KEY_PASS="${KEY_PASS:-android}"
KEY_ALIAS="${KEY_ALIAS:-androiddebugkey}"

rm -rf "$OUT"
mkdir -p "$OUT/compiled" "$OUT/classes" "$OUT/dex" "$OUT/gen"

cd "$APP"
$AAPT2 compile --dir res -o "$OUT/compiled.zip"
$AAPT2 link -o "$OUT/base.apk" -I "$ANDROID_JAR" --manifest AndroidManifest.xml "$OUT/compiled.zip" --java "$OUT/gen" --min-sdk-version 26 --target-sdk-version 34

javac -source 8 -target 8 -encoding UTF-8 -bootclasspath "$ANDROID_JAR" -d "$OUT/classes" \
    src/com/qiquhao/rgbwlight/*.java $(find "$OUT/gen" -name "*.java")

java -cp "$D8" com.android.tools.r8.D8 --release --lib "$ANDROID_JAR" --min-api 26 \
    --output "$OUT/dex" $(find "$OUT/classes" -name '*.class')

python3 - "$OUT" <<'PYEOF'
import zipfile, shutil, sys
out = sys.argv[1]
shutil.copy(out + '/base.apk', out + '/unsigned.apk')
z = zipfile.ZipFile(out + '/unsigned.apk', 'a', zipfile.ZIP_DEFLATED)
z.write(out + '/dex/classes.dex', 'classes.dex')
z.close()
PYEOF

java -jar "$APKSIGNER" sign --ks "$KEYSTORE" --ks-pass "pass:$KS_PASS" --key-pass "pass:$KEY_PASS" \
    --ks-key-alias "$KEY_ALIAS" --out "$(dirname "$0")/app-release.apk" "$OUT/unsigned.apk"
java -jar "$APKSIGNER" verify --print-certs "$(dirname "$0")/app-release.apk" | head -3
ls -la "$(dirname "$0")/app-release.apk"
