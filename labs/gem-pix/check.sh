#!/usr/bin/env bash
set -euo pipefail
cd "$(dirname "$0")"
base="${BBE_BUILD:-$HOME/Documentos/java/BigBangEssentials/common/build}"
libs="$HOME/.gradle/caches/modules-2/files-2.1"
tmp=$(mktemp -d)
trap 'rm -rf -- "$tmp"' EXIT
cp="$base/classes/java/main:$base/moddev/artifacts/neoforge-21.1.179-merged.jar"
for artifact in net.java.dev.jna/jna/5.14.0 com.google.code.gson/gson/2.10 org.xerial/sqlite-jdbc/3.46.1.3 org.slf4j/slf4j-api/2.0.9 com.mojang/brigadier com.mojang/datafixerupper io.netty/netty-buffer io.netty/netty-common; do
  jar=$(find "$libs/$artifact" -name '*.jar' ! -name '*sources*' | sort -V | tail -1)
  cp="$cp:$jar"
done
javac -proc:none -J-Xmx256m -cp "$cp" -d "$tmp" *.java test/Smoke.java
java -Xmx128m -ea -cp "$tmp:$cp" com.pedrodalben.bigbangessentials.economy.gems.pix.Smoke "$tmp"
if [[ ${1:-} == --sandbox ]]; then
  java -Xmx128m -ea -cp "$tmp:$cp" com.pedrodalben.bigbangessentials.economy.gems.pix.SandboxProbe "$tmp" "${2:?sandbox env path}"
fi
