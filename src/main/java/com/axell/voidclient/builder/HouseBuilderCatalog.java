package com.axell.voidclient.builder;

import java.io.BufferedInputStream;
import java.io.DataInputStream;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Optional;
import java.util.stream.Stream;
import java.util.zip.GZIPInputStream;

import com.axell.voidclient.VoidMod;
import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonArray;
import com.google.gson.JsonElement;
import com.google.gson.JsonObject;

import net.fabricmc.loader.api.FabricLoader;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.AttachedStemBlock;
import net.minecraft.world.level.block.BambooSaplingBlock;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.BellBlock;
import net.minecraft.world.level.block.BigDripleafStemBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.ButtonBlock;
import net.minecraft.world.level.block.CandleBlock;
import net.minecraft.world.level.block.CarpetBlock;
import net.minecraft.world.level.block.CaveVinesBlock;
import net.minecraft.world.level.block.CaveVinesPlantBlock;
import net.minecraft.world.level.block.CeilingHangingSignBlock;
import net.minecraft.world.level.block.CocoaBlock;
import net.minecraft.world.level.block.ComparatorBlock;
import net.minecraft.world.level.block.DirtPathBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.FarmBlock;
import net.minecraft.world.level.block.FenceBlock;
import net.minecraft.world.level.block.FlowerPotBlock;
import net.minecraft.world.level.block.IronBarsBlock;
import net.minecraft.world.level.block.KelpBlock;
import net.minecraft.world.level.block.KelpPlantBlock;
import net.minecraft.world.level.block.LadderBlock;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LavaCauldronBlock;
import net.minecraft.world.level.block.LayeredCauldronBlock;
import net.minecraft.world.level.block.LeverBlock;
import net.minecraft.world.level.block.PointedDripstoneBlock;
import net.minecraft.world.level.block.PressurePlateBlock;
import net.minecraft.world.level.block.RedStoneWireBlock;
import net.minecraft.world.level.block.RepeaterBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SeaPickleBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.StandingSignBlock;
import net.minecraft.world.level.block.StemBlock;
import net.minecraft.world.level.block.SugarCaneBlock;
import net.minecraft.world.level.block.SweetBerryBushBlock;
import net.minecraft.world.level.block.TorchBlock;
import net.minecraft.world.level.block.TripWireBlock;
import net.minecraft.world.level.block.TripWireHookBlock;
import net.minecraft.world.level.block.VegetationBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBannerBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.WallHangingSignBlock;
import net.minecraft.world.level.block.WallSignBlock;
import net.minecraft.world.level.block.WallTorchBlock;
import net.minecraft.world.level.block.WeepingVinesBlock;
import net.minecraft.world.level.block.WeepingVinesPlantBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Property;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Shared client/server blueprint catalog for all 308 structures ported from
 * {@code axellpemula/House-Builder}.
 */
public final class HouseBuilderCatalog {
	private static final String RESOURCE_PATH = "/data/void_client/builder/structures.bin.gz";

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

	public static final class CustomBlueprintData {
		public String id = "";
		public String name = "Custom Blueprint";
		public int sizeX = 1;
		public int sizeY = 1;
		public int sizeZ = 1;
		public int markerX = 0;
		public int markerY = 0;
		public int markerZ = 0;
		public int solidBlockCount = 0;
		public List<String> palette = new ArrayList<>();
		public int[] cuboids = new int[0]; // Flat groups of 7 ints: [localPid, x0, y0, z0, x1, y1, z1, ...]
	}

	private static final Gson GSON = new GsonBuilder().disableHtmlEscaping().create();

	private static volatile boolean loaded = false;
	private static String[] globalStateStrings = new String[0];
	private static final Map<String, Integer> stateSpecToId = new HashMap<>();
	private static volatile BlockState[][] rotatedStates = new BlockState[4][0];
	private static volatile boolean[] stateDeferred = new boolean[0];
	private static volatile boolean[] stateNeedsConnect = new boolean[0];
	private static volatile Item[] stateRequiredItem = new Item[0];
	private static volatile byte[] stateItemMultiplier = new byte[0];
	private static volatile int[] statePreviewColor = new int[0];
	private static List<StructureEntry> builtInStructures = List.of();
	private static final Map<String, CustomBlueprintData> customBlueprints = new LinkedHashMap<>();
	private static volatile List<StructureEntry> structures = List.of();
	private static volatile Map<String, StructureEntry> byId = Map.of();

	private HouseBuilderCatalog() {
	}

	public static Path getCustomBlueprintsDir() {
		return FabricLoader.getInstance().getConfigDir().resolve("void_client").resolve("custom_blueprints");
	}

	public static void ensureLoaded() {
		if (loaded) {
			return;
		}
		ensureLoadedSlow();
	}

	private static synchronized void ensureLoadedSlow() {
		if (loaded) {
			return;
		}
		long t0 = System.currentTimeMillis();
		try (InputStream raw = HouseBuilderCatalog.class.getResourceAsStream(RESOURCE_PATH)) {
			if (raw == null) {
				VoidMod.LOGGER.error("Missing House Builder blueprint archive at {}", RESOURCE_PATH);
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
					rotTable[1][i] = base.rotate(Rotation.COUNTERCLOCKWISE_90);
					rotTable[2][i] = base.rotate(Rotation.CLOCKWISE_180);
					rotTable[3][i] = base.rotate(Rotation.CLOCKWISE_90);

					Block block = base.getBlock();
					deferred[i] = classifyDeferred(base, block);
					connect[i] = (block instanceof StairBlock)
							|| (block instanceof FenceBlock)
							|| (block instanceof IronBarsBlock)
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
				stateSpecToId.clear();
				for (int i = 0; i < palCount; i++) {
					stateSpecToId.put(palStrings[i], i);
				}
				rotatedStates = rotTable;
				stateDeferred = deferred;
				stateNeedsConnect = connect;
				stateRequiredItem = reqItems;
				stateItemMultiplier = reqMult;
				statePreviewColor = previewColors;
				builtInStructures = Collections.unmodifiableList(list);
				loaded = true;
				loadLocalCustomBlueprintsInternal();
				rebuildCombinedCatalogInternal();
				VoidMod.LOGGER.info(
						"Loaded {} built-in + {} custom House Builder blueprints ({} palette states) in {} ms",
						structCount, customBlueprints.size(), globalStateStrings.length, System.currentTimeMillis() - t0
				);
			}
		} catch (Exception e) {
			VoidMod.LOGGER.error("Failed to load House Builder blueprints", e);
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
			return Blocks.AIR.defaultBlockState();
		}
		int bracket = spec.indexOf('[');
		String blockPath = bracket >= 0 ? spec.substring(0, bracket) : spec;
		Identifier id = blockPath.indexOf(':') >= 0 ? Identifier.parse(blockPath) : Identifier.withDefaultNamespace(blockPath);
		Block block = BuiltInRegistries.BLOCK.getValue(id);
		BlockState state = block.defaultBlockState();
		if (bracket >= 0 && spec.endsWith("]")) {
			StateDefinition<Block, BlockState> manager = block.getStateDefinition();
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
		Optional<T> parsed = prop.getValue(valStr);
		return parsed.map(v -> state.setValue(prop, v)).orElse(state);
	}

	private static boolean classifyDeferred(BlockState state, Block block) {
		if (state.isAir()) return false;
		return (block instanceof DoorBlock)
				|| (block instanceof BedBlock)
				|| (block instanceof TorchBlock)
				|| (block instanceof WallTorchBlock)
				|| (block instanceof LanternBlock)
				|| (block instanceof StandingSignBlock)
				|| (block instanceof WallSignBlock)
				|| (block instanceof CeilingHangingSignBlock)
				|| (block instanceof WallHangingSignBlock)
				|| (block instanceof BannerBlock)
				|| (block instanceof WallBannerBlock)
				|| (block instanceof CarpetBlock)
				|| (block instanceof VegetationBlock)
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
				|| (block instanceof CaveVinesBlock)
				|| (block instanceof CaveVinesPlantBlock)
				|| (block instanceof RepeaterBlock)
				|| (block instanceof ComparatorBlock)
				|| (block instanceof RedStoneWireBlock)
				|| (block instanceof TripWireBlock)
				|| (block instanceof TripWireHookBlock);
	}

	private static Item resolveSurvivalItem(BlockState state, Block block) {
		if (state.isAir() || block == Blocks.WATER || block == Blocks.LAVA || block == Blocks.FIRE
				|| block == Blocks.SOUL_FIRE || block == Blocks.BUBBLE_COLUMN) {
			return Items.AIR;
		}
		if (block instanceof FarmBlock || block instanceof DirtPathBlock) {
			return Items.DIRT;
		}
		if (block instanceof LayeredCauldronBlock || block instanceof LavaCauldronBlock) {
			return Items.CAULDRON;
		}
		if (block instanceof FlowerPotBlock && block != Blocks.FLOWER_POT) {
			return Items.FLOWER_POT;
		}
		if (block instanceof CaveVinesPlantBlock || block instanceof CaveVinesBlock) {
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
		if (block instanceof BambooSaplingBlock) {
			return Items.BAMBOO;
		}
		if (block instanceof CocoaBlock) {
			return Items.COCOA_BEANS;
		}
		if (block instanceof SweetBerryBushBlock) {
			return Items.SWEET_BERRIES;
		}
		if (block instanceof TripWireBlock) {
			return Items.STRING;
		}
		if (block instanceof RedStoneWireBlock) {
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
		if (state.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)
				&& state.getValue(BlockStateProperties.DOUBLE_BLOCK_HALF) == DoubleBlockHalf.UPPER) {
			return 0;
		}
		if (state.hasProperty(BlockStateProperties.BED_PART)
				&& state.getValue(BlockStateProperties.BED_PART) == BedPart.HEAD) {
			return 0;
		}
		if (block instanceof SlabBlock && state.hasProperty(BlockStateProperties.SLAB_TYPE)
				&& state.getValue(BlockStateProperties.SLAB_TYPE) == SlabType.DOUBLE) {
			return 2;
		}
		if (block instanceof CandleBlock && state.hasProperty(BlockStateProperties.CANDLES)) {
			return state.getValue(BlockStateProperties.CANDLES);
		}
		if (block instanceof SeaPickleBlock && state.hasProperty(BlockStateProperties.PICKLES)) {
			return state.getValue(BlockStateProperties.PICKLES);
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
			return Blocks.AIR.defaultBlockState();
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

	public static synchronized int customCount() {
		ensureLoaded();
		return customBlueprints.size();
	}

	public static synchronized List<StructureEntry> getCustomEntries() {
		ensureLoaded();
		List<StructureEntry> out = new ArrayList<>();
		for (StructureEntry e : structures) {
			if ("custom".equals(e.category)) {
				out.add(e);
			}
		}
		return out;
	}

	public static synchronized int getOrRegisterStateId(String rawSpec) {
		ensureLoaded();
		String spec = (rawSpec == null || rawSpec.isBlank() || "minecraft:air".equals(rawSpec)) ? "air" : rawSpec;
		Integer existing = stateSpecToId.get(spec);
		if (existing != null) {
			return existing;
		}
		if (spec.startsWith("minecraft:")) {
			Integer stripped = stateSpecToId.get(spec.substring("minecraft:".length()));
			if (stripped != null) {
				stateSpecToId.put(spec, stripped);
				return stripped;
			}
		}

		int newId = globalStateStrings.length;
		if (newId >= 65534) {
			return 0;
		}
		BlockState base = parseBlockState(spec);
		Block block = base.getBlock();

		globalStateStrings = Arrays.copyOf(globalStateStrings, newId + 1);
		globalStateStrings[newId] = spec;

		for (int r = 0; r < 4; r++) {
			rotatedStates[r] = Arrays.copyOf(rotatedStates[r], newId + 1);
		}
		rotatedStates[0][newId] = base;
		rotatedStates[1][newId] = base.rotate(Rotation.COUNTERCLOCKWISE_90);
		rotatedStates[2][newId] = base.rotate(Rotation.CLOCKWISE_180);
		rotatedStates[3][newId] = base.rotate(Rotation.CLOCKWISE_90);

		stateDeferred = Arrays.copyOf(stateDeferred, newId + 1);
		stateDeferred[newId] = classifyDeferred(base, block);

		stateNeedsConnect = Arrays.copyOf(stateNeedsConnect, newId + 1);
		stateNeedsConnect[newId] = (block instanceof StairBlock)
				|| (block instanceof FenceBlock)
				|| (block instanceof IronBarsBlock)
				|| (block instanceof WallBlock);

		stateRequiredItem = Arrays.copyOf(stateRequiredItem, newId + 1);
		Item req = resolveSurvivalItem(base, block);
		stateRequiredItem[newId] = req;

		stateItemMultiplier = Arrays.copyOf(stateItemMultiplier, newId + 1);
		stateItemMultiplier[newId] = (byte) resolveSurvivalItemCount(base, block, req);

		statePreviewColor = Arrays.copyOf(statePreviewColor, newId + 1);
		statePreviewColor[newId] = classifyPreviewColor(spec, base, block);

		stateSpecToId.put(spec, newId);
		return newId;
	}

	public static String formatBlockStateSpec(BlockState state) {
		if (state == null || state.isAir()) {
			return "air";
		}
		Identifier blockId = BuiltInRegistries.BLOCK.getKey(state.getBlock());
		String base = "minecraft".equals(blockId.getNamespace()) ? blockId.getPath() : blockId.toString();
		if (state.equals(state.getBlock().defaultBlockState()) || state.getProperties().isEmpty()) {
			return base;
		}
		List<Property<?>> props = new ArrayList<>(state.getProperties());
		props.sort(Comparator.comparing(Property::getName));
		StringBuilder sb = new StringBuilder(base).append('[');
		boolean first = true;
		for (Property<?> prop : props) {
			if (!first) sb.append(',');
			first = false;
			sb.append(prop.getName()).append('=').append(formatPropertyValue(state, prop));
		}
		sb.append(']');
		return sb.toString();
	}

	private static <T extends Comparable<T>> String formatPropertyValue(BlockState state, Property<T> prop) {
		return prop.getName(state.getValue(prop));
	}

	private static void loadLocalCustomBlueprintsInternal() {
		Path dir = getCustomBlueprintsDir();
		if (!Files.isDirectory(dir)) {
			return;
		}
		try (Stream<Path> files = Files.list(dir)) {
			files.filter(p -> p.getFileName().toString().endsWith(".json"))
					.sorted()
					.forEach(p -> {
						try {
							String raw = Files.readString(p, StandardCharsets.UTF_8);
							CustomBlueprintData data = GSON.fromJson(raw, CustomBlueprintData.class);
							if (isValidCustomData(data)) {
								customBlueprints.put(data.id, data);
							}
						} catch (Exception e) {
							VoidMod.LOGGER.warn("Skipping invalid custom blueprint {}", p, e);
						}
					});
		} catch (Exception e) {
			VoidMod.LOGGER.error("Failed listing custom blueprints dir", e);
		}
	}

	private static boolean isValidCustomData(CustomBlueprintData d) {
		return d != null && d.id != null && !d.id.isBlank()
				&& d.sizeX >= 1 && d.sizeX <= 128
				&& d.sizeY >= 1 && d.sizeY <= 128
				&& d.sizeZ >= 1 && d.sizeZ <= 128
				&& d.palette != null && !d.palette.isEmpty()
				&& d.cuboids != null && (d.cuboids.length % 7 == 0);
	}

	private static StructureEntry buildEntryFromCustomData(int index, CustomBlueprintData d) {
		int pLen = d.palette.size();
		int[] localToGlobal = new int[pLen];
		for (int i = 0; i < pLen; i++) {
			localToGlobal[i] = getOrRegisterStateId(d.palette.get(i));
		}
		int cuboidCount = d.cuboids.length / 7;
		short[] sids = new short[cuboidCount];
		byte[] bounds = new byte[cuboidCount * 6];
		for (int c = 0; c < cuboidCount; c++) {
			int base = c * 7;
			int localPid = d.cuboids[base];
			int globalSid = (localPid >= 0 && localPid < pLen) ? localToGlobal[localPid] : 0;
			sids[c] = (short) globalSid;
			bounds[c * 6] = (byte) Math.max(0, Math.min(255, d.cuboids[base + 1]));
			bounds[c * 6 + 1] = (byte) Math.max(0, Math.min(255, d.cuboids[base + 2]));
			bounds[c * 6 + 2] = (byte) Math.max(0, Math.min(255, d.cuboids[base + 3]));
			bounds[c * 6 + 3] = (byte) Math.max(0, Math.min(255, d.cuboids[base + 4]));
			bounds[c * 6 + 4] = (byte) Math.max(0, Math.min(255, d.cuboids[base + 5]));
			bounds[c * 6 + 5] = (byte) Math.max(0, Math.min(255, d.cuboids[base + 6]));
		}
		String cleanName = (d.name == null || d.name.isBlank()) ? d.id : d.name;
		return new StructureEntry(
				index,
				d.id,
				"custom",
				"custom",
				"Custom",
				"Kustom",
				cleanName,
				cleanName,
				d.sizeX, d.sizeY, d.sizeZ,
				Math.max(-128, Math.min(127, d.markerX)),
				Math.max(-128, Math.min(127, d.markerY)),
				Math.max(-128, Math.min(127, d.markerZ)),
				0,
				Math.max(0, d.solidBlockCount),
				sids,
				bounds
		);
	}

	private static void rebuildCombinedCatalogInternal() {
		List<StructureEntry> combined = new ArrayList<>(builtInStructures.size() + customBlueprints.size());
		Map<String, StructureEntry> map = new LinkedHashMap<>((builtInStructures.size() + customBlueprints.size()) * 2);
		for (StructureEntry e : builtInStructures) {
			combined.add(e);
			map.put(e.id, e);
		}
		int idx = combined.size();
		for (CustomBlueprintData d : customBlueprints.values()) {
			StructureEntry ce = buildEntryFromCustomData(idx++, d);
			combined.add(ce);
			map.put(ce.id, ce);
		}
		structures = Collections.unmodifiableList(combined);
		byId = Collections.unmodifiableMap(map);
	}

	public static synchronized StructureEntry saveCustomBlueprintToDisk(CustomBlueprintData data) {
		ensureLoaded();
		if (!isValidCustomData(data)) {
			return null;
		}
		try {
			Path dir = getCustomBlueprintsDir();
			Files.createDirectories(dir);
			Path file = dir.resolve(data.id + ".json");
			Path tmp = dir.resolve(data.id + ".json.tmp");
			Files.writeString(tmp, GSON.toJson(data), StandardCharsets.UTF_8);
			Files.move(tmp, file, StandardCopyOption.REPLACE_EXISTING);
		} catch (Exception e) {
			VoidMod.LOGGER.error("Failed saving custom blueprint {}", data.id, e);
		}
		customBlueprints.put(data.id, data);
		rebuildCombinedCatalogInternal();
		return byId.get(data.id);
	}

	public static synchronized boolean deleteCustomBlueprintFromDisk(String id) {
		ensureLoaded();
		if (id == null || !customBlueprints.containsKey(id)) {
			return false;
		}
		customBlueprints.remove(id);
		try {
			Path file = getCustomBlueprintsDir().resolve(id + ".json");
			Files.deleteIfExists(file);
		} catch (Exception e) {
			VoidMod.LOGGER.error("Failed deleting custom blueprint {}", id, e);
		}
		rebuildCombinedCatalogInternal();
		return true;
	}

	public static synchronized String exportCustomBlueprintsJson() {
		ensureLoaded();
		JsonObject root = new JsonObject();
		JsonArray arr = new JsonArray();
		for (CustomBlueprintData d : customBlueprints.values()) {
			arr.add(GSON.toJsonTree(d));
		}
		root.add("blueprints", arr);
		return GSON.toJson(root);
	}

	public static synchronized void applySyncedCustomBlueprintsJson(String json) {
		ensureLoaded();
		if (json == null || json.isBlank()) return;
		try {
			JsonObject root = GSON.fromJson(json, JsonObject.class);
			if (root == null || !root.has("blueprints") || !root.get("blueprints").isJsonArray()) {
				return;
			}
			// Reload local disk blueprints first so client keeps its cross-world library, then overlay server ones
			customBlueprints.clear();
			loadLocalCustomBlueprintsInternal();
			for (JsonElement el : root.getAsJsonArray("blueprints")) {
				CustomBlueprintData d = GSON.fromJson(el, CustomBlueprintData.class);
				if (isValidCustomData(d)) {
					customBlueprints.put(d.id, d);
				}
			}
			rebuildCombinedCatalogInternal();
		} catch (Exception e) {
			VoidMod.LOGGER.error("Failed applying synced custom blueprints", e);
		}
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
