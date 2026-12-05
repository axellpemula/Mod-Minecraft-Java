package com.axell.voidclient.autopilot;

import java.util.HashMap;
import java.util.Locale;
import java.util.Map;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;

/**
 * Ore families the Auto Pilot miner can hunt. Shared between server (settings validation)
 * and client (ore scanning / HUD labels). Each family occupies one bit in the profile masks.
 */
public enum AutoPilotOre {
	COAL("coal", "Coal", Blocks.COAL_ORE, Blocks.DEEPSLATE_COAL_ORE),
	COPPER("copper", "Copper", Blocks.COPPER_ORE, Blocks.DEEPSLATE_COPPER_ORE),
	IRON("iron", "Iron", Blocks.IRON_ORE, Blocks.DEEPSLATE_IRON_ORE),
	GOLD("gold", "Gold", Blocks.GOLD_ORE, Blocks.DEEPSLATE_GOLD_ORE, Blocks.NETHER_GOLD_ORE),
	REDSTONE("redstone", "Redstone", Blocks.REDSTONE_ORE, Blocks.DEEPSLATE_REDSTONE_ORE),
	LAPIS("lapis", "Lapis", Blocks.LAPIS_ORE, Blocks.DEEPSLATE_LAPIS_ORE),
	DIAMOND("diamond", "Diamond", Blocks.DIAMOND_ORE, Blocks.DEEPSLATE_DIAMOND_ORE),
	EMERALD("emerald", "Emerald", Blocks.EMERALD_ORE, Blocks.DEEPSLATE_EMERALD_ORE),
	QUARTZ("quartz", "Quartz", Blocks.NETHER_QUARTZ_ORE),
	DEBRIS("debris", "Debris", Blocks.ANCIENT_DEBRIS);

	public static final int ALL_MASK = (1 << values().length) - 1;
	public static final int DEFAULT_MASK = IRON.bit() | GOLD.bit() | REDSTONE.bit() | LAPIS.bit()
			| DIAMOND.bit() | EMERALD.bit() | DEBRIS.bit();
	public static final int DEFAULT_PRIORITY = DIAMOND.bit() | DEBRIS.bit();

	private static final Map<Block, AutoPilotOre> BY_BLOCK = new HashMap<>();
	private static final Map<String, AutoPilotOre> BY_KEY = new HashMap<>();

	static {
		for (AutoPilotOre ore : values()) {
			for (Block b : ore.blocks) {
				BY_BLOCK.put(b, ore);
			}
			BY_KEY.put(ore.key, ore);
		}
	}

	public final String key;
	public final String label;
	private final Block[] blocks;

	AutoPilotOre(String key, String label, Block... blocks) {
		this.key = key;
		this.label = label;
		this.blocks = blocks;
	}

	public int bit() {
		return 1 << ordinal();
	}

	public boolean in(int mask) {
		return (mask & bit()) != 0;
	}

	public static AutoPilotOre byBlock(Block block) {
		return block == null ? null : BY_BLOCK.get(block);
	}

	public static AutoPilotOre byKey(String key) {
		return key == null ? null : BY_KEY.get(key.toLowerCase(Locale.ROOT));
	}
}
