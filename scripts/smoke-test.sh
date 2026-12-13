#!/usr/bin/env bash
# Starts a real Paper server with the built JAR and checks that DOMINION comes up.
# Running a Minecraft server requires accepting the Minecraft EULA: https://aka.ms/MinecraftEULA
set -euo pipefail
: "${ACCEPT_MINECRAFT_EULA:?set ACCEPT_MINECRAFT_EULA=true if you accept the Minecraft EULA}"
[ "$ACCEPT_MINECRAFT_EULA" = "true" ] || { echo "EULA not accepted"; exit 1; }

root="$(cd "$(dirname "$0")/.." && pwd)"
work="$(mktemp -d)"
url="https://fill-data.papermc.io/v1/objects/7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425/paper-26.3-277.jar"
curl -fsSL -o "$work/paper.jar" "$url"
echo "7b1ede07ecd07adea3b6fa1f6438a4e05c9ad7884306f9f91529e702be66c425  $work/paper.jar" | sha256sum -c -
mkdir -p "$work/plugins"
cp "$root/dominion-paper/target/Dominion.jar" "$work/plugins/"
echo "eula=true" > "$work/eula.txt"
cd "$work"
{ sleep 90; echo "dominion status"; sleep 5; echo "stop"; } | timeout 600 java -Xmx2G -jar paper.jar --nogui | tee server.log
grep -q "DOMINION is ready." server.log
! grep -q "DOMINION failed to start" server.log
