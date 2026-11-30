package com.axell.hardcoretools.builder;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.zip.GZIPInputStream;

import com.axell.hardcoretools.HardcoreToolsMod;

import net.minecraft.block.AttachedStemBlock;
import net.minecraft.block.BambooShootBlock;
import net.minecraft.block.BannerBlock;
import net.minecraft.block.BedBlock;
import net.minecraft.block.BellBlock;
import net.minecraft.block.BigDripleafStemBlock;
import net.minecraft.block.Block;
import net.minecraft.block.BlockState;
import net.minecraft.block.Blocks;
import net.minecraft.block.ButtonBlock;
import net.minecraft.block.CandleBlock;
import net.minecraft.block.CarpetBlock;
import net.minecraft.block.CaveVinesBodyBlock;
import net.minecraft.block.CaveVinesHeadBlock;
import net.minecraft.block.CocoaBlock;
import net.minecraft.block.ComparatorBlock;
import net.minecraft.block.DirtPathBlock;
import net.minecraft.block.DoorBlock;
import net.minecraft.block.FarmlandBlock;
import net.minecraft.block.FenceBlock;
import net.minecraft.block.FlowerPotBlock;
import net.minecraft.block.HangingSignBlock;
import net.minecraft.block.KelpBlock;
import net.minecraft.block.KelpPlantBlock;
import net.minecraft.block.LadderBlock;
import net.minecraft.block.LanternBlock;
import net.minecraft.block.LavaCauldronBlock;
import net.minecraft.block.LeveledCauldronBlock;
import net.minecraft.block.LeverBlock;
import net.minecraft.block.PaneBlock;
import net.minecraft.block.PlantBlock;
import net.minecraft.block.PointedDripstoneBlock;
import net.minecraft.block.PressurePlateBlock;
import net.minecraft.block.RedstoneWireBlock;
import net.minecraft.block.RepeaterBlock;
import net.minecraft.block.SeaPickleBlock;
import net.minecraft.block.SignBlock;
import net.minecraft.block.SlabBlock;
import net.minecraft.block.StairsBlock;
import net.minecraft.block.StemBlock;
import net.minecraft.block.SugarCaneBlock;
import net.minecraft.block.SweetBerryBushBlock;
import net.minecraft.block.TorchBlock;
import net.minecraft.block.TripwireBlock;
import net.minecraft.block.TripwireHookBlock;
import net.minecraft.block.VineBlock;
import net.minecraft.block.WallBannerBlock;
import net.minecraft.block.WallBlock;
import net.minecraft.block.WallHangingSignBlock;
import net.minecraft.block.WallSignBlock;
import net.minecraft.block.WallTorchBlock;
import net.minecraft.block.WeepingVinesBlock;
import net.minecraft.block.WeepingVinesPlantBlock;
import net.minecraft.block.enums.BedPart;
import net.minecraft.block.enums.DoubleBlockHalf;
import net.minecraft.block.enums.SlabType;
import net.minecraft.item.Item;
import net.minecraft.item.Items;
import net.minecraft.registry.Registries;
import net.minecraft.state.StateManager;
import net.minecraft.state.property.Properties;
import net.minecraft.state.property.Property;
import net.minecraft.util.BlockRotation;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.BlockPos;
import net.minecraft.util.math.Direction;

/**
 * Shared client/server blueprint catalog for all 308 structures ported from
 * {@code axellpemula/House-Builder}.
 */
public final class HouseBuilderCatalog {
	private static final String RESOURCE_PATH = "/data/hardcore_tools/builder/structures.bin.gz";

	public static final class StructureEntry {
		public final int index;
		public final String id;
		public final String category;
		public final String subGroup;
		public final String subGroupEn;
		public final String subGroupId;
		public final String nameEn;
		public final String nameId;
		public final int sizeX;
		public final int sizeY;
		public final int sizeZ;
		public final int markerX;
		public final int markerY;
		public final int markerZ;
		public final int emeraldTierCost;
		public final int solidBlockCount;
		public final short[] cuboidStateIds;
		public final byte[] cuboidBounds; // 6 bytes per cuboid: x0, y0, z0, x1, y1, z1

		private volatile Map<Item, Integer> cachedMaterialCounts;
		private volatile int cachedTotalItemCost = -1;

		StructureEntry(
				int index,
				String id,
				String category,
				String subGroup,
				String subGroupEn,
				String subGroupId,
				String nameEn,
				String nameId,
				int sizeX,
				int sizeY,
				int sizeZ,
				int markerX,
				int markerY,
				int markerZ,
				int emeraldTierCost,
				int solidBlockCount,
				short[] cuboidStateIds,
				byte[] cuboidBounds
		) {
			this.index = index;
			this.id = id;
			this.category = category;
			this.subGroup = subGroup;
			this.subGroupEn = subGroupEn;
			this.subGroupId = subGroupId;
			this.nameEn = nameEn;
			this.nameId = nameId;
			this.sizeX = sizeX;
			this.sizeY = sizeY;
			this.sizeZ = sizeZ;
			this.markerX = markerX;
			this.markerY = markerY;
			this.markerZ = markerZ;
			this.emeraldTierCost = emeraldTierCost;
			this.solidBlockCount = solidBlockCount;
			this.cuboidStateIds = cuboidStateIds;
			this.cuboidBounds = cuboidBounds;
		}

		public int cuboidCount() {
			return cuboidStateIds.length;
		}

		public int stateIdAt(int cuboidIdx) {
			return cuboidStateIds[cuboidIdx] & 0xFFFF;
		}

		public int x0(int cuboidIdx) {
			return cuboidBounds[cuboidIdx * 6] & 0xFF;
		}

		public int y0(int cuboidIdx) {
			return cuboidBounds[cuboidIdx * 6 + 1] & 0xFF;
		}

		public int z0(int cuboidIdx) {
			return cuboidBounds[cuboidIdx * 6 + 2] & 0xFF;
		}

		public int x1(int cuboidIdx) {
			return cuboidBounds[cuboidIdx * 6 + 3] & 0xFF;
		}

		public int y1(int cuboidIdx) {
			return cuboidBounds[cuboidIdx * 6 + 4] & 0xFF;
		}

		public int z1(int cuboidIdx) {
			return cuboidBounds[cuboidIdx * 6 + 5] & 0xFF;
		}

		public String displayName(boolean indonesian) {
			return indonesian && nameId != null && !nameId.isBlank() ? nameId : nameEn;
		}

		public String displaySubGroup(boolean indonesian) {
			return indonesian && subGroupId != null && !subGroupId.isBlank() ? subGroupId : subGroupEn;
		}

		public Map<Item, Integer> getRequiredMaterials() {
			Map<Item, Integer> local = this.cachedMaterialCounts;
			if (local != null) {
				return local;
			}
			ensureLoaded();
			Map<Item, Integer> counts = new HashMap<>();
			int n = cuboidCount();
			for (int i = 0; i < n; i++) {
				int sid = stateIdAt(i);
				if (sid <= 0) continue;
				Item reqItem = stateRequiredItem[sid];
				int mult = stateItemMultiplier[sid];
				if (reqItem == null || reqItem == Items.AIR || mult <= 0) continue;
				int vol = (x1(i) - x0(i) + 1) * (y1(i) - y0(i) + 1) * (z1(i) - z0(i) + 1);
				counts.merge(reqItem, vol * mult, Integer::sum);
			}
			List<Map.Entry<Item, Integer>> sorted = new ArrayList<>(counts.entrySet());
			sorted.sort((a, b) -> Integer.compare(b.getValue(), a.getValue()));
			Map<Item, Integer> ordered = new LinkedHashMap<>();
			int total = 0;
			for (Map.Entry<Item, Integer> e : sorted) {
				ordered.put(e.getKey(), e.getValue());
				total += e.getValue();
			}
			Map<Item, Integer> unmod = Collections.unmodifiableMap(ordered);
			this.cachedTotalItemCost = total;
			this.cachedMaterialCounts = unmod;
			return unmod;
		}

		public int getTotalRequiredItems() {
			if (this.cachedTotalItemCost < 0) {
				getRequiredMaterials();
			}
			return Math.max(0, this.cachedTotalItemCost);
		}
	}

	private static volatile boolean loaded = false;
	private static String[] globalStateStrings = new String[0];
	private static BlockState[][] rotatedStates = new BlockState[4][0];
	private static boolean[] stateDeferred = new boolean[0];
	private static boolean[] stateNeedsConnect = new boolean[0];
	private static Item[] stateRequiredItem = new Item[0];
	private static byte[] stateItemMultiplier = new byte[0];
	private static int[] statePreviewColor = new int[0];
	private static List<StructureEntry> structures = List.of();
	private static Map<String, StructureEntry> byId = Map.of();

	private HouseBuilderCatalog() {
	}

	public static synchronized void ensureLoaded() {
		if (loaded) {
			return;
		}
		long t0 = System.currentTimeMillis();
		try (InputStream raw = HouseBuilderCatalog.class.getResourceAsStream(RESOURCE_PATH)) {
			if (raw == null) {
				HardcoreToolsMod.LOGGER.error("Missing House Builder blueprint archive at {}", RESOURCE_PATH);
				loaded = true;
				return;
			}
			try (DataInputStream in = new DataInputStream(new BufferedInputStream(new GZIPInputStream(raw, 65536)))) {
				byte[] magic = new byte[4];
				in.readFully(magic);
				String magicStr = new String(magic, StandardCharsets.US_ASCII);
				if (!"HBJ1".equals(magicStr)) {
					throw new IllegalStateException("Invalid House Builder archive header: " + magicStr);
				}

				int palCount = in.readUnsignedShort();
				String[] palStrings = new String[palCount];
				for (int i = 0; i < palCount; i++) {
					palStrings[i] = readUtf(in);
				}

				BlockState[][] rotTable = new BlockState[4][palCount];
				boolean[] deferred = new boolean[palCount];
				boolean[] connect = new boolean[palCount];
				Item[] reqItems = new Item[palCount];
				byte[] reqMult = new byte[palCount];
				int[] previewColors = new int[palCount];

				for (int i = 0; i < palCount; i++) {
					BlockState base = parseBlockState(palStrings[i]);
					rotTable[0][i] = base;
					// ots_core.js rotatePoint:
					//   90  -> (z, sizeX - 1 - x) => N->W->S->E = COUNTERCLOCKWISE_90
					//   180 -> (sizeX - 1 - x, sizeZ - 1 - z)  = CLOCKWISE_180
					//   270 -> (sizeZ - 1 - z, x) => N->E->S->W = CLOCKWISE_90
					rotTable[1][i] = base.rotate(BlockRotation.COUNTERCLOCKWISE_90);
					rotTable[2][i] = base.rotate(BlockRotation.CLOCKWISE_180);
					rotTable[3][i] = base.rotate(BlockRotation.CLOCKWISE_90);

					Block block = base.getBlock();
					deferred[i] = classifyDeferred(base, block);
					connect[i] = (block instanceof StairsBlock)
							|| (block instanceof FenceBlock)
							|| (block instanceof PaneBlock)
							|| (block instanceof WallBlock);
					reqItems[i] = resolveSurvivalItem(base, block);
					reqMult[i] = (byte) resolveSurvivalItemCount(base, block, reqItems[i]);
					previewColors[i] = classifyPreviewColor(palStrings[i], base, block);
				}

				int structCount = in.readUnsignedShort();
				List<StructureEntry> list = new ArrayList<>(structCount);
				Map<String, StructureEntry> map = new LinkedHashMap<>(structCount * 2);

				for (int s = 0; s < structCount; s++) {
					String id = readUtf(in);
					String cat = readUtf(in);
					String sub = readUtf(in);
					String subEn = readUtf(in);
					String subId = readUtf(in);
					String nameEn = readUtf(in);
					String nameId = readUtf(in);
					int sx = in.readUnsignedByte();
					int sy = in.readUnsignedByte();
					int sz = in.readUnsignedByte();
					int mx = in.readByte();
					int my = in.readByte();
					int mz = in.readByte();
					int cost = in.readUnsignedShort();
					int solidCount = in.readInt();
					int cuboidCount = in.readInt();

					short[] sids = new short[cuboidCount];
					byte[] bounds = new byte[cuboidCount * 6];
					for (int c = 0; c < cuboidCount; c++) {
						sids[c] = (short) in.readUnsignedShort();
						in.readFully(bounds, c * 6, 6);
					}

					StructureEntry entry = new StructureEntry(
							s, id, cat, sub, subEn, subId, nameEn, nameId,
							sx, sy, sz, mx, my, mz, cost, solidCount, sids, bounds
					);
					list.add(entry);
					map.put(id, entry);
				}

				globalStateStrings = palStrings;
				rotatedStates = rotTable;
				stateDeferred = deferred;
				stateNeedsConnect = connect;
				stateRequiredItem = reqItems;
				stateItemMultiplier = reqMult;
				statePreviewColor = previewColors;
				structures = Collections.unmodifiableList(list);
				byId = Collections.unmodifiableMap(map);
				loaded = true;
				HardcoreToolsMod.LOGGER.info(
						"Loaded {} House Builder blueprints ({} palette states) in {} ms",
						structCount, palCount, System.currentTimeMillis() - t0
				);
			}
		} catch (Exception e) {
			HardcoreToolsMod.LOGGER.error("Failed to load House Builder blueprints", e);
			loaded = true;
		}
	}

	private static String readUtf(DataInputStream in) throws Exception {
		int len = in.readUnsignedShort();
		if (len == 0) return "";
		byte[] buf = new byte[len];
		in.readFully(buf);
		return new String(buf, StandardCharsets.UTF_8);
	}

	private static BlockState parseBlockState(String spec) {
		if (spec == null || spec.isEmpty() || "air".equals(spec)) {
			return Blocks.AIR.getDefaultState();
		}
		int bracket = spec.indexOf('[');
		String blockPath = bracket >= 0 ? spec.substring(0, bracket) : spec;
		Identifier id = blockPath.indexOf(':') >= 0 ? Identifier.of(blockPath) : Identifier.ofVanilla(blockPath);
		Block block = Registries.BLOCK.get(id);
		BlockState state = block.getDefaultState();
		if (bracket >= 0 && spec.endsWith("]")) {
			StateManager<Block, BlockState> manager = block.getStateManager();
			String propsPart = spec.substring(bracket + 1, spec.length() - 1);
			if (!propsPart.isEmpty()) {
				String[] pairs = propsPart.split(",");
				for (String pair : pairs) {
					int eq = pair.indexOf('=');
					if (eq <= 0) continue;
					String pName = pair.substring(0, eq).trim();
					String pVal = pair.substring(eq + 1).trim();
					Property<?> prop = manager.getProperty(pName);
					if (prop != null) {
						state = applyProperty(state, prop, pVal);
					}
				}
			}
		}
		return state;
	}

	private static <T extends Comparable<T>> BlockState applyProperty(BlockState state, Property<T> prop, String valStr) {
		Optional<T> parsed = prop.parse(valStr);
		return parsed.map(v -> state.with(prop, v)).orElse(state);
	}

	private static boolean classifyDeferred(BlockState state, Block block) {
		if (state.isAir()) return false;
		return (block instanceof DoorBlock)
				|| (block instanceof BedBlock)
				|| (block instanceof TorchBlock)
				|| (block instanceof WallTorchBlock)
				|| (block instanceof LanternBlock)
				|| (block instanceof SignBlock)
				|| (block instanceof WallSignBlock)
				|| (block instanceof HangingSignBlock)
				|| (block instanceof WallHangingSignBlock)
				|| (block instanceof BannerBlock)
				|| (block instanceof WallBannerBlock)
				|| (block instanceof CarpetBlock)
				|| (block instanceof PlantBlock)
				|| (block instanceof ButtonBlock)
				|| (block instanceof LeverBlock)
				|| (block instanceof PressurePlateBlock)
				|| (block instanceof LadderBlock)
				|| (block instanceof VineBlock)
				|| (block instanceof BellBlock)
				|| (block instanceof CandleBlock)
				|| (block instanceof FlowerPotBlock)
				|| (block instanceof PointedDripstoneBlock)
				|| (block instanceof SugarCaneBlock)
				|| (block instanceof KelpBlock)
				|| (block instanceof KelpPlantBlock)
				|| (block instanceof WeepingVinesBlock)
				|| (block instanceof WeepingVinesPlantBlock)
				|| (block instanceof CaveVinesHeadBlock)
				|| (block instanceof CaveVinesBodyBlock)
				|| (block instanceof RepeaterBlock)
				|| (block instanceof ComparatorBlock)
				|| (block instanceof RedstoneWireBlock)
				|| (block instanceof TripwireBlock)
				|| (block instanceof TripwireHookBlock);
	}

	private static Item resolveSurvivalItem(BlockState state, Block block) {
		if (state.isAir() || block == Blocks.WATER || block == Blocks.LAVA || block == Blocks.FIRE
				|| block == Blocks.SOUL_FIRE || block == Blocks.BUBBLE_COLUMN) {
			return Items.AIR;
		}
		if (block instanceof FarmlandBlock || block instanceof DirtPathBlock) {
			return Items.DIRT;
		}
		if (block instanceof LeveledCauldronBlock || block instanceof LavaCauldronBlock) {
			return Items.CAULDRON;
		}
		if (block instanceof FlowerPotBlock && block != Blocks.FLOWER_POT) {
			return Items.FLOWER_POT;
		}
		if (block instanceof CaveVinesBodyBlock || block instanceof CaveVinesHeadBlock) {
			return Items.GLOW_BERRIES;
		}
		if (block instanceof KelpPlantBlock) {
			return Items.KELP;
		}
		if (block instanceof WeepingVinesPlantBlock) {
			return Items.WEEPING_VINES;
		}
		if (block instanceof BigDripleafStemBlock) {
			return Items.BIG_DRIPLEAF;
		}
		if (block instanceof BambooShootBlock) {
			return Items.BAMBOO;
		}
		if (block instanceof CocoaBlock) {
			return Items.COCOA_BEANS;
		}
		if (block instanceof SweetBerryBushBlock) {
			return Items.SWEET_BERRIES;
		}
		if (block instanceof TripwireBlock) {
			return Items.STRING;
		}
		if (block instanceof RedstoneWireBlock) {
			return Items.REDSTONE;
		}
		if (block instanceof StemBlock || block instanceof AttachedStemBlock) {
			return block == Blocks.PUMPKIN_STEM || block == Blocks.ATTACHED_PUMPKIN_STEM
					? Items.PUMPKIN_SEEDS : Items.MELON_SEEDS;
		}
		return block.asItem();
	}

	private static int resolveSurvivalItemCount(BlockState state, Block block, Item resolvedItem) {
		if (resolvedItem == null || resolvedItem == Items.AIR) {
			return 0;
		}
		if (state.contains(Properties.DOUBLE_BLOCK_HALF)
				&& state.get(Properties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
			return 0;
		}
		if (state.contains(Properties.BED_PART)
				&& state.get(Properties.BED_PART) == BedPart.HEAD) {
			return 0;
		}
		if (block instanceof SlabBlock && state.contains(Properties.SLAB_TYPE)
				&& state.get(Properties.SLAB_TYPE) == SlabType.DOUBLE) {
			return 2;
		}
		if (block instanceof CandleBlock && state.contains(Properties.CANDLES)) {
			return state.get(Properties.CANDLES);
		}
		if (block instanceof SeaPickleBlock && state.contains(Properties.PICKLES)) {
			return state.get(Properties.PICKLES);
		}
		return 1;
	}

	private static int classifyPreviewColor(String spec, BlockState state, Block block) {
		if (state.isAir()) return 0;
		String n = spec.toLowerCase(Locale.ROOT);
		if (block == Blocks.WATER) return 0x66389BFF;
		if (block == Blocks.LAVA) return 0xAAFF6B24;
		if (n.contains("glass")) return 0x5288EEFF;
		if (n.contains("cherry_leaves") || n.contains("pink_petals")) return 0x8CFF94C2;
		if (n.contains("leaves") || n.contains("azalea") || n.contains("moss") || n.contains("grass")
				|| n.contains("vine") || n.contains("bamboo") || n.contains("fern") || n.contains("bush")
				|| n.contains("dripleaf") || n.contains("lily")) {
			return 0x843CD472;
		}
		if (n.contains("lantern") || n.contains("torch") || n.contains("glowstone")
				|| n.contains("froglight") || n.contains("shroomlight") || n.contains("sea_lantern")
				|| n.contains("campfire") || n.contains("candle")) {
			return 0xCCFFE570;
		}
		if (n.contains("spruce") || n.contains("dark_oak") || n.contains("mud") || n.contains("soul")
				|| n.contains("brown")) {
			return 0x8C9E6B43;
		}
		if (n.contains("oak") || n.contains("birch") || n.contains("bamboo_mosaic")
				|| n.contains("beehive") || n.contains("barrel") || n.contains("chest")
				|| n.contains("bookshelf") || n.contains("hay") || n.contains("sandstone")) {
			return 0x8CD9A86C;
		}
		if (n.contains("brick") || n.contains("terracotta") || n.contains("granite")
				|| n.contains("acacia") || n.contains("mangrove") || n.contains("crimson")
				|| n.contains("copper") || n.contains("resin")) {
			return 0x8CD96B52;
		}
		if (n.contains("warped") || n.contains("prismarine") || n.contains("cyan") || n.contains("oxidized")) {
			return 0x8C3BB8B0;
		}
		if (n.contains("quartz") || n.contains("calcite") || n.contains("diorite")
				|| n.contains("white") || n.contains("bone") || n.contains("pale_oak") || n.contains("snow")) {
			return 0x8CEBF2F7;
		}
		if (n.contains("deepslate") || n.contains("blackstone") || n.contains("basalt") || n.contains("tuff")) {
			return 0x8C586370;
		}
		return 0x8498AAB8;
	}

	public static List<StructureEntry> getAll() {
		ensureLoaded();
		return structures;
	}

	public static StructureEntry getById(String id) {
		ensureLoaded();
		if (id == null || id.isBlank()) {
			return structures.isEmpty() ? null : structures.get(0);
		}
		return byId.getOrDefault(id, structures.isEmpty() ? null : structures.get(0));
	}

	public static BlockState getRotatedState(int stateId, int rotDeg) {
		ensureLoaded();
		if (stateId <= 0 || stateId >= rotatedStates[0].length) {
			return Blocks.AIR.getDefaultState();
		}
		int rIdx = rotationIndex(rotDeg);
		return rotatedStates[rIdx][stateId];
	}

	public static boolean isDeferredState(int stateId) {
		return stateId > 0 && stateId < stateDeferred.length && stateDeferred[stateId];
	}

	public static boolean needsNeighborConnect(int stateId) {
		return stateId > 0 && stateId < stateNeedsConnect.length && stateNeedsConnect[stateId];
	}

	public static Item getRequiredItem(int stateId) {
		return (stateId > 0 && stateId < stateRequiredItem.length) ? stateRequiredItem[stateId] : Items.AIR;
	}

	public static int getRequiredItemMultiplier(int stateId) {
		return (stateId > 0 && stateId < stateItemMultiplier.length) ? (stateItemMultiplier[stateId] & 0xFF) : 0;
	}

	public static int getPreviewColor(int stateId) {
		return (stateId > 0 && stateId < statePreviewColor.length) ? statePreviewColor[stateId] : 0;
	}

	public static int size() {
		ensureLoaded();
		return structures.size();
	}

	// ==================== COORDINATE & ROTATION MATH ====================

	public static int normalizeRotation(int rotDeg) {
		int r = ((rotDeg % 360) + 360) % 360;
		return (r / 90) * 90;
	}

	public static int rotationIndex(int rotDeg) {
		return (normalizeRotation(rotDeg) / 90) & 3;
	}

	public static int defaultRotationForFacing(Direction horizontalFacing) {
		if (horizontalFacing == null) return 0;
		return switch (horizontalFacing) {
			case WEST -> 90;
			case SOUTH -> 180;
			case EAST -> 270;
			default -> 0; // NORTH -> marker at South edge extends North in front of player!
		};
	}

	public static int rotateLocalX(int lx, int lz, int rotDeg, int sizeX, int sizeZ) {
		return switch (normalizeRotation(rotDeg)) {
			case 90 -> lz;
			case 180 -> sizeX - 1 - lx;
			case 270 -> sizeZ - 1 - lz;
			default -> lx;
		};
	}

	public static int rotateLocalZ(int lx, int lz, int rotDeg, int sizeX, int sizeZ) {
		return switch (normalizeRotation(rotDeg)) {
			case 90 -> sizeX - 1 - lx;
			case 180 -> sizeZ - 1 - lz;
			case 270 -> lx;
			default -> lz;
		};
	}

	public static BlockPos computeWorldMinCorner(StructureEntry entry, BlockPos origin, int rotDeg) {
		int rmx = rotateLocalX(entry.markerX, entry.markerZ, rotDeg, entry.sizeX, entry.sizeZ);
		int rmz = rotateLocalZ(entry.markerX, entry.markerZ, rotDeg, entry.sizeX, entry.sizeZ);
		return new BlockPos(
				origin.getX() - rmx,
				origin.getY() - entry.markerY,
				origin.getZ() - rmz
		);
	}

	public static int rotatedSizeX(StructureEntry entry, int rotDeg) {
		int r = normalizeRotation(rotDeg);
		return (r == 90 || r == 270) ? entry.sizeZ : entry.sizeX;
	}

	public static int rotatedSizeZ(StructureEntry entry, int rotDeg) {
		int r = normalizeRotation(rotDeg);
		return (r == 90 || r == 270) ? entry.sizeX : entry.sizeZ;
	}
}
