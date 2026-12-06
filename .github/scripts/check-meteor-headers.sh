#!/usr/bin/env bash
# Credit guard for code ported from Meteor Client (GPL-3.0, https://github.com/MeteorDevelopment/meteor-client).
# Every file in the module system package must keep Meteor's copyright header and say that and where Void
# changed it (GPL-3.0 section 5a): the "Modified for Void Client" line plus a permalink to the original.
# Files written from scratch for Void inside that package are listed in VOID_ONLY.
set -euo pipefail
cd "$(dirname "$0")/../.."

PKG=src/client/java/com/axell/voidclient/client/meteor
VOID_ONLY=(
  "$PKG/VoidCore.java"
  "$PKG/systems/config/Config.java"
  "$PKG/systems/modules/ModuleHooks.java"
  "$PKG/mixininterface/ISkinManager.java"
)

is_void_only() {
  local f=$1
  for v in "${VOID_ONLY[@]}"; do [ "$f" = "$v" ] && return 0; done
  return 1
}

fail=0
check() {
  local f=$1
  if ! head -n 12 "$f" | grep -q "This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client)." \
    || ! head -n 12 "$f" | grep -q "Copyright (c) Meteor Development."; then
    echo "::error file=$f::missing Meteor Client copyright header"
    fail=1
  fi
  if ! head -n 12 "$f" | grep -q "Modified for Void Client"; then
    echo "::error file=$f::missing 'Modified for Void Client' notice (GPL-3.0 section 5a)"
    fail=1
  fi
  if ! head -n 12 "$f" | grep -qE "Original: https://github.com/MeteorDevelopment/meteor-client/blob/[0-9a-f]{7,40}/"; then
    echo "::error file=$f::missing 'Original:' permalink to the Meteor source file"
    fail=1
  fi
}

count=0
while IFS= read -r f; do
  if is_void_only "$f"; then
    if head -n 3 "$f" | grep -q "Meteor Client distribution"; then
      echo "::error file=$f::listed as Void-only but carries the Meteor header"
      fail=1
    fi
    continue
  fi
  check "$f"
  count=$((count + 1))
done < <(find "$PKG" -name '*.java' | sort)

# ported code living elsewhere (mixins) is recognised by its permalink
while IFS= read -r f; do
  check "$f"
  count=$((count + 1))
done < <(grep -rl "meteor-client/blob/" src --include='*.java' | grep -v "^$PKG/" | sort)

[ "$fail" -eq 0 ] && echo "meteor header guard: OK ($count ported files)"
exit "$fail"
