#!/bin/sh
set -eu
cd "$(dirname "$0")"
out=$(mktemp -d)
trap 'find "$out" -depth -delete' EXIT
javac -d "$out" ../../common/src/main/java/com/pedrodalben/bigbangessentials/economy/gems/wings/WingBenefits.java WingLabTest.java
java -ea -cp "$out" com.pedrodalben.bigbangessentials.economy.gems.wings.WingLabTest
