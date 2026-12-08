#!/usr/bin/env bash
# 重新编译并打包 DisplayBoosterSetFps.apk
# 依赖：JDK 17+、Android SDK（android.jar 37+，build-tools 含 aapt2/d8/apksigner/zipalign）
# 签名密钥不在仓库里，见下方 KS / KS_PASS 说明。
set -euo pipefail

ANDROID_JAR="${ANDROID_JAR:-$HOME/Android/Sdk/platforms/android-37.0/android.jar}"
BT="${BUILD_TOOLS:-$(ls -d ~/Android/Sdk/build-tools/* /opt/android-sdk/build-tools/* 2>/dev/null | sort -V | tail -1)}"
OUT=out

# 签名：key 不入库。默认读仓库外的 ~/.config/displaybooster/signing.keystore，
# 或用 KS / KS_PASS / KS_ALIAS / KS_KEY_PASS 环境变量覆盖。
KS="${KS:-$HOME/.config/displaybooster/signing.keystore}"
KS_PASS="${KS_PASS:-}"
KS_ALIAS="${KS_ALIAS:-k}"
KS_KEY_PASS="${KS_KEY_PASS:-$KS_PASS}"

if [ ! -f "$KS" ]; then
  echo "缺少签名密钥：$KS" >&2
  echo "先生成一把（只做一次）：" >&2
  echo "  mkdir -p \"\$(dirname \"$KS\")\"" >&2
  echo "  keytool -genkeypair -keystore \"$KS\" -alias $KS_ALIAS \\" >&2
  echo "    -keyalg RSA -keysize 4096 -validity 10000 -dname CN=DisplayBoosterSetFps" >&2
  echo "然后 export KS_PASS=<口令> 再跑本脚本。" >&2
  exit 1
fi

if [ -z "$KS_PASS" ]; then
  echo "缺少密钥口令：请 export KS_PASS=<口令>（不要写进仓库）" >&2
  exit 1
fi

if [ -d "$OUT" ]; then mv "$OUT" "$OUT.bak.$RANDOM"; fi
mkdir -p "$OUT/classes" "$OUT/stubs" "$OUT/payload"

echo "[1/6] compile API stubs"
javac -nowarn --release 11 -d "$OUT/stubs" $(find stubs -name '*.java')

echo "[2/6] compile hook"
javac -nowarn --release 11 -cp "$ANDROID_JAR:$OUT/stubs" -d "$OUT/classes" $(find src -name '*.java')

echo "[3/6] dex"
(cd "$OUT/stubs" && zip -q -r ../stubs.jar .)
"$BT/d8" --release --lib "$ANDROID_JAR" \
  --classpath "$BT/core-lambda-stubs.jar" --classpath "$OUT/stubs.jar" \
  --output "$OUT" $(find "$OUT/classes" -name '*.class')

echo "[4/6] aapt2 link (manifest + res)"
"$BT/aapt2" compile --dir res -o "$OUT/compiled.zip"
"$BT/aapt2" link -o "$OUT/unsigned.apk" -I "$ANDROID_JAR" \
  --manifest AndroidManifest.xml -R "$OUT/compiled.zip" --auto-add-overlay

echo "[5/6] zip payload at META-INF/xposed (NOT assets/xposed)"
# 关键：aapt2 -A 会把文件放进 assets/，而 LSPosed 只认 APK 根下的 META-INF/xposed/
cp -r META-INF "$OUT/payload/"
cp "$OUT/classes.dex" "$OUT/payload/"
(cd "$OUT/payload" && zip -q -X -r ../unsigned.apk META-INF classes.dex)

echo "[6/6] align + sign"
"$BT/zipalign" -f 4 "$OUT/unsigned.apk" "$OUT/aligned.apk"
# 用 env: 传口令，避免口令出现在 ps 的进程列表里
KS_PASS="$KS_PASS" KS_KEY_PASS="$KS_KEY_PASS" \
"$BT/apksigner" sign --ks "$KS" --ks-key-alias "$KS_ALIAS" \
  --ks-pass env:KS_PASS --key-pass env:KS_KEY_PASS \
  --out "$OUT/DisplayBoosterSetFps.apk" "$OUT/aligned.apk"
"$BT/apksigner" verify "$OUT/DisplayBoosterSetFps.apk"
echo "==> $OUT/DisplayBoosterSetFps.apk"
