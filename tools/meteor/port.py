#!/usr/bin/env python3
"""Copy Meteor Client sources into Void Client with the mechanical adaptations every port needs.

Usage:
    python3 tools/meteor/port.py <meteor-checkout> <commit-sha> <path> [<path> ...]

<path> is relative to src/main/java/meteordevelopment/meteorclient/ (with or without ".java"),
e.g. "systems/modules/render/Tracers". Files land in
src/client/java/com/axell/voidclient/client/meteor/<path>.java.

What it does (the rest is done by hand and reviewed per file):
  * keeps Meteor's copyright header and adds the GPL-3.0 section 5a modification notice with a
    permalink to the original file at <commit-sha> (CI: .github/scripts/check-meteor-headers.sh);
  * renames the package meteordevelopment.meteorclient -> com.axell.voidclient.client.meteor
    (the Orbit event bus keeps its own meteordevelopment.orbit package);
  * Java 25 -> Java 21 syntax for the 1.21.x targets: unnamed variables "_" become named ones;
  * Minecraft 26.3 -> 26.1 API names that Meteor uses but our targets do not have
    (mc.gui.screen() -> mc.screen, mc.gui.hud -> mc.gui, ...). Version differences *between our own
    targets* stay in stonecutter.gradle.kts / compat/.
"""
import os
import re
import sys

HEADER = """/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 */
"""

DEST = "src/client/java/com/axell/voidclient/client/meteor"
SRC_PREFIX = "src/main/java/meteordevelopment/meteorclient"

# 26.3 -> 26.1 / 1.21.x names (applied in order)
API = [
    ("mc.gui.screen()", "mc.screen"),
    ("mc.gui.setScreen(", "mc.setScreen("),
    ("mc.gui.hud.", "mc.gui."),
    # Meteor's MeteorClient entrypoint -> our hub (event bus, mc, LOG, config folder)
    ("com.axell.voidclient.client.meteor.MeteorClient", "com.axell.voidclient.client.meteor.VoidCore"),
    ("MeteorClient.", "VoidCore."),
]
# 26.3 split the registry constants out of EntityType / BlockEntityType
API_RE = [
    (re.compile(r"\bBlockEntityTypes\b"), "BlockEntityType"),
    (re.compile(r"\bEntityTypes\b"), "EntityType"),
    # src/ is written with 1.21.11 names; stonecutter.gradle.kts maps them forward to 26.1
    (re.compile(r"\bContainerInput\b"), "ClickType"),
    (re.compile(r"\bGuiGraphicsExtractor\b"), "GuiGraphics"),
    (re.compile(r"\.handleContainerInput\("), ".handleInventoryMouseClick("),
    # compat guard (.github/scripts/check-compat.sh): selected hotbar slot goes through McCompat
    (re.compile(r"((?<![\w.])(?:\w+\.)*\w+\.getInventory\(\))\.getSelectedSlot\(\)"), r"McCompat.selectedSlot(\1)"),
    (re.compile(r"((?<![\w.])(?:\w+\.)*\w+\.getInventory\(\))\.setSelectedSlot\(([^;]*?)\);"), r"McCompat.setSelectedSlot(\1, \2);"),
    # 1.21.11 dropped the get- prefix on Camera#position; 26.3 renamed getMainCamera
    (re.compile(r"\bmc\.gameRenderer\.mainCamera\(\)\.position\(\)"), "ClientCompat.camPos(mc.gameRenderer.getMainCamera())"),
    (re.compile(r"\.mainCamera\(\)"), ".getMainCamera()"),
    (re.compile(r"\(\(IMultiPlayerGameMode\) mc\.gameMode\)\.meteor\$syncSelected\(\)"), "((MultiPlayerGameModeAccessor) mc.gameMode).void$syncSelected()"),
]

IMPORTS = {
    "McCompat.": "com.axell.voidclient.compat.McCompat",
    "ClientCompat.": "com.axell.voidclient.client.compat.ClientCompat",
    "MultiPlayerGameModeAccessor": "com.axell.voidclient.client.mixin.MultiPlayerGameModeAccessor",
}

# annotations whose jars are not on every target's classpath
DROP_LINES = re.compile(r"^import org\.jspecify\.annotations\.\w+;\n|^import org\.jetbrains\.annotations\.\w+;\n", re.M)
DROP_ANNOT = re.compile(r"@(?:Nullable|NonNull|NotNull|Range\([^)]*\))\s+")


def unnamed(text: str) -> str:
    counter = [0]

    def fresh(_m=None):
        counter[0] += 1
        return "unused" + (str(counter[0]) if counter[0] > 1 else "")

    # catch (X _)  /  catch (A | B _)
    text = re.sub(r"(catch \([\w.| ]+?) _\)", lambda m: m.group(1) + " " + fresh() + ")", text)
    # multi-pattern labels (Java 22+): case A _, B _ -> expr;  =>  one label per type
    def split(m):
        types = [x.strip()[:-1].strip() for x in m.group(2).split(",")]
        return "".join(f"{m.group(1)}case {ty} {fresh()} -> {m.group(3)}" for ty in types)
    text = re.sub(r"([ \t]*)case ((?:[\w.]+ _\s*,\s*)+[\w.]+ _) -> ([^\n]*\n)", split, text)
    # lambdas: _ -> , (_, _) ->, (a, _) ->
    text = re.sub(r"(?<![\w$])_(?=\s*->)", lambda m: fresh(), text)
    text = re.sub(r"\(\s*_\s*,", lambda m: "(" + fresh() + ",", text)
    text = re.sub(r",\s*_\s*\)", lambda m: ", " + fresh() + ")", text)
    # single type patterns: case Foo _ ->
    text = re.sub(r"(case [\w.]+) _ ->", lambda m: m.group(1) + " " + fresh() + " ->", text)
    return text


def port(meteor_root: str, sha: str, rel: str) -> str:
    rel = rel[:-5] if rel.endswith(".java") else rel
    src = os.path.join(meteor_root, SRC_PREFIX, rel + ".java")
    text = open(src, encoding="utf-8").read()
    # a few Meteor files write the project URL with a trailing slash
    text = text.replace("distribution (https://github.com/MeteorDevelopment/meteor-client/).", "distribution (https://github.com/MeteorDevelopment/meteor-client).", 1)
    if not text.startswith(HEADER):
        raise SystemExit(f"{rel}: unexpected header")
    notice = (
        "/*\n"
        " * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).\n"
        " * Copyright (c) Meteor Development.\n"
        " *\n"
        " * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).\n"
        f" * Original: https://github.com/MeteorDevelopment/meteor-client/blob/{sha[:10]}/{SRC_PREFIX}/{rel}.java\n"
        " */\n"
    )
    text = notice + text[len(HEADER):]
    text = text.replace("meteordevelopment.meteorclient", "com.axell.voidclient.client.meteor")
    for a, b in API:
        text = text.replace(a, b)
    for a, b in API_RE:
        text = a.sub(b, text)
    text = re.sub(r"import com\.axell\.voidclient\.client\.meteor\.mixininterface\.IMultiPlayerGameMode;\n", "", text)
    for needle, imp in IMPORTS.items():
        if needle in text and f"import {imp};" not in text:
            text = re.sub(r"(\npackage [\w.]+;\n)", r"\1\nimport " + imp + ";", text, count=1)
    text = unnamed(text)
    text = DROP_LINES.sub("", text)
    text = DROP_ANNOT.sub("", text)
    out = os.path.join(DEST, rel + ".java")
    os.makedirs(os.path.dirname(out), exist_ok=True)
    with open(out, "w", encoding="utf-8") as f:
        f.write(text)
    return out


def main():
    if len(sys.argv) < 4:
        print(__doc__)
        sys.exit(1)
    root, sha = sys.argv[1], sys.argv[2]
    for rel in sys.argv[3:]:
        print(port(root, sha, rel))


if __name__ == "__main__":
    main()
