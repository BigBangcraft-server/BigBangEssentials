#!/bin/bash
set -eu
cd "$(dirname "$0")/../.."
p=com/pedrodalben/bigbangessentials
out=build/check-mochila
mkdir -p "$out"
javac --release 21 -J-Xmx96m -J-XX:ActiveProcessorCount=1 -d "$out" \
    common/src/main/java/$p/economy/gems/shop/{HeadSkillXp,Wardrobe}.java \
    fabric/src/main/java/$p/fabric/mochila/{BagIndex,AtomicPlayerFile,Transfer,RecoveryPermit}.java tools/mochila/{Checks,RecoveryChecks}.java
java -ea -XX:ActiveProcessorCount=1 -Xmx48m -cp "$out" com.pedrodalben.bigbangessentials.fabric.mochila.Checks
java -ea -XX:ActiveProcessorCount=1 -Xmx48m -cp "$out" com.pedrodalben.bigbangessentials.fabric.mochila.RecoveryChecks
