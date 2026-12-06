package com.axell.voidclient.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.state.VoidStateManager;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.network.chat.Component;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.projectile.arrow.ThrownTrident;
import net.minecraft.world.item.AxeItem;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.HoeItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.MaceItem;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.item.ShovelItem;
import net.minecraft.world.item.TridentItem;
import net.minecraft.world.item.component.CustomData;
import net.minecraft.world.item.component.ItemAttributeModifiers;

public final class WeaponDamageFeature {
	public static final double MAX_CUSTOM_DAMAGE = 1_000_000.0;
	public static final double MIN_CUSTOM_SPEED = 0.1;
	public static final double MAX_CUSTOM_SPEED = 100.0;

	private static final String NBT_CUSTOM_ITEM = "hc_custom_weapon";
	private static final String NBT_CUSTOM_DMG = "hc_custom_dmg";
	private static final String NBT_CUSTOM_SPD = "hc_custom_spd";
	private static final String NBT_CATALOG_SYNCED = "hc_catalog_synced";
	private static final String NBT_CATALOG_DMG = "hc_catalog_dmg";
	private static final String NBT_CATALOG_SPD = "hc_catalog_spd";

	public record WeaponStats(double damage, double speed, boolean hasAttackAttribute) {
	}

	public record CatalogWeaponEntry(
			String id,
			String name,
			String category,
			double vanillaDamage,
			double vanillaSpeed,
			double activeDamage,
			double activeSpeed,
			boolean overridden
	) {
	}

	public record BagWeaponEntry(
			int slot,
			String tag,
			String itemId,
			String name,
			double vanillaDamage,
			double vanillaSpeed,
			double currentDamage,
			double currentSpeed,
			boolean customItem,
			boolean catalogOverridden
	) {
	}

	private WeaponDamageFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTickCount() % 20 == 0) {
				syncAllOnlineInventories(server);
			}
		});
	}

	public static double clampDamage(double val) {
		if (Double.isNaN(val) || Double.isInfinite(val)) return 1.0;
		return Math.max(0.0, Math.min(MAX_CUSTOM_DAMAGE, Math.round(val * 100.0) / 100.0));
	}

	public static double clampSpeed(double val) {
		if (Double.isNaN(val) || Double.isInfinite(val)) return 1.6;
		return Math.max(MIN_CUSTOM_SPEED, Math.min(MAX_CUSTOM_SPEED, Math.round(val * 100.0) / 100.0));
	}

	public static String classifyWeaponCategory(Item item) {
		ItemStack sample = item.getDefaultInstance();
		if (sample.is(ItemTags.SWORDS)) return "sword";
		if (item instanceof AxeItem || item instanceof MaceItem || sample.is(ItemTags.AXES)) return "axe_mace";
		if (item instanceof BowItem || item instanceof CrossbowItem || item instanceof ProjectileWeaponItem || item instanceof TridentItem) {
			return "ranged";
		}
		if (sample.is(ItemTags.PICKAXES) || sample.is(ItemTags.SHOVELS) || sample.is(ItemTags.HOES)
				|| item instanceof ShovelItem || item instanceof HoeItem) {
			return "tool";
		}
		WeaponStats proto = getPrototypeStats(item);
		if (proto.hasAttackAttribute() && proto.damage() > 1.0) {
			return "sword";
		}
		return "";
	}

	public static boolean isCatalogWeapon(Item item) {
		return !classifyWeaponCategory(item).isEmpty();
	}

	public static boolean isRangedOnlyItem(Item item) {
		return item instanceof BowItem || item instanceof CrossbowItem
				|| (item instanceof ProjectileWeaponItem && !(item instanceof TridentItem));
	}

	public static ItemAttributeModifiers getBasePrototypeModifiers(Item item) {
		return item.components().getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
	}

	public static WeaponStats getPrototypeStats(Item item) {
		if (item instanceof BowItem || item instanceof CrossbowItem) {
			return new WeaponStats(9.0, 4.0, false);
		}
		if (item instanceof ProjectileWeaponItem && !(item instanceof TridentItem)) {
			return new WeaponStats(8.0, 4.0, false);
		}
		double[] acc = new double[] { 1.0, 4.0, 0.0 };
		ItemAttributeModifiers comp = getBasePrototypeModifiers(item);
		comp.forEach(EquipmentSlot.MAINHAND, (attr, mod) -> {
			if (attr.equals(Attributes.ATTACK_DAMAGE)) {
				acc[0] += mod.amount();
				acc[2] = 1.0;
			} else if (attr.equals(Attributes.ATTACK_SPEED)) {
				acc[1] += mod.amount();
			}
		});
		double dmg = Math.max(0.0, Math.round(acc[0] * 100.0) / 100.0);
		double spd = Math.max(0.1, Math.round(acc[1] * 100.0) / 100.0);
		return new WeaponStats(dmg, spd, acc[2] > 0.5);
	}

	public static WeaponStats readCurrentStackStats(ItemStack stack, VoidStateManager.WorldData worldData) {
		if (stack.isEmpty()) {
			return new WeaponStats(1.0, 4.0, false);
		}
		Item item = stack.getItem();
		WeaponStats proto = getPrototypeStats(item);
		if (isCustomItemWeapon(stack)) {
			CompoundTag nbt = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
			double dmg = nbt.getDoubleOr(NBT_CUSTOM_DMG, proto.damage());
			double spd = nbt.getDoubleOr(NBT_CUSTOM_SPD, proto.speed());
			return new WeaponStats(clampDamage(dmg), clampSpeed(spd), true);
		}
		String id = BuiltInRegistries.ITEM.getKey(item).toString();
		if (worldData != null && worldData.weaponStudioEnabled) {
			Double catDmg = worldData.weaponDamageOverrides.get(id);
			Double catSpd = worldData.weaponSpeedOverrides.get(id);
			if (catDmg != null || catSpd != null) {
				double d = catDmg != null ? clampDamage(catDmg) : proto.damage();
				double s = catSpd != null ? clampSpeed(catSpd) : proto.speed();
				return new WeaponStats(d, s, true);
			}
		}
		if (isRangedOnlyItem(item)) {
			return proto;
		}
		double[] acc = new double[] { 1.0, 4.0, 0.0 };
		ItemAttributeModifiers comp = stack.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
		comp.forEach(EquipmentSlot.MAINHAND, (attr, mod) -> {
			if (attr.equals(Attributes.ATTACK_DAMAGE)) {
				acc[0] += mod.amount();
				acc[2] = 1.0;
			} else if (attr.equals(Attributes.ATTACK_SPEED)) {
				acc[1] += mod.amount();
			}
		});
		double dmg = Math.max(0.0, Math.round(acc[0] * 100.0) / 100.0);
		double spd = Math.max(0.1, Math.round(acc[1] * 100.0) / 100.0);
		return new WeaponStats(dmg, spd, acc[2] > 0.5);
	}

	public static boolean isCustomItemWeapon(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		CustomData custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		return !custom.isEmpty() && custom.copyTag().getBooleanOr(NBT_CUSTOM_ITEM, false);
	}

	private static boolean isCatalogSyncedStack(ItemStack stack) {
		if (stack == null || stack.isEmpty()) return false;
		CustomData custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		return !custom.isEmpty() && custom.copyTag().getBooleanOr(NBT_CATALOG_SYNCED, false);
	}

	private static void writeWeaponModifiers(ItemStack stack, double targetDamage, double targetSpeed) {
		ItemAttributeModifiers base = getBasePrototypeModifiers(stack.getItem());
		ItemAttributeModifiers updated = base
				.withModifierAdded(
						Attributes.ATTACK_DAMAGE,
						new AttributeModifier(
								Item.BASE_ATTACK_DAMAGE_ID,
								targetDamage - 1.0,
								AttributeModifier.Operation.ADD_VALUE
						),
						EquipmentSlotGroup.MAINHAND
				)
				.withModifierAdded(
						Attributes.ATTACK_SPEED,
						new AttributeModifier(
								Item.BASE_ATTACK_SPEED_ID,
								targetSpeed - 4.0,
								AttributeModifier.Operation.ADD_VALUE
						),
						EquipmentSlotGroup.MAINHAND
				);
		stack.set(DataComponents.ATTRIBUTE_MODIFIERS, updated);
	}

	public static boolean applyCustomStatsToSlot(ServerPlayer player, int slot, double rawDamage, double rawSpeed) {
		ItemStack stack = EnchantFeature.getStackAtSlot(player, slot);
		if (stack.isEmpty()) return false;

		double dmg = clampDamage(rawDamage);
		double spd = clampSpeed(rawSpeed);
		writeWeaponModifiers(stack, dmg, spd);

		CustomData.update(DataComponents.CUSTOM_DATA, stack, nbt -> {
			nbt.putBoolean(NBT_CUSTOM_ITEM, true);
			nbt.putDouble(NBT_CUSTOM_DMG, dmg);
			nbt.putDouble(NBT_CUSTOM_SPD, spd);
			nbt.remove(NBT_CATALOG_SYNCED);
			nbt.remove(NBT_CATALOG_DMG);
			nbt.remove(NBT_CATALOG_SPD);
		});

		player.getInventory().setChanged();
		McCompat.world(player).playSound(
				null, player.blockPosition(),
				SoundEvents.SMITHING_TABLE_USE, SoundSource.PLAYERS, 0.85F, 1.15F
		);
		return true;
	}

	public static boolean resetSlotWeaponToDefault(ServerPlayer player, int slot) {
		ItemStack stack = EnchantFeature.getStackAtSlot(player, slot);
		if (stack.isEmpty()) return false;

		stripWeaponTags(stack);
		stack.set(DataComponents.ATTRIBUTE_MODIFIERS, getBasePrototypeModifiers(stack.getItem()));

		MinecraftServer server = McCompat.server(player);
		if (server != null) {
			syncSingleStackWithCatalog(stack, VoidStateManager.get(server));
		}

		player.getInventory().setChanged();
		McCompat.world(player).playSound(
				null, player.blockPosition(),
				SoundEvents.GRINDSTONE_USE, SoundSource.PLAYERS, 0.8F, 1.1F
		);
		return true;
	}

	private static void stripWeaponTags(ItemStack stack) {
		CustomData comp = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		if (comp.isEmpty()) return;
		CompoundTag copy = comp.copyTag();
		copy.remove(NBT_CUSTOM_ITEM);
		copy.remove(NBT_CUSTOM_DMG);
		copy.remove(NBT_CUSTOM_SPD);
		copy.remove(NBT_CATALOG_SYNCED);
		copy.remove(NBT_CATALOG_DMG);
		copy.remove(NBT_CATALOG_SPD);
		if (copy.isEmpty()) {
			stack.remove(DataComponents.CUSTOM_DATA);
		} else {
			stack.set(DataComponents.CUSTOM_DATA, CustomData.of(copy));
		}
	}

	public static void setCatalogWeaponOverride(MinecraftServer server, String itemId, Double damageOverride, Double speedOverride) {
		if (server == null || itemId == null || itemId.isBlank()) return;
		Identifier parsed = Identifier.tryParse(itemId);
		if (parsed == null || !BuiltInRegistries.ITEM.containsKey(parsed)) return;

		Item item = BuiltInRegistries.ITEM.getValue(parsed);
		WeaponStats proto = getPrototypeStats(item);
		VoidStateManager.WorldData worldData = VoidStateManager.get(server);

		if (damageOverride != null) {
			double clamped = clampDamage(damageOverride);
			if (Math.abs(clamped - proto.damage()) < 1e-4) {
				worldData.weaponDamageOverrides.remove(parsed.toString());
			} else {
				worldData.weaponDamageOverrides.put(parsed.toString(), clamped);
			}
		}
		if (speedOverride != null) {
			double clampedSpd = clampSpeed(speedOverride);
			if (Math.abs(clampedSpd - proto.speed()) < 1e-4) {
				worldData.weaponSpeedOverrides.remove(parsed.toString());
			} else {
				worldData.weaponSpeedOverrides.put(parsed.toString(), clampedSpd);
			}
		}

		VoidStateManager.save(server);
		syncAllOnlineInventories(server);
	}

	public static void resetCatalogWeaponOverride(MinecraftServer server, String itemId) {
		if (server == null || itemId == null || itemId.isBlank()) return;
		VoidStateManager.WorldData worldData = VoidStateManager.get(server);
		worldData.weaponDamageOverrides.remove(itemId);
		worldData.weaponSpeedOverrides.remove(itemId);
		VoidStateManager.save(server);
		syncAllOnlineInventories(server);
	}

	public static int resetAllCatalogOverrides(MinecraftServer server) {
		if (server == null) return 0;
		VoidStateManager.WorldData worldData = VoidStateManager.get(server);
		int cleared = worldData.weaponDamageOverrides.size() + worldData.weaponSpeedOverrides.size();
		worldData.weaponDamageOverrides.clear();
		worldData.weaponSpeedOverrides.clear();
		worldData.globalWeaponMultiplier = 1.0;
		VoidStateManager.save(server);
		syncAllOnlineInventories(server);
		return cleared;
	}

	public static void syncAllOnlineInventories(MinecraftServer server) {
		if (server == null) return;
		VoidStateManager.WorldData worldData = VoidStateManager.get(server);
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			syncPlayerInventory(player, worldData);
		}
	}

	public static void syncPlayerInventory(ServerPlayer player, VoidStateManager.WorldData worldData) {
		if (player == null || worldData == null) return;
		Inventory inv = player.getInventory();
		boolean changed = false;
		for (ItemStack s : inv.getNonEquipmentItems()) {
			if (syncSingleStackWithCatalog(s, worldData)) changed = true;
		}
		ItemStack off = inv.getItem(Inventory.SLOT_OFFHAND);
		if (syncSingleStackWithCatalog(off, worldData)) {
			changed = true;
		}
		if (changed) {
			inv.setChanged();
		}
	}

	public static boolean syncSingleStackWithCatalog(ItemStack stack, VoidStateManager.WorldData worldData) {
		if (stack == null || stack.isEmpty()) {
			return false;
		}
		boolean hasAnyOverrides = worldData.weaponStudioEnabled
				&& (!worldData.weaponDamageOverrides.isEmpty() || !worldData.weaponSpeedOverrides.isEmpty());
		CustomData custom = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY);
		if (!hasAnyOverrides && custom.isEmpty()) {
			return false;
		}
		if (!custom.isEmpty() && custom.copyTag().getBooleanOr(NBT_CUSTOM_ITEM, false)) {
			return false;
		}
		Item item = stack.getItem();
		Double catDmg = null;
		Double catSpd = null;
		if (hasAnyOverrides) {
			String id = BuiltInRegistries.ITEM.getKey(item).toString();
			catDmg = worldData.weaponDamageOverrides.get(id);
			catSpd = worldData.weaponSpeedOverrides.get(id);
		}

		if (catDmg == null && catSpd == null) {
			if (!custom.isEmpty() && custom.copyTag().getBooleanOr(NBT_CATALOG_SYNCED, false)) {
				stripWeaponTags(stack);
				stack.set(DataComponents.ATTRIBUTE_MODIFIERS, getBasePrototypeModifiers(item));
				return true;
			}
			return false;
		}

		WeaponStats proto = getPrototypeStats(item);
		double targetDmg = catDmg != null ? clampDamage(catDmg) : proto.damage();
		double targetSpd = catSpd != null ? clampSpeed(catSpd) : proto.speed();

		if (isCatalogSyncedStack(stack)) {
			CompoundTag cur = stack.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
			double prevDmg = cur.getDoubleOr(NBT_CATALOG_DMG, 0.0);
			double prevSpd = cur.getDoubleOr(NBT_CATALOG_SPD, 0.0);
			if (Math.abs(prevDmg - targetDmg) < 1e-4 && Math.abs(prevSpd - targetSpd) < 1e-4) {
				return false;
			}
		}

		writeWeaponModifiers(stack, targetDmg, targetSpd);
		CustomData.update(DataComponents.CUSTOM_DATA, stack, nbt -> {
			nbt.putBoolean(NBT_CATALOG_SYNCED, true);
			nbt.putDouble(NBT_CATALOG_DMG, targetDmg);
			nbt.putDouble(NBT_CATALOG_SPD, targetSpd);
		});
		return true;
	}

	public static float modifyPlayerAttackDamage(ServerPlayer attacker, LivingEntity target, DamageSource source, float amount) {
		if (attacker == null || target == null || source == null || amount <= 0.0F) {
			return amount;
		}
		if (TimeStopFeature.isFlushingDeferredDamage()) {
			return amount;
		}
		MinecraftServer server = McCompat.server(attacker);
		if (server == null) return amount;

		VoidStateManager.WorldData worldData = VoidStateManager.get(server);
		boolean isDirectMelee = (source.getDirectEntity() == attacker);

		ItemStack weapon = source.getWeaponItem();
		if ((weapon == null || weapon.isEmpty()) && source.getDirectEntity() instanceof ThrownTrident trident) {
			weapon = trident.getPickupItemStackOrigin();
		}
		if ((weapon == null || weapon.isEmpty()) && isDirectMelee) {
			weapon = attacker.getMainHandItem();
		}

		float modified = amount;

		if (weapon != null && !weapon.isEmpty()) {
			Item item = weapon.getItem();
			String itemId = BuiltInRegistries.ITEM.getKey(item).toString();
			WeaponStats proto = getPrototypeStats(item);

			Double desiredDmg = null;
			if (isCustomItemWeapon(weapon)) {
				CompoundTag nbt = weapon.getOrDefault(DataComponents.CUSTOM_DATA, CustomData.EMPTY).copyTag();
				if (nbt.contains(NBT_CUSTOM_DMG)) {
					desiredDmg = clampDamage(nbt.getDoubleOr(NBT_CUSTOM_DMG, proto.damage()));
				}
			} else if (worldData.weaponStudioEnabled && worldData.weaponDamageOverrides.containsKey(itemId)) {
				desiredDmg = clampDamage(worldData.weaponDamageOverrides.get(itemId));
			}

			if (!isDirectMelee) {
				// Ranged / projectile hit (Arrow, Crossbow bolt/rocket, Thrown Trident)
				if (desiredDmg != null) {
					if (source.getDirectEntity() instanceof ThrownTrident || item instanceof TridentItem) {
						// Vanilla thrown trident base is 8.0F + Impaling bonus
						modified = Math.max(0.0F, desiredDmg.floatValue() + (modified - 8.0F));
					} else {
						double baseRef = Math.max(1.0, proto.damage());
						modified = (float) (modified * (desiredDmg / baseRef));
					}
				}
			} else {
				// Direct melee hit: if stack had not yet been synced to catalog override on this tick, sync & apply delta now
				if (!isCustomItemWeapon(weapon) && worldData.weaponStudioEnabled && desiredDmg != null && !isCatalogSyncedStack(weapon)) {
					syncSingleStackWithCatalog(weapon, worldData);
					modified = Math.max(0.0F, modified + (float) (desiredDmg - proto.damage()));
				}
			}
		}

		if (worldData.weaponStudioEnabled && Math.abs(worldData.globalWeaponMultiplier - 1.0) > 1e-4) {
			if (isDirectMelee || (weapon != null && !weapon.isEmpty())) {
				modified = (float) (modified * worldData.globalWeaponMultiplier);
			}
		}

		return Math.max(0.0F, modified);
	}

	/**
	 * Optimization: the weapon catalog is static (item registry never changes at runtime),
	 * but collectWeaponCatalog() previously re-iterated every item, re-read attribute
	 * components and re-sorted on EVERY Dashboard snapshot. The static base (id/name/
	 * category/vanilla stats, already sorted) is now built once; per-call work is only
	 * overlaying the live override maps.
	 */
	private static volatile List<CatalogWeaponEntry> cachedCatalogBase = null;

	public static List<CatalogWeaponEntry> collectWeaponCatalog(VoidStateManager.WorldData worldData) {
		List<CatalogWeaponEntry> base = cachedCatalogBase;
		if (base == null) {
			base = buildCatalogBase();
			cachedCatalogBase = base;
		}
		if (worldData == null
				|| (worldData.weaponDamageOverrides.isEmpty() && worldData.weaponSpeedOverrides.isEmpty())) {
			return base;
		}
		List<CatalogWeaponEntry> list = new ArrayList<>(base.size());
		for (CatalogWeaponEntry e : base) {
			Double ovDmg = worldData.weaponDamageOverrides.get(e.id());
			Double ovSpd = worldData.weaponSpeedOverrides.get(e.id());
			if (ovDmg == null && ovSpd == null) {
				list.add(e);
				continue;
			}
			list.add(new CatalogWeaponEntry(
					e.id(),
					e.name(),
					e.category(),
					e.vanillaDamage(),
					e.vanillaSpeed(),
					ovDmg != null ? clampDamage(ovDmg) : e.vanillaDamage(),
					ovSpd != null ? clampSpeed(ovSpd) : e.vanillaSpeed(),
					true
			));
		}
		return list;
	}

	private static List<CatalogWeaponEntry> buildCatalogBase() {
		List<CatalogWeaponEntry> list = new ArrayList<>();
		for (Item item : BuiltInRegistries.ITEM) {
			String cat = classifyWeaponCategory(item);
			if (cat.isEmpty()) continue;

			Identifier id = BuiltInRegistries.ITEM.getKey(item);
			String idStr = id.toString();
			WeaponStats proto = getPrototypeStats(item);

			list.add(new CatalogWeaponEntry(
					idStr,
					Component.translatable(item.getDescriptionId()).getString(),
					cat,
					proto.damage(),
					proto.speed(),
					proto.damage(),
					proto.speed(),
					false
			));
		}

		list.sort(Comparator
				.comparingInt((CatalogWeaponEntry e) -> categoryRank(e.category()))
				.thenComparingInt(e -> tierRank(e.id()))
				.thenComparing(e -> e.name().toLowerCase(Locale.ROOT)));
		return java.util.Collections.unmodifiableList(list);
	}

	private static int categoryRank(String cat) {
		return switch (cat) {
			case "sword" -> 0;
			case "axe_mace" -> 1;
			case "ranged" -> 2;
			case "tool" -> 3;
			default -> 4;
		};
	}

	private static int tierRank(String id) {
		String path = id.contains(":") ? id.substring(id.indexOf(':') + 1) : id;
		if (path.startsWith("wooden_")) return 0;
		if (path.startsWith("stone_")) return 1;
		if (path.startsWith("copper_")) return 2;
		if (path.startsWith("golden_")) return 3;
		if (path.startsWith("iron_")) return 4;
		if (path.startsWith("diamond_")) return 5;
		if (path.startsWith("netherite_")) return 6;
		if (path.equals("mace")) return 7;
		if (path.equals("trident")) return 8;
		if (path.equals("bow")) return 9;
		if (path.equals("crossbow")) return 10;
		return 20;
	}

	public static List<BagWeaponEntry> collectBagWeapons(ServerPlayer player) {
		Inventory inv = player.getInventory();
		MinecraftServer server = McCompat.server(player);
		VoidStateManager.WorldData worldData = server != null
				? VoidStateManager.get(server)
				: null;
		List<BagWeaponEntry> out = new ArrayList<>();

		int selected = McCompat.selectedSlot(inv);
		int[] ordered = new int[37];
		int idx = 0;
		ordered[idx++] = selected;
		ordered[idx++] = Inventory.SLOT_OFFHAND;
		for (int i = 0; i < 9; i++) {
			if (i != selected) ordered[idx++] = i;
		}
		for (int i = 9; i < 36; i++) {
			ordered[idx++] = i;
		}

		for (int slot : ordered) {
			ItemStack stack = EnchantFeature.getStackAtSlot(player, slot);
			if (stack.isEmpty()) continue;
			boolean isMainhand = (slot == selected);
			boolean isWeapon = isCatalogWeapon(stack.getItem()) || isCustomItemWeapon(stack);
			if (!isWeapon && !isMainhand) continue;

			Item item = stack.getItem();
			String itemId = BuiltInRegistries.ITEM.getKey(item).toString();
			WeaponStats proto = getPrototypeStats(item);
			WeaponStats cur = readCurrentStackStats(stack, worldData);
			boolean custom = isCustomItemWeapon(stack);
			boolean catOv = !custom && worldData != null && worldData.weaponStudioEnabled
					&& (worldData.weaponDamageOverrides.containsKey(itemId) || worldData.weaponSpeedOverrides.containsKey(itemId));

			out.add(new BagWeaponEntry(
					slot,
					EnchantFeature.shortSlotTag(inv, slot),
					itemId,
					stack.getHoverName().getString(),
					proto.damage(),
					proto.speed(),
					cur.damage(),
					cur.speed(),
					custom,
					catOv
			));
		}
		return out;
	}

	public static int resolveSelectedWeaponSlot(ServerPlayer player, int preferredSlot) {
		List<BagWeaponEntry> bag = collectBagWeapons(player);
		if (bag.isEmpty()) return -1;
		for (BagWeaponEntry b : bag) {
			if (b.slot() == preferredSlot) return preferredSlot;
		}
		return bag.get(0).slot();
	}
}
