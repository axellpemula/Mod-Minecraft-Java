#!/usr/bin/env bash
# Guards the compat layer: Minecraft APIs that differ between 1.21.x versions may only be called
# from compat/ (McCompat, client/compat/*). Everywhere else must use the helpers, so porting to
# another Minecraft version stays a change in a handful of files.
set -euo pipefail
cd "$(dirname "$0")/../.."

# pattern => helper to use instead
rules=(
  '\.getEntityWorld\(\) => McCompat.world(e) / McCompat.server(e)'
  '\.getEntityPos\(\) => McCompat.pos(e)'
  '\.getSelectedSlot\(\) => McCompat.selectedSlot(inv)'
  '(?<!McCompat)\.setSelectedSlot\( => McCompat.setSelectedSlot(inv, slot)'
  '\.isClient\(\) => McCompat.isClient(world)'
  'DefaultPermissions => McCompat.isOperator(player)'
  'getPlayerConfigEntry\(\) => McCompat.isHost(server, player)'
  'getMatrices\(\)\.(pushMatrix|popMatrix|translate|scale|rotate)\( => GuiCompat.push/pop/translate/scale/rotate'
  'KeyBinding\.Category => ClientCompat.registerKey(...)'
)

fail=0
for rule in "${rules[@]}"; do
  pattern="${rule%% => *}"
  helper="${rule#* => }"
  hits=$(grep -rnP "$pattern" src --include='*.java' \
    | grep -v 'src/main/java/com/axell/voidclient/compat/' \
    | grep -v 'src/client/java/com/axell/voidclient/client/compat/' \
    | grep -vE '^[^:]+:[0-9]+:\s*(//|\*)' || true)
  if [ -n "$hits" ]; then
    echo "::error::Version-specific API used outside compat/ — use $helper"
    echo "$hits"
    fail=1
  fi
done
[ "$fail" -eq 0 ] && echo "compat guard: OK"
exit "$fail"
