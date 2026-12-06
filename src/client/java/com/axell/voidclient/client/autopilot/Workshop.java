package com.axell.voidclient.client.autopilot;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.CraftingScreen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.component.DataComponents;
import net.minecraft.tags.ItemTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.ClickType;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import com.axell.voidclient.client.ClientStateSnapshot;

/**
 * The Auto Pilot's crafting brain. Decides what it needs (a new / better pickaxe, iron ingots,
 * torches) and then does it the way a player would: opens the inventory or places a crafting
 * table / furnace, moves items with the visible {@link BotCursor}, takes the result, and finally
 * mines its stations back up.
 *
 * <p>The planner is re-run after every finished step, so the bot always reacts to what is really
 * in its inventory (and recovers cleanly after being interrupted by a mob).
 */
final class Workshop {
	enum Result { RUNNING, DONE, FAILED }

	private enum Ing { LOG, PLANK, STICK, COAL, STONE, IRON, DIAMOND, RAW_IRON }

	private enum Recipe {
		PLANKS("planks", false, new int[]{1}, ings(Ing.LOG)),
		STICKS("sticks", false, new int[]{1, 3}, ings(Ing.PLANK, Ing.PLANK)),
		TABLE("crafting table", false, new int[]{1, 2, 3, 4}, ings(Ing.PLANK, Ing.PLANK, Ing.PLANK, Ing.PLANK)),
		TORCH("torches", false, new int[]{1, 3}, ings(Ing.COAL, Ing.STICK)),
		PICK_WOOD("wooden pickaxe", true, new int[]{1, 2, 3, 5, 8}, ings(Ing.PLANK, Ing.PLANK, Ing.PLANK, Ing.STICK, Ing.STICK)),
		PICK_STONE("stone pickaxe", true, new int[]{1, 2, 3, 5, 8}, ings(Ing.STONE, Ing.STONE, Ing.STONE, Ing.STICK, Ing.STICK)),
		PICK_IRON("iron pickaxe", true, new int[]{1, 2, 3, 5, 8}, ings(Ing.IRON, Ing.IRON, Ing.IRON, Ing.STICK, Ing.STICK)),
		PICK_DIAMOND("diamond pickaxe", true, new int[]{1, 2, 3, 5, 8}, ings(Ing.DIAMOND, Ing.DIAMOND, Ing.DIAMOND, Ing.STICK, Ing.STICK)),
		FURNACE("furnace", true, new int[]{1, 2, 3, 4, 6, 7, 8, 9},
				ings(Ing.STONE, Ing.STONE, Ing.STONE, Ing.STONE, Ing.STONE, Ing.STONE, Ing.STONE, Ing.STONE)),
		SHIELD("shield", true, new int[]{1, 2, 3, 4, 5, 6, 8},
				ings(Ing.PLANK, Ing.IRON, Ing.PLANK, Ing.PLANK, Ing.PLANK, Ing.PLANK, Ing.PLANK)),
		CHESTPLATE("iron chestplate", true, new int[]{1, 3, 4, 5, 6, 7, 8, 9},
				ings(Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON)),
		LEGGINGS("iron leggings", true, new int[]{1, 2, 3, 4, 6, 7, 9},
				ings(Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON)),
		HELMET("iron helmet", true, new int[]{1, 2, 3, 4, 6}, ings(Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON)),
		BOOTS("iron boots", true, new int[]{1, 3, 4, 6}, ings(Ing.IRON, Ing.IRON, Ing.IRON, Ing.IRON));

		final String label;
		final boolean needsTable;
		/** Grid slot ids: 2x2 inventory grid = 1..4, crafting table grid = 1..9 (row-major). */
		final int[] cells;
		final Ing[] ings;

		Recipe(String label, boolean needsTable, int[] cells, Ing[] ings) {
			this.label = label;
			this.needsTable = needsTable;
			this.cells = cells;
			this.ings = ings;
		}

		private static Ing[] ings(Ing... v) {
			return v;
		}
	}

	private enum Kind { CRAFT, PLACE_TABLE, PLACE_FURNACE, SMELT, PICKUP, FAIL }

	private record Step(Kind kind, Recipe recipe, int amount, BlockPos pos, String note) {
		static Step craft(Recipe r, int times) {
			return new Step(Kind.CRAFT, r, Math.max(1, times), null, null);
		}

		static Step of(Kind k, BlockPos pos, int amount) {
			return new Step(k, null, amount, pos, null);
		}

		static Step fail(String why) {
			return new Step(Kind.FAIL, null, 0, null, why);
		}
	}

	private static final int RUN = 0, OK = 1, ABORT = 2, BAD = 3;

	// ---- persistent between sessions of work (survives combat interruptions)
	private final List<BlockPos> placed = new ArrayList<>();
	private BlockPos furnacePos;
	private boolean smeltPending;
	private int smeltTarget;

	// ---- current work session
	private Step step;
	private int stepTicks;
	private int sub;
	private int timer;
	private int tries;
	private int aborts;
	private int stepsTaken;
	private int totalTicks;
	private BlockPos placeSpot, placeSupport;
	private int collectStart;
	private String status = "";
	private String failReason = "";

	// =================================================================== lifecycle

	void reset() {
		placed.clear();
		furnacePos = null;
		smeltPending = false;
		interrupt();
	}

	/** Start a fresh work session (stations / pending smelting are kept). */
	void begin() {
		step = null;
		aborts = 0;
		stepsTaken = 0;
		totalTicks = 0;
		status = "Crafting";
		failReason = "";
	}

	/** Abort the current step (combat, menu opened...). The plan is rebuilt next time. */
	void interrupt() {
		step = null;
		invKeyWait = 0;
		BotCursor.clearQueue();
	}

	String status() {
		return status;
	}

	String failReason() {
		return failReason;
	}

	/** Dry-run of the planner: is there anything worth crafting right now? */
	boolean wantsWork(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		Step next = plan(client, p, s);
		if (next == null) return false;
		if (next.kind() == Kind.FAIL) {
			failReason = next.note();
			return false;
		}
		return true;
	}

	// =================================================================== ingredient knowledge

	private static boolean matches(Ing ing, ItemStack st) {
		if (st.isEmpty() || st.has(DataComponents.CUSTOM_NAME)) return false; // never burn named items
		return switch (ing) {
			case LOG -> st.is(ItemTags.LOGS);
			case PLANK -> st.is(ItemTags.PLANKS);
			case STICK -> st.is(Items.STICK);
			case COAL -> st.is(Items.COAL) || st.is(Items.CHARCOAL);
			case STONE -> st.is(Items.COBBLESTONE) || st.is(Items.COBBLED_DEEPSLATE) || st.is(Items.BLACKSTONE);
			case IRON -> st.is(Items.IRON_INGOT);
			case DIAMOND -> st.is(Items.DIAMOND);
			case RAW_IRON -> st.is(Items.RAW_IRON);
		};
	}

	private static int count(Inventory inv, Ing ing) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (matches(ing, st)) n += st.getCount();
		}
		return n;
	}

	private static int countItem(Inventory inv, Item item) {
		int n = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (st.is(item)) n += st.getCount();
		}
		return n;
	}

	private static int find(Inventory inv, Item item) {
		for (int i = 0; i < 36; i++) {
			if (inv.getItem(i).is(item)) return i;
		}
		return -1;
	}

	static int tierOf(ItemStack st) {
		if (st.isEmpty() || !st.is(ItemTags.PICKAXES)) return 0;
		Item i = st.getItem();
		if (i == Items.NETHERITE_PICKAXE) return 5;
		if (i == Items.DIAMOND_PICKAXE) return 4;
		if (i == Items.IRON_PICKAXE) return 3;
		if (i == Items.WOODEN_PICKAXE || i == Items.GOLDEN_PICKAXE) return 1;
		return 2; // stone, copper, modded
	}

	/** Best tier among pickaxes that still have durability left (0 = none usable). */
	static int currentTier(Inventory inv) {
		int best = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (!InventoryBrain.isNearlyBroken(st)) best = Math.max(best, tierOf(st));
		}
		return best;
	}

	/**
	 * Items the bot keeps for crafting instead of trashing / stashing them: one stack of cobble,
	 * one of coal, iron while it has no iron pickaxe, and diamonds while it has no diamond pickaxe.
	 */
	static boolean isReserved(Inventory inv, int idx, boolean craftOn) {
		if (!craftOn) return false;
		ItemStack st = inv.getItem(idx);
		if (st.isEmpty()) return false;
		if (matches(Ing.STONE, st)) return idx == largest(inv, Ing.STONE);
		if (matches(Ing.COAL, st)) return idx == largest(inv, Ing.COAL);
		int tier = currentTier(inv);
		if ((tier < 3 || nextGear(inv) != null) && (st.is(Items.RAW_IRON) || st.is(Items.IRON_INGOT))) {
			return idx == find(inv, st.getItem()); // iron for the pickaxe, then shield & armour
		}
		if (tier < 4 && st.is(Items.DIAMOND)) return idx == find(inv, Items.DIAMOND);
		return false;
	}

	private static int largest(Inventory inv, Ing ing) {
		int best = -1, bestCount = 0;
		for (int i = 0; i < 36; i++) {
			ItemStack st = inv.getItem(i);
			if (matches(ing, st) && st.getCount() > bestCount) {
				bestCount = st.getCount();
				best = i;
			}
		}
		return best;
	}

	// =================================================================== protection gear

	/**
	 * Next piece of protection worth crafting: a shield first (blocks arrows, creeper blasts and
	 * melee hits), then iron armour, biggest protection first. Pieces that are already worn or
	 * carried at iron tier or better are skipped.
	 */
	static Recipe nextGear(Inventory inv) {
		boolean shield = inv.player.getOffhandItem().is(Items.SHIELD) || InventoryBrain.findShield(inv) >= 0;
		if (!shield) return Recipe.SHIELD;
		Recipe[] bySlot = {Recipe.HELMET, Recipe.CHESTPLATE, Recipe.LEGGINGS, Recipe.BOOTS};
		int[] order = {1, 2, 0, 3}; // chest, legs, head, feet
		for (int slot : order) {
			int have = InventoryBrain.armorRank(inv.player.getItemBySlot(InventoryBrain.equipmentSlot(slot)));
			for (int i = 0; i < 36 && have < 4; i++) {
				ItemStack st = inv.getItem(i);
				if (InventoryBrain.armorSlot(st) == slot) have = Math.max(have, InventoryBrain.armorRank(st));
			}
			if (have < 4) return bySlot[slot];
		}
		return null;
	}

	private static int ironCost(Recipe r) {
		int n = 0;
		for (Ing i : r.ings) if (i == Ing.IRON) n++;
		return n;
	}

	// =================================================================== stations

	private BlockPos findTable(ClientLevel w, LocalPlayer p) {
		Vec3 eye = p.getEyePosition();
		BlockPos f = p.blockPosition();
		BlockPos best = null;
		double bestD = 6.5 * 6.5;
		for (int dx = -5; dx <= 5; dx++) {
			for (int dy = -2; dy <= 3; dy++) {
				for (int dz = -5; dz <= 5; dz++) {
					BlockPos pos = f.offset(dx, dy, dz);
					if (!w.getBlockState(pos).is(Blocks.CRAFTING_TABLE)) continue;
					double d = eye.distanceToSqr(Vec3.atCenterOf(pos));
					if (d < bestD) {
						bestD = d;
						best = pos;
					}
				}
			}
		}
		return best;
	}

	/** Only furnaces the bot placed itself (never touch someone's base furnace). */
	private BlockPos ownFurnace(ClientLevel w, LocalPlayer p) {
		if (furnacePos == null) return null;
		if (!w.getBlockState(furnacePos).is(Blocks.FURNACE)) {
			furnacePos = null;
			return null;
		}
		return p.getEyePosition().distanceToSqr(Vec3.atCenterOf(furnacePos)) <= 8.0 * 8.0 ? furnacePos : null;
	}

	private void pruneStations(ClientLevel w, LocalPlayer p) {
		Iterator<BlockPos> it = placed.iterator();
		while (it.hasNext()) {
			BlockPos pos = it.next();
			BlockState st = w.getBlockState(pos);
			boolean station = st.is(Blocks.CRAFTING_TABLE) || st.is(Blocks.FURNACE);
			if (!station || p.blockPosition().distSqr(pos) > 24 * 24) it.remove();
		}
	}

	// =================================================================== planner

	private Step plan(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		ClientLevel w = client.level;
		Inventory inv = p.getInventory();
		pruneStations(w, p);

		// 0. collect iron that is already cooking
		if (smeltPending) {
			BlockPos f = ownFurnace(w, p);
			if (f != null) return Step.of(Kind.SMELT, f, smeltTarget);
			smeltPending = false;
		}

		int logs = count(inv, Ing.LOG), planks = count(inv, Ing.PLANK), sticks = count(inv, Ing.STICK);
		int stone = count(inv, Ing.STONE), coal = count(inv, Ing.COAL);
		int iron = count(inv, Ing.IRON), raw = count(inv, Ing.RAW_IRON), dia = count(inv, Ing.DIAMOND);
		int tableItems = countItem(inv, Items.CRAFTING_TABLE), furnaceItems = countItem(inv, Items.FURNACE);
		int torches = countItem(inv, Items.TORCH) + countItem(inv, Items.SOUL_TORCH);
		BlockPos table = findTable(w, p);
		BlockPos furnace = ownFurnace(w, p);
		int cur = currentTier(inv);

		int wood = planks + logs * 4;
		boolean haveTable = table != null || tableItems > 0;
		int stickPlanks = sticks >= 2 ? 0 : 2;
		int tablePlanks = haveTable ? 0 : 4;
		int baseWood = stickPlanks + tablePlanks;

		// ---- which pickaxe can we make that beats what we hold?
		int goal = 0;
		String blocker = "";
		if (cur < 4 && dia >= 3) {
			if (wood >= baseWood) goal = 4;
			else blocker = "need wood";
		}
		if (goal == 0 && cur < 3) {
			int need = Math.max(0, 3 - iron);
			boolean furnaceOk = furnace != null || furnaceItems > 0 || stone >= 8;
			int fuelPlanks = (need > 0 && coal == 0) ? (int) Math.ceil(need / 1.5) : 0;
			if (iron + raw >= 3 && (need == 0 || furnaceOk) && wood >= baseWood + fuelPlanks) goal = 3;
		}
		if (goal == 0 && cur < 2 && stone >= 3) {
			if (wood >= baseWood) goal = 2;
			else blocker = "need wood";
		}
		if (goal == 0 && cur < 1) {
			if (wood >= baseWood + 3) goal = 1;
			else if (blocker.isEmpty()) blocker = "need wood";
		}

		if (goal > 0) {
			if (goal == 3 && iron < 3) {
				if (furnace == null) {
					if (furnaceItems > 0) return Step.of(Kind.PLACE_FURNACE, null, 0);
					if (table == null) return tableStep(tableItems, planks, logs);
					return Step.craft(Recipe.FURNACE, 1);
				}
				return Step.of(Kind.SMELT, furnace, 3 - iron);
			}
			if (sticks < 2) {
				if (planks >= 2) return Step.craft(Recipe.STICKS, 1);
				if (logs > 0) return Step.craft(Recipe.PLANKS, 1);
				return Step.fail("need wood");
			}
			if (goal == 1 && planks < 3) {
				return logs > 0 ? Step.craft(Recipe.PLANKS, 1) : Step.fail("need wood");
			}
			if (table == null) return tableStep(tableItems, planks, logs);
			return Step.craft(switch (goal) {
				case 4 -> Recipe.PICK_DIAMOND;
				case 3 -> Recipe.PICK_IRON;
				case 2 -> Recipe.PICK_STONE;
				default -> Recipe.PICK_WOOD;
			}, 1);
		}
		if (cur == 0) {
			return Step.fail(blocker.isEmpty() ? "need wood + cobble" : blocker);
		}

		// ---- torches (keeps a wood reserve for the next pickaxe)
		int freeCoal = coal - (cur < 3 ? 1 : 0);
		if (s.apTorch && torches < 8 && freeCoal > 0) {
			int spareSticks = sticks - 2;
			if (spareSticks >= 1) return Step.craft(Recipe.TORCH, Math.min(Math.min(freeCoal, spareSticks), 4));
			if (wood >= 2 + baseWood + 2) {
				if (planks >= 2) return Step.craft(Recipe.STICKS, 1);
				if (logs > 0) return Step.craft(Recipe.PLANKS, 1);
			}
		}

		// ---- protection: shield, then iron armour (only after the iron pickaxe, never blocking it)
		Recipe gear = cur >= 3 ? nextGear(inv) : null;
		if (gear != null) {
			int needIron = ironCost(gear);
			int needPlanks = gear == Recipe.SHIELD ? 6 : 0;
			int tableWood = haveTable ? 0 : 4;
			int smelt = Math.max(0, needIron - iron);
			int batch = Math.min(8, smelt);
			boolean furnaceOk = furnace != null || furnaceItems > 0 || stone >= 8;
			int fuelWood = (batch > 0 && coal == 0) ? (int) Math.ceil(batch / 1.5) : 0;
			boolean feasible = iron + raw >= needIron && wood >= needPlanks + tableWood + fuelWood
					&& (smelt == 0 || furnaceOk);
			if (feasible) {
				if (smelt > 0) {
					if (furnace == null) {
						if (furnaceItems > 0) return Step.of(Kind.PLACE_FURNACE, null, 0);
						if (table == null) return tableStep(tableItems, planks, logs);
						return Step.craft(Recipe.FURNACE, 1);
					}
					return Step.of(Kind.SMELT, furnace, batch);
				}
				if (planks < needPlanks) {
					if (logs > 0) return Step.craft(Recipe.PLANKS, 1);
				} else {
					if (table == null) return tableStep(tableItems, planks, logs);
					return Step.craft(gear, 1);
				}
			}
		}

		// ---- tidy up: take our crafting table / furnace back
		for (BlockPos pos : placed) {
			BlockState st = w.getBlockState(pos);
			if (st.is(Blocks.FURNACE) && !InventoryBrain.canHarvest(inv, st)) continue;
			return Step.of(Kind.PICKUP, pos, 0);
		}
		return null;
	}

	private static Step tableStep(int tableItems, int planks, int logs) {
		if (tableItems > 0) return Step.of(Kind.PLACE_TABLE, null, 0);
		if (planks >= 4) return Step.craft(Recipe.TABLE, 1);
		if (logs > 0) return Step.craft(Recipe.PLANKS, 1);
		return Step.fail("need wood");
	}

	// =================================================================== executor

	Result tick(Minecraft client, LocalPlayer p, ClientStateSnapshot s) {
		if (++totalTicks > 20 * 180) return fail("crafting timed out");
		if (step == null) {
			Step next = plan(client, p, s);
			if (next == null) {
				status = "Crafting done";
				return Result.DONE;
			}
			if (next.kind() == Kind.FAIL) return fail(next.note());
			if (++stepsTaken > 30) return fail("crafting loop");
			step = next;
			stepTicks = 0;
			sub = 0;
			timer = 0;
			tries = 0;
			invKeyWait = 0;
		}
		stepTicks++;
		int r = switch (step.kind()) {
			case CRAFT -> doCraft(client, p, step.recipe(), step.amount());
			case PLACE_TABLE -> doPlace(client, p, Items.CRAFTING_TABLE, Blocks.CRAFTING_TABLE);
			case PLACE_FURNACE -> doPlace(client, p, Items.FURNACE, Blocks.FURNACE);
			case SMELT -> doSmelt(client, p, step.pos(), step.amount());
			case PICKUP -> doPickup(client, p, step.pos());
			case FAIL -> BAD;
		};
		switch (r) {
			case OK -> step = null;
			case ABORT -> {
				AutoPilotController.closeBotScreen(client);
				step = null;
				if (++aborts > 4) return fail("interrupted");
			}
			case BAD -> {
				AutoPilotController.closeBotScreen(client);
				step = null;
				return Result.FAILED;
			}
			default -> {
			}
		}
		return Result.RUNNING;
	}

	private Result fail(String why) {
		failReason = why;
		status = "Can't craft · " + why;
		step = null;
		BotCursor.clearQueue();
		return Result.FAILED;
	}

	private int bad(String why) {
		failReason = why;
		return BAD;
	}

	// ------------------------------------------------------------------ crafting

	private int invKeyWait;

	private int doCraft(Minecraft client, LocalPlayer p, Recipe recipe, int times) {
		status = "Crafting " + recipe.label;
		switch (sub) {
			case 0 -> {
				if (recipe.needsTable) {
					BlockPos table = findTable(client.level, p);
					if (table == null) return ABORT;
					int o = openStation(client, p, table, CraftingScreen.class);
					if (o != OK) return o;
				} else if (!(AutoPilotController.botScreen() instanceof InventoryScreen && screenStillOurs(client))) {
					// press E like a player and wait for the inventory to open
					if (invKeyWait <= 0) {
						if (client.screen != null) return ABORT;
						Hands.tapInventory(client);
						AutoPilotController.expectScreen(InventoryScreen.class, 20);
						invKeyWait = 24;
						return RUN;
					}
					if (--invKeyWait <= 0) return bad("couldn't open inventory");
					return RUN;
				}
				invKeyWait = 0;
				sub = 1;
				timer = 8;
			}
			case 1 -> {
				if (!screenStillOurs(client)) return ABORT;
				if (--timer > 0) return RUN;
				AbstractContainerMenu handler = p.containerMenu;
				if (!queueRecipe(handler, p.getInventory(), recipe, times)) {
					return bad("missing items for " + recipe.label);
				}
				BotCursor.click(0, 0, ClickType.QUICK_MOVE); // shift-click the result
				sub = 2;
			}
			case 2 -> {
				if (!screenStillOurs(client)) return ABORT;
				if (!BotCursor.idle()) return RUN;
				BotCursor.queueCursorCleanup(p.containerMenu, p.getInventory());
				sub = 3;
				timer = 7;
			}
			default -> {
				if (!screenStillOurs(client)) return OK;
				if (!BotCursor.idle() || --timer > 0) return RUN;
				AutoPilotController.closeBotScreen(client);
				return OK;
			}
		}
		return RUN;
	}

	/**
	 * Queues the clicks a player makes to lay out a recipe: pick up a stack, right-click one item
	 * into each cell that needs it, put the rest back.
	 */
	private static boolean queueRecipe(AbstractContainerMenu handler, Inventory inv, Recipe recipe, int times) {
		Map<Ing, List<Integer>> byIng = new LinkedHashMap<>();
		for (int i = 0; i < recipe.cells.length; i++) {
			byIng.computeIfAbsent(recipe.ings[i], k -> new ArrayList<>()).add(recipe.cells[i]);
		}
		// pick sources once per ingredient, preferring the main inventory over the hotbar
		int[] order = new int[36];
		for (int i = 0; i < 27; i++) order[i] = 9 + i;
		for (int i = 0; i < 9; i++) order[27 + i] = i;

		for (Map.Entry<Ing, List<Integer>> e : byIng.entrySet()) {
			List<Integer> cells = e.getValue();
			int[] filled = new int[cells.size()];
			Item[] cellItem = new Item[cells.size()];
			for (int invIdx : order) {
				ItemStack st = inv.getItem(invIdx);
				if (!matches(e.getKey(), st)) continue;
				int src = BotCursor.slotOf(handler, inv, invIdx);
				if (src < 0) continue;
				int avail = st.getCount();
				Item item = st.getItem();
				boolean picked = false;
				for (int c = 0; c < cells.size() && avail > 0; c++) {
					while (filled[c] < times && avail > 0 && (cellItem[c] == null || cellItem[c] == item)) {
						if (!picked) {
							BotCursor.click(src, 0, ClickType.PICKUP);
							picked = true;
						}
						BotCursor.click(cells.get(c), 1, ClickType.PICKUP);
						filled[c]++;
						avail--;
						cellItem[c] = item;
					}
				}
				if (picked && avail > 0) BotCursor.click(src, 0, ClickType.PICKUP);
				boolean done = true;
				for (int f : filled) done &= f >= times;
				if (done) break;
			}
			for (int f : filled) {
				if (f < 1) {
					BotCursor.clearQueue();
					return false;
				}
			}
		}
		return true;
	}

	private static boolean screenStillOurs(Minecraft client) {
		return AutoPilotController.botScreen() != null && client.screen == AutoPilotController.botScreen();
	}

	// ------------------------------------------------------------------ stations: open / place / pick up

	/** Walk into reach, look at the block and right-click it; OK once its menu is open and ours. */
	private int openStation(Minecraft client, LocalPlayer p, BlockPos pos, Class<?> screenClass) {
		if (timer <= 0) {
			int a = approach(client, p, pos);
			if (a != OK) return a;
			Vec3 eye = p.getEyePosition();
			Vec3 c = Vec3.atCenterOf(pos);
			Direction face = Direction.getApproximateNearest(eye.x - c.x, eye.y - c.y, eye.z - c.z);
			Vec3 hit = c.add(face.getStepX() * 0.5, face.getStepY() * 0.5, face.getStepZ() * 0.5);
			Motor motor = AutoPilotController.motor();
			motor.lookAt(p, hit, 14.0F);
			boolean onIt = motor.aimError(p) < 5.0F && Hands.lookingAt(p, pos, null);
			if (!onIt && stepTicks < 40) return RUN;
			if (onIt) Hands.tapUse(client); // right click the table / furnace
			AutoPilotController.expectScreen(screenClass, 40);
			timer = 40;
			return RUN;
		}
		if (screenClass.isInstance(AutoPilotController.botScreen()) && screenStillOurs(client)) {
			timer = 0;
			return OK;
		}
		if (--timer <= 0) {
			if (++tries > 2) return bad("couldn't open station");
		}
		return RUN;
	}

	/** OK when the block is within reach; otherwise walks toward it (safely) for a while. */
	private int approach(Minecraft client, LocalPlayer p, BlockPos pos) {
		Vec3 c = Vec3.atCenterOf(pos);
		if (p.getEyePosition().distanceToSqr(c) <= 4.0 * 4.0) return OK;
		if (stepTicks > 140) return ABORT;
		Motor motor = AutoPilotController.motor();
		double dx = c.x - p.getX(), dz = c.z - p.getZ();
		motor.look(Motor.yawTo(dx, dz), 20.0F, 18.0F);
		if (motor.yawError(p) < 50.0F) CombatBrain.safeMove(AutoPilotController.model(), motor, p, dx, dz);
		if (p.horizontalCollision && p.onGround()) motor.jump = true;
		status = "Walking to station";
		return RUN;
	}

	private int doPlace(Minecraft client, LocalPlayer p, Item item, Block block) {
		String name = block == Blocks.FURNACE ? "furnace" : "crafting table";
		status = "Placing " + name;
		Inventory inv = p.getInventory();
		switch (sub) {
			case 0 -> {
				int idx = find(inv, item);
				if (idx < 0) return ABORT;
				if (!findPlaceSpot(client.level, p)) return bad("no room for a " + name);
				InventoryBrain.selectSlot(client, idx, InventoryBrain.spareHotbarSlot(inv, -1));
				sub = 1;
				stepTicks = 0;
			}
			case 1 -> {
				Vec3 hit = new Vec3(placeSupport.getX() + 0.5, placeSupport.getY() + 1.0, placeSupport.getZ() + 0.5);
				Motor motor = AutoPilotController.motor();
				motor.lookAt(p, hit, 14.0F);
				boolean onIt = motor.aimError(p) < 5.0F && Hands.lookingAt(p, placeSupport, Direction.UP);
				if ((!onIt && stepTicks < 30) || stepTicks < 5) return RUN;
				if (!p.getMainHandItem().is(item)) {
					return ++tries > 2 ? bad("can't hold " + name) : resetSub();
				}
				if (onIt) Hands.tapUse(client); // right click the floor to place it
				sub = 2;
				timer = 6;
			}
			default -> {
				if (--timer > 0) return RUN;
				if (client.level.getBlockState(placeSpot).is(block)) {
					placed.add(placeSpot);
					if (block == Blocks.FURNACE) furnacePos = placeSpot;
					return OK;
				}
				return ++tries > 2 ? bad("couldn't place " + name) : resetSub();
			}
		}
		return RUN;
	}

	private int resetSub() {
		sub = 0;
		stepTicks = 0;
		return RUN;
	}

	/** Picks a free cell next to the player (floor level, or on top of a wall block at chest height). */
	private boolean findPlaceSpot(ClientLevel w, LocalPlayer p) {
		BlockPos f = BlockPos.containing(p.getX(), p.getY() + 0.25, p.getZ());
		Vec3 eye = p.getEyePosition();
		AABB body = p.getBoundingBox();
		float yaw = p.getYRot();
		int[][] offs = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}, {1, 1}, {1, -1}, {-1, 1}, {-1, -1}};
		BlockPos bestSpot = null, bestSup = null;
		double bestScore = Double.MAX_VALUE;
		for (int[] o : offs) {
			for (int lift = 0; lift <= 1; lift++) {
				BlockPos spot = f.offset(o[0], lift, o[1]);
				BlockPos sup = spot.below();
				BlockState ss = w.getBlockState(spot);
				BlockState su = w.getBlockState(sup);
				if (!ss.canBeReplaced() || !ss.getFluidState().isEmpty()) continue;
				if (!su.isFaceSturdy(w, sup, Direction.UP) || su.hasBlockEntity() || su.is(Blocks.CRAFTING_TABLE)) continue;
				if (body.intersects(new AABB(spot))) continue;
				if (eye.distanceToSqr(Vec3.atCenterOf(spot)) > 4.0 * 4.0) continue;
				boolean lavaNear = false;
				for (Direction d : Direction.values()) lavaNear |= WorldModel.isLavaLike(w.getBlockState(spot.relative(d)));
				if (lavaNear) continue;
				// prefer the side / behind so the tunnel ahead stays clear
				float toYaw = Motor.yawTo(o[0], o[1]);
				float diff = Math.abs(Mth.wrapDegrees(toYaw - yaw));
				double score = (180.0 - diff) + lift * 40.0 + (o[0] != 0 && o[1] != 0 ? 15.0 : 0.0);
				if (score < bestScore) {
					bestScore = score;
					bestSpot = spot;
					bestSup = sup;
				}
			}
		}
		placeSpot = bestSpot;
		placeSupport = bestSup;
		return bestSpot != null;
	}

	private int doPickup(Minecraft client, LocalPlayer p, BlockPos pos) {
		BlockState st = client.level.getBlockState(pos);
		boolean furnace = st.is(Blocks.FURNACE) || (pos.equals(furnacePos));
		status = "Picking up " + (furnace ? "furnace" : "crafting table");
		if (sub == 0) {
			if (st.isAir() || !(st.is(Blocks.CRAFTING_TABLE) || st.is(Blocks.FURNACE))) {
				sub = 1;
				collectStart = stepTicks;
				return RUN;
			}
			int a = approach(client, p, pos);
			if (a == ABORT) {
				placed.remove(pos);
				return OK;
			}
			if (a != OK) return RUN;
			AutoPilotController.breakBlock(client, p, pos);
			if (stepTicks > 400) {
				placed.remove(pos);
				return OK;
			}
			return RUN;
		}
		// walk over the dropped block
		AABB box = new AABB(pos).inflate(4.0, 2.0, 4.0);
		ItemEntity nearest = null;
		double bestD = Double.MAX_VALUE;
		for (ItemEntity it : client.level.getEntitiesOfClass(ItemEntity.class, box, e -> e.isAlive())) {
			ItemStack drop = it.getItem();
			if (!drop.is(Items.CRAFTING_TABLE) && !drop.is(Items.FURNACE)) continue;
			double d = p.distanceToSqr(it);
			if (d < bestD) {
				bestD = d;
				nearest = it;
			}
		}
		if (nearest == null || stepTicks - collectStart > 80) {
			if (nearest == null && stepTicks - collectStart < 6) return RUN;
			placed.remove(pos);
			if (pos.equals(furnacePos)) furnacePos = null;
			return OK;
		}
		Motor motor = AutoPilotController.motor();
		double dx = nearest.getX() - p.getX(), dz = nearest.getZ() - p.getZ();
		if (dx * dx + dz * dz < 0.25) return RUN; // standing on it — no frantic spinning
		motor.look(Motor.yawTo(dx, dz), 30.0F, 18.0F);
		if (motor.yawError(p) < 50.0F) CombatBrain.safeMove(AutoPilotController.model(), motor, p, dx, dz);
		return RUN;
	}

	// ------------------------------------------------------------------ smelting

	private int doSmelt(Minecraft client, LocalPlayer p, BlockPos pos, int amount) {
		switch (sub) {
			case 0 -> {
				status = "Opening furnace";
				int o = openStation(client, p, pos, AbstractFurnaceScreen.class);
				if (o != OK) return o;
				sub = 1;
				timer = 8;
			}
			case 1 -> {
				if (!screenStillOurs(client)) return ABORT;
				if (--timer > 0) return RUN;
				if (!(p.containerMenu instanceof AbstractFurnaceMenu fh)) return ABORT;
				if (!smeltPending) {
					if (!queueSmelt(fh, p.getInventory(), amount)) return bad("no fuel to smelt iron");
				}
				sub = 2;
				stepTicks = 0;
			}
			case 2 -> {
				if (!screenStillOurs(client)) return ABORT;
				if (!BotCursor.idle()) return RUN;
				if (!(p.containerMenu instanceof AbstractFurnaceMenu fh)) return ABORT;
				ItemStack in = fh.getSlot(0).getItem();
				ItemStack fuel = fh.getSlot(1).getItem();
				int out = fh.getSlot(2).getItem().getCount();
				status = "Smelting iron " + Math.min(out, smeltTarget) + "/" + smeltTarget;
				if (stepTicks % 30 == 1) BotCursor.hoverSlot(stepTicks % 60 == 1 ? 2 : 0);
				boolean finished = out >= smeltTarget || (in.isEmpty() && out > 0);
				boolean stuck = stepTicks > 80 && !fh.isLit() && !in.isEmpty() && fuel.isEmpty();
				boolean tooLong = stepTicks > smeltTarget * 220 + 300;
				if (!finished && !stuck && !tooLong) return RUN;
				if (out > 0) BotCursor.click(2, 0, ClickType.QUICK_MOVE);
				if (!in.isEmpty()) BotCursor.click(0, 0, ClickType.QUICK_MOVE);
				if (!fuel.isEmpty()) BotCursor.click(1, 0, ClickType.QUICK_MOVE);
				smeltPending = false;
				sub = 3;
				timer = 7;
			}
			default -> {
				if (!screenStillOurs(client)) return OK;
				if (!BotCursor.idle()) return RUN;
				if (timer == 7) BotCursor.queueCursorCleanup(p.containerMenu, p.getInventory());
				if (--timer > 0) return RUN;
				AutoPilotController.closeBotScreen(client);
				return OK;
			}
		}
		return RUN;
	}

	/** Raw iron into the top slot, fuel into the bottom slot — one right-click per item. */
	private boolean queueSmelt(AbstractFurnaceMenu fh, Inventory inv, int amount) {
		ItemStack inSlot = fh.getSlot(0).getItem();
		if (!inSlot.isEmpty() && !inSlot.is(Items.RAW_IRON)) return false;
		int already = fh.getSlot(2).getItem().getCount();

		int put = placeInto(fh, inv, Ing.RAW_IRON, 0, amount);
		if (put <= 0) return false;
		if (fh.getSlot(1).getItem().isEmpty()) {
			int fuelNeed = (int) Math.ceil(put / 1.5);
			boolean fueled = count(inv, Ing.COAL) > 0
					? placeInto(fh, inv, Ing.COAL, 1, 1) > 0
					: count(inv, Ing.PLANK) >= fuelNeed
							? placeInto(fh, inv, Ing.PLANK, 1, fuelNeed) > 0
							: placeInto(fh, inv, Ing.LOG, 1, fuelNeed) > 0;
			if (!fueled) {
				BotCursor.clearQueue();
				return false;
			}
		}
		smeltPending = true;
		smeltTarget = already + put;
		return true;
	}

	/** Right-clicks up to {@code amount} items of {@code ing} into handler slot {@code target}. */
	private static int placeInto(AbstractContainerMenu handler, Inventory inv, Ing ing, int target, int amount) {
		int placedCount = 0;
		Item placedItem = null;
		for (int i = 0; i < 36 && placedCount < amount; i++) {
			ItemStack st = inv.getItem(i);
			if (!matches(ing, st) || (placedItem != null && st.getItem() != placedItem)) continue;
			int src = BotCursor.slotOf(handler, inv, i);
			if (src < 0) continue;
			int avail = st.getCount();
			BotCursor.click(src, 0, ClickType.PICKUP);
			while (avail > 0 && placedCount < amount) {
				BotCursor.click(target, 1, ClickType.PICKUP);
				avail--;
				placedCount++;
			}
			placedItem = st.getItem();
			if (avail > 0) BotCursor.click(src, 0, ClickType.PICKUP);
		}
		return placedCount;
	}
}
