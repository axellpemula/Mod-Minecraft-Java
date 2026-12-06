#!/usr/bin/env bash
# Guards the compat layer (names are Mojang mappings): Minecraft APIs that differ between versions (1.21.x – 26.1.x) may only be called
# from compat/ (McCompat, client/compat/*). Everywhere else must use the helpers, so porting to
# another Minecraft version stays a change in a handful of files.
set -euo pipefail
cd "$(dirname "$0")/../.."

# pattern => helper to use instead
rules=(
  '\.getSelectedSlot\(\) => McCompat.selectedSlot(inv)'
  '(?<!McCompat)\.setSelectedSlot\( => McCompat.setSelectedSlot(inv, slot)'
  '\.isClientSide\(\) => McCompat.isClient(level)'
  'Permissions\.COMMANDS_|\.permissions\(\)\.hasPermission => McCompat.isOperator(player)'
  '\.nameAndId\(\)|isSingleplayerOwner\( => McCompat.isHost(server, player)'
  '\.pose\(\)\.(pushMatrix|popMatrix|translate|scale|rotate)\( => GuiCompat.push/pop/translate/scale/rotate'
  'KeyMapping\.Category => ClientCompat.registerKey(...)'
  'GameRules\.|\bGameRule\b => McCompat.getBoolRule/setBoolRule(server, key)'
  'LevelBasedPermissionSet|\.withPermission\( => McCompat.ownerSource(player)'
  '\.needsSync\b => McCompat.markNeedsSync(entity)'
  '\b(cam|camera)\.(position|yRot|xRot|forwardVector|upVector|getPosition|getYRot|getXRot|getLookVector|getUpVector)\(\) => ClientCompat.camPos/camYaw/camPitch/camForward/camUp'
  'AttackStrengthTicker\( => ClientCompat.resetAttackTicker(player)'
  '\.renderOutline\(|\.drawStrokedRectangle\( => GuiCompat.outline(...)'
  'getSamplerCache\(|\.getSampler\(\) => GuiCompat.singleTexture/singleTextureLinear'
  '(?<!McCompat)\.displayClientMessage\(|\.sendOverlayMessage\( => McCompat.message(player, text, overlay)'
  '(?<!McCompat)\.(getDayTime|setDayTime|setWeatherParameters)\(|clockManager\(\) => McCompat.dayTime/setDayTime/setWeather'
  'getCraftingRemainder\(\) => McCompat.hasCraftingRemainder(item)'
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
