#!/usr/bin/env bash
# Guards SettingsRegistry: every toggle(...)/slider(...) entry must have a field with the same
# name and type in PlayerProfile (server) and ClientStateSnapshot (client), and must not still be
# hand-written in ActionDispatcher / VoidNetworking / ClientStateSnapshot.applyJson.
set -euo pipefail
cd "$(dirname "$0")/../.."

REG=src/main/java/com/axell/voidclient/state/settings/SettingsRegistry.java
PROFILE=src/main/java/com/axell/voidclient/state/PlayerProfile.java
SNAP=src/client/java/com/axell/voidclient/client/ClientStateSnapshot.java
DISPATCH=src/main/java/com/axell/voidclient/feature/ActionDispatcher.java
NET=src/main/java/com/axell/voidclient/network/VoidNetworking.java

# lines like: toggle("toggle_vein", "veinMiner", ...  /  slider("set_vein_max", "veinMaxBlocks", ...
entries=$(grep -oP '^\s*(toggle|slider)\("\w+", "\w+"' "$REG" | sed -E 's/^\s*//; s/[("]/ /g; s/,//g' || true)
if [ -z "$entries" ]; then
  echo "::error::No entries found in $REG"
  exit 1
fi

fail=0
count=0
while read -r kind action key; do
  count=$((count + 1))
  if [ "$kind" = toggle ]; then type=boolean; else type=int; fi
  for f in "$PROFILE" "$SNAP"; do
    if ! grep -qP "^\s*public\s+$type\s+$key\b\s*(=|;)" "$f"; then
      echo "::error file=$f::setting '$action' needs a 'public $type $key' field in $(basename "$f")"
      fail=1
    fi
  done
  if grep -qP "case\s+\"$action\"" "$DISPATCH"; then
    echo "::error file=$DISPATCH::'$action' is in SettingsRegistry — remove its hand-written case"
    fail=1
  fi
  if grep -qP "addProperty\(\"$key\"" "$NET"; then
    echo "::error file=$NET::'$key' is synced by SettingsRegistry.writeAll — remove the addProperty line"
    fail=1
  fi
  if grep -qP "this\.$key\s*=\s*(bool|numInt)\(r," "$SNAP"; then
    echo "::error file=$SNAP::'$key' is parsed by ClientSettings.applyAll — remove the manual parse"
    fail=1
  fi
done <<< "$entries"

[ "$fail" -eq 0 ] && echo "settings guard: OK ($count settings)"
exit "$fail"
