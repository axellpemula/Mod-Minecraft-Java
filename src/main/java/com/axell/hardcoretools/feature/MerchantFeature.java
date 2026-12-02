package com.axell.hardcoretools.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import com.axell.hardcoretools.mixin.MerchantEntityAccessor;
import com.axell.hardcoretools.mixin.MerchantScreenHandlerAccessor;
import com.axell.hardcoretools.mixin.TradeOfferAccessor;
import com.axell.hardcoretools.mixin.VillagerEntityAccessor;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.component.DataComponentTypes;
import net.minecraft.component.type.ItemEnchantmentsComponent;
import net.minecraft.enchantment.Enchantment;
import net.minecraft.entity.Entity;
import net.minecraft.entity.passive.MerchantEntity;
import net.minecraft.entity.passive.PassiveEntity;
import net.minecraft.entity.passive.VillagerEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.item.Items;
import net.minecraft.particle.ParticleTypes;
import net.minecraft.registry.Registries;
import net.minecraft.registry.Registry;
import net.minecraft.registry.RegistryKeys;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.screen.MerchantScreenHandler;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvents;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.Box;
import net.minecraft.village.Merchant;
import net.minecraft.village.TradeOffer;
import net.minecraft.village.TradeOfferList;
import net.minecraft.village.TradedItem;
import net.minecraft.village.VillagerData;
import net.minecraft.village.VillagerGossipType;
import net.minecraft.village.VillagerGossips;
import net.minecraft.village.VillagerProfession;

public final class MerchantFeature {
	private static final double VILLAGE_RADIUS = 28.0D;
	private static final double AURA_RADIUS = 20.0D;

	public static final String[] PROFESSIONS = {
			"librarian",
			"armorer",
			"weaponsmith",
			"toolsmith",
			"fletcher",
			"cleric",
			"farmer",
			"mason",
			"cartographer",
			"butcher",
			"shepherd",
			"leatherworker",
			"fisherman"
	};

	private MerchantFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(server -> {
			if (server.getTicks() % 20 == 0) {
				tickVillageAuras(server);
			}
		});
	}

	private static void tickVillageAuras(MinecraftServer server) {
		List<ServerPlayerEntity> players = server.getPlayerManager().getPlayerList();
		if (players.isEmpty()) {
			return;
		}
		for (int i = 0, n = players.size(); i < n; i++) {
			ServerPlayerEntity player = players.get(i);
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			PlayerProfile profile = HardcoreStateManager.getProfile(player);
			if (!profile.merchantInfiniteRestock && !profile.merchantDiscountAura) {
				continue;
			}
			ServerWorld world = player.getEntityWorld();
			Box box = player.getBoundingBox().expand(AURA_RADIUS);
			List<MerchantEntity> merchants = world.getEntitiesByClass(MerchantEntity.class, box, Entity::isAlive);
			if (merchants.isEmpty()) {
				continue;
			}
			Merchant openMerchant = getOpenMerchant(player);
			boolean refreshOpenWindow = false;

			for (int m = 0, mn = merchants.size(); m < mn; m++) {
				MerchantEntity me = merchants.get(m);
				boolean changed = false;
				if (profile.merchantInfiniteRestock) {
					changed |= restockMerchantOffers(me);
				}
				if (profile.merchantDiscountAura && me instanceof VillagerEntity villager) {
					changed |= applyOneEmeraldDiscount(villager, player);
				}
				if (changed && me == openMerchant) {
					refreshOpenWindow = true;
				}
			}
			if (refreshOpenWindow && player.currentScreenHandler instanceof MerchantScreenHandler msh) {
				syncOpenMerchantScreen(player, msh, openMerchant);
			}
		}
	}

	public static String handleAction(ServerPlayerEntity player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) {
			return "";
		}
		ServerWorld world = player.getEntityWorld();

		return switch (action) {
			case "merchant_toggle_restock_aura" -> {
				profile.merchantInfiniteRestock = !profile.merchantInfiniteRestock;
				HardcoreStateManager.save(server);
				yield "Infinite Restock Aura: " + (profile.merchantInfiniteRestock ? "ON" : "OFF");
			}
			case "merchant_toggle_discount_aura" -> {
				profile.merchantDiscountAura = !profile.merchantDiscountAura;
				HardcoreStateManager.save(server);
				yield "1-Emerald Discount Aura: " + (profile.merchantDiscountAura ? "ON" : "OFF");
			}
			case "merchant_reroll" -> rerollTargetMerchant(world, player, profile, getInt(obj, "entityId", -1));
			case "merchant_restock" -> restockTargetMerchant(world, player, getInt(obj, "entityId", -1));
			case "merchant_discount" -> discountTargetMerchant(world, player, getInt(obj, "entityId", -1));
			case "merchant_max_level" -> maxLevelTargetVillager(world, player, profile, getInt(obj, "entityId", -1));
			case "merchant_set_profession" -> setTargetVillagerProfession(
					world,
					player,
					profile,
					getInt(obj, "entityId", -1),
					getStr(obj, "profession", "librarian")
			);
			case "merchant_snipe_book" -> snipeEnchantedBook(
					world,
					player,
					profile,
					getInt(obj, "entityId", -1),
					getStr(obj, "enchantId", "minecraft:mending")
			);
			case "merchant_village_restock" -> villageRestockAll(world, player);
			case "merchant_village_discount" -> villageDiscountAll(world, player);
			case "merchant_village_max_level" -> villageMaxLevelAll(world, player, profile);
			case "merchant_village_breed" -> villageInstantBreed(world, player);
			case "merchant_village_grow_babies" -> villageGrowBabies(world, player);
			default -> "";
		};
	}

	// ==================== SINGLE TARGET / OPEN SCREEN ACTIONS ====================

	private static String rerollTargetMerchant(ServerWorld world, ServerPlayerEntity player, PlayerProfile profile, int entityId) {
		MerchantEntity target = resolveTargetMerchant(world, player, entityId);
		if (target == null) {
			return "No Villager or Trader selected";
		}

		if (target instanceof VillagerEntity villager) {
			if (villager.isBaby()) {
				return "Cannot reroll a baby Villager";
			}
			VillagerData data = villager.getVillagerData();
			String profPath = getProfessionPath(data);
			if ("none".equals(profPath) || "nitwit".equals(profPath)) {
				RegistryEntry<VillagerProfession> lib = resolveProfessionEntry("librarian");
				if (lib != null) {
					data = data.withProfession(lib);
					villager.setVillagerData(data);
				}
			}
			rebuildVillagerOffers(world, villager, Math.max(1, data.level()));
			if (profile.merchantDiscountAura) {
				applyOneEmeraldDiscount(villager, player);
			} else {
				((VillagerEntityAccessor) villager).hardcoreTools$invokePrepareOffersFor(player);
			}
		} else {
			target.getOffers().clear();
			((MerchantEntityAccessor) target).hardcoreTools$invokeFillRecipes(world);
		}

		syncIfCurrentlyOpen(player, target);
		playVillagerChime(world, target, 1.18F);
		world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1.2D, target.getZ(),
				6, 0.28D, 0.35D, 0.28D, 0.02D);
		return "Rerolled trades: " + describeTopTrade(target);
	}

	private static String restockTargetMerchant(ServerWorld world, ServerPlayerEntity player, int entityId) {
		MerchantEntity target = resolveTargetMerchant(world, player, entityId);
		if (target == null) {
			return "No Villager or Trader selected";
		}
		restockMerchantOffers(target);
		if (target instanceof VillagerEntity villager) {
			((VillagerEntityAccessor) villager).hardcoreTools$invokeClearDailyRestockCount();
		}
		syncIfCurrentlyOpen(player, target);
		world.playSound(null, target.getX(), target.getY(), target.getZ(),
				SoundEvents.ENTITY_VILLAGER_WORK_LIBRARIAN, SoundCategory.NEUTRAL, 0.8F, 1.15F);
		return "Restocked all trades";
	}

	private static String discountTargetMerchant(ServerWorld world, ServerPlayerEntity player, int entityId) {
		MerchantEntity target = resolveTargetMerchant(world, player, entityId);
		if (target == null) {
			return "No Villager or Trader selected";
		}
		if (target instanceof VillagerEntity villager) {
			applyOneEmeraldDiscount(villager, player);
		} else {
			forceOffersToOneEmerald(target.getOffers());
		}
		syncIfCurrentlyOpen(player, target);
		playVillagerChime(world, target, 1.30F);
		world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1.25D, target.getZ(),
				8, 0.32D, 0.38D, 0.32D, 0.02D);
		return "Applied 1-Emerald Decree";
	}

	private static String maxLevelTargetVillager(ServerWorld world, ServerPlayerEntity player, PlayerProfile profile, int entityId) {
		MerchantEntity target = resolveTargetMerchant(world, player, entityId);
		if (!(target instanceof VillagerEntity villager)) {
			return "No Villager selected";
		}
		if (villager.isBaby()) {
			return "Cannot level up a baby Villager";
		}
		VillagerData data = villager.getVillagerData();
		String profPath = getProfessionPath(data);
		if ("none".equals(profPath) || "nitwit".equals(profPath)) {
			RegistryEntry<VillagerProfession> lib = resolveProfessionEntry("librarian");
			if (lib != null) {
				data = data.withProfession(lib);
				villager.setVillagerData(data);
			}
		}
		promoteVillagerToMaster(world, villager);
		if (profile.merchantDiscountAura) {
			applyOneEmeraldDiscount(villager, player);
		} else {
			((VillagerEntityAccessor) villager).hardcoreTools$invokePrepareOffersFor(player);
		}
		syncIfCurrentlyOpen(player, villager);
		playVillagerChime(world, villager, 1.25F);
		world.spawnParticles(ParticleTypes.TOTEM_OF_UNDYING, villager.getX(), villager.getY() + 1.2D, villager.getZ(),
				12, 0.32D, 0.45D, 0.32D, 0.08D);
		return "Promoted " + formatProfessionName(getProfessionPath(villager.getVillagerData())) + " to Master (Lv.5)";
	}

	private static String setTargetVillagerProfession(
			ServerWorld world,
			ServerPlayerEntity player,
			PlayerProfile profile,
			int entityId,
			String rawProfession
	) {
		MerchantEntity target = resolveTargetMerchant(world, player, entityId);
		if (!(target instanceof VillagerEntity villager)) {
			return "No Villager selected";
		}
		if (villager.isBaby()) {
			return "Cannot assign profession to a baby Villager";
		}
		String cleanProf = rawProfession == null ? "librarian" : rawProfession.trim().toLowerCase(Locale.ROOT);
		if (cleanProf.startsWith("minecraft:")) {
			cleanProf = cleanProf.substring("minecraft:".length());
		}
		RegistryEntry<VillagerProfession> profEntry = resolveProfessionEntry(cleanProf);
		if (profEntry == null) {
			return "Unknown profession: " + cleanProf;
		}
		int keepLevel = Math.max(1, villager.getVillagerData().level());
		villager.setVillagerData(villager.getVillagerData().withProfession(profEntry).withLevel(1));
		rebuildVillagerOffers(world, villager, keepLevel);
		if (profile.merchantDiscountAura) {
			applyOneEmeraldDiscount(villager, player);
		} else {
			((VillagerEntityAccessor) villager).hardcoreTools$invokePrepareOffersFor(player);
		}
		syncIfCurrentlyOpen(player, villager);
		playVillagerChime(world, villager, 1.12F);
		return "Profession set to " + formatProfessionName(cleanProf) + " (Lv." + keepLevel + ")";
	}

	private static String snipeEnchantedBook(
			ServerWorld world,
			ServerPlayerEntity player,
			PlayerProfile profile,
			int entityId,
			String enchantIdStr
	) {
		MerchantEntity target = resolveTargetMerchant(world, player, entityId);
		if (!(target instanceof VillagerEntity villager)) {
			return "Open or stand near a Villager first";
		}
		if (villager.isBaby()) {
			return "Cannot roll books on a baby Villager";
		}
		Identifier enchId = Identifier.tryParse(enchantIdStr);
		if (enchId == null) {
			return "Invalid enchantment ID";
		}
		MinecraftServer server = world.getServer();
		Registry<Enchantment> enchReg = server.getRegistryManager().getOrThrow(RegistryKeys.ENCHANTMENT);
		RegistryEntry.Reference<Enchantment> targetEnch = enchReg.getEntry(enchId).orElse(null);
		if (targetEnch == null) {
			return "Unknown enchantment";
		}

		int targetLv = targetEnch.value().getMaxLevel();
		RegistryEntry<VillagerProfession> libEntry = resolveProfessionEntry("librarian");
		if (libEntry != null) {
			villager.setVillagerData(villager.getVillagerData().withProfession(libEntry));
		}

		int savedLevel = Math.max(1, villager.getVillagerData().level());
		boolean matched = false;
		for (int attempt = 0; attempt < 260; attempt++) {
			rebuildVillagerOffers(world, villager, savedLevel);
			if (hasBookOffer(villager.getOffers(), targetEnch, targetLv)) {
				matched = true;
				break;
			}
		}

		if (!matched) {
			rebuildVillagerOffers(world, villager, savedLevel);
			ItemStack book = new ItemStack(Items.ENCHANTED_BOOK);
			ItemEnchantmentsComponent.Builder builder = new ItemEnchantmentsComponent.Builder(ItemEnchantmentsComponent.DEFAULT);
			builder.set(targetEnch, targetLv);
			book.set(DataComponentTypes.STORED_ENCHANTMENTS, builder.build());

			int baseEmeralds = Math.min(64, 5 + targetLv * 6);
			TradeOffer guaranteed = new TradeOffer(
					new TradedItem(Items.EMERALD, baseEmeralds),
					Optional.of(new TradedItem(Items.BOOK, 1)),
					book,
					12,
					5,
					0.2F
			);
			TradeOfferList offers = villager.getOffers();
			if (offers.isEmpty()) {
				offers.add(guaranteed);
			} else {
				offers.set(0, guaranteed);
			}
		}

		applyOneEmeraldDiscount(villager, player);
		syncIfCurrentlyOpen(player, villager);
		playVillagerChime(world, villager, 1.34F);
		world.spawnParticles(ParticleTypes.ENCHANT, villager.getX(), villager.getY() + 1.4D, villager.getZ(),
				22, 0.35D, 0.45D, 0.35D, 0.35D);

		String enchName = Enchantment.getName(targetEnch, targetLv).getString();
		return "Sniped " + enchName + " · 1 Emerald!";
	}

	// ==================== VILLAGE-WIDE ACTIONS ====================

	private static String villageRestockAll(ServerWorld world, ServerPlayerEntity player) {
		List<MerchantEntity> merchants = world.getEntitiesByClass(
				MerchantEntity.class,
				player.getBoundingBox().expand(VILLAGE_RADIUS),
				Entity::isAlive
		);
		if (merchants.isEmpty()) {
			return "No Villagers found within 28m";
		}
		for (MerchantEntity me : merchants) {
			restockMerchantOffers(me);
			if (me instanceof VillagerEntity v) {
				((VillagerEntityAccessor) v).hardcoreTools$invokeClearDailyRestockCount();
			}
		}
		Merchant open = getOpenMerchant(player);
		if (open instanceof MerchantEntity me) {
			syncIfCurrentlyOpen(player, me);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BLOCK_BELL_USE, SoundCategory.PLAYERS, 0.75F, 1.25F);
		return "Restocked " + merchants.size() + " Villagers";
	}

	private static String villageDiscountAll(ServerWorld world, ServerPlayerEntity player) {
		List<MerchantEntity> merchants = world.getEntitiesByClass(
				MerchantEntity.class,
				player.getBoundingBox().expand(VILLAGE_RADIUS),
				Entity::isAlive
		);
		if (merchants.isEmpty()) {
			return "No Villagers found within 28m";
		}
		for (MerchantEntity me : merchants) {
			if (me instanceof VillagerEntity v) {
				applyOneEmeraldDiscount(v, player);
			} else {
				forceOffersToOneEmerald(me.getOffers());
			}
			world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, me.getX(), me.getY() + 1.2D, me.getZ(),
					4, 0.25D, 0.3D, 0.25D, 0.02D);
		}
		Merchant open = getOpenMerchant(player);
		if (open instanceof MerchantEntity me) {
			syncIfCurrentlyOpen(player, me);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundCategory.PLAYERS, 0.45F, 1.35F);
		return "1-Emerald Decree applied to " + merchants.size() + " Villagers";
	}

	private static String villageMaxLevelAll(ServerWorld world, ServerPlayerEntity player, PlayerProfile profile) {
		List<VillagerEntity> villagers = world.getEntitiesByClass(
				VillagerEntity.class,
				player.getBoundingBox().expand(VILLAGE_RADIUS),
				v -> v.isAlive() && !v.isBaby()
		);
		if (villagers.isEmpty()) {
			return "No adult Villagers found within 28m";
		}
		int promoted = 0;
		for (VillagerEntity v : villagers) {
			String prof = getProfessionPath(v.getVillagerData());
			if ("none".equals(prof) || "nitwit".equals(prof)) {
				continue;
			}
			promoteVillagerToMaster(world, v);
			if (profile.merchantDiscountAura) {
				applyOneEmeraldDiscount(v, player);
			}
			promoted++;
		}
		if (promoted == 0) {
			return "No employed Villagers found within 28m";
		}
		Merchant open = getOpenMerchant(player);
		if (open instanceof MerchantEntity me) {
			syncIfCurrentlyOpen(player, me);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_PLAYER_LEVELUP, SoundCategory.PLAYERS, 0.75F, 1.2F);
		return "Promoted " + promoted + " Villagers to Master (Lv.5)";
	}

	private static String villageInstantBreed(ServerWorld world, ServerPlayerEntity player) {
		List<VillagerEntity> adults = world.getEntitiesByClass(
				VillagerEntity.class,
				player.getBoundingBox().expand(VILLAGE_RADIUS),
				v -> v.isAlive() && !v.isBaby()
		);
		if (adults.size() < 2) {
			return "Need at least 2 adult Villagers within 28m";
		}
		adults.sort(Comparator.comparingDouble(player::squaredDistanceTo));
		for (VillagerEntity v : adults) {
			v.setHealth(v.getMaxHealth());
			v.setBreedingAge(0);
			((VillagerEntityAccessor) v).hardcoreTools$setFoodLevel(24);
			world.spawnParticles(ParticleTypes.HEART, v.getX(), v.getY() + 1.45D, v.getZ(),
					4, 0.25D, 0.25D, 0.25D, 0.02D);
		}

		int babiesSpawned = 0;
		int maxPairs = Math.min(4, adults.size() / 2);
		for (int p = 0; p < maxPairs; p++) {
			VillagerEntity a = adults.get(p * 2);
			VillagerEntity b = adults.get(p * 2 + 1);
			VillagerEntity baby = a.createChild(world, b);
			if (baby != null) {
				baby.setBreedingAge(PassiveEntity.BABY_AGE);
				double mx = (a.getX() + b.getX()) * 0.5D;
				double my = Math.max(a.getY(), b.getY());
				double mz = (a.getZ() + b.getZ()) * 0.5D;
				baby.refreshPositionAndAngles(mx, my, mz, world.random.nextFloat() * 360.0F, 0.0F);
				if (world.spawnEntity(baby)) {
					babiesSpawned++;
					world.spawnParticles(ParticleTypes.HEART, mx, my + 0.9D, mz,
							7, 0.28D, 0.28D, 0.28D, 0.03D);
				}
			}
		}

		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_VILLAGER_CELEBRATE, SoundCategory.NEUTRAL, 0.85F, 1.15F);
		return "Spawned " + babiesSpawned + " baby Villager" + (babiesSpawned == 1 ? "" : "s") + "!";
	}

	private static String villageGrowBabies(ServerWorld world, ServerPlayerEntity player) {
		List<VillagerEntity> babies = world.getEntitiesByClass(
				VillagerEntity.class,
				player.getBoundingBox().expand(VILLAGE_RADIUS),
				v -> v.isAlive() && v.isBaby()
		);
		if (babies.isEmpty()) {
			return "No baby Villagers found within 28m";
		}
		for (VillagerEntity b : babies) {
			b.setBreedingAge(0);
			world.spawnParticles(ParticleTypes.HAPPY_VILLAGER, b.getX(), b.getY() + 1.1D, b.getZ(),
					6, 0.25D, 0.3D, 0.25D, 0.02D);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.ENTITY_EXPERIENCE_ORB_PICKUP, SoundCategory.PLAYERS, 0.75F, 1.2F);
		return "Grew " + babies.size() + " baby Villager" + (babies.size() == 1 ? "" : "s") + " into adults";
	}

	// ==================== SNAPSHOT JSON BUILDER ====================

	public static JsonArray buildNearbyVillagersJson(ServerPlayerEntity player) {
		JsonArray arr = new JsonArray();
		ServerWorld world = player.getEntityWorld();
		List<VillagerEntity> list = world.getEntitiesByClass(
				VillagerEntity.class,
				player.getBoundingBox().expand(VILLAGE_RADIUS),
				Entity::isAlive
		);
		if (list.isEmpty()) {
			return arr;
		}
		list.sort(Comparator.comparingDouble(player::squaredDistanceTo));
		int cap = Math.min(16, list.size());
		for (int i = 0; i < cap; i++) {
			VillagerEntity v = list.get(i);
			VillagerData d = v.getVillagerData();
			String profId = getProfessionPath(d);
			JsonObject vo = new JsonObject();
			vo.addProperty("id", v.getId());
			vo.addProperty("prof", profId);
			vo.addProperty("profName", v.isBaby() ? "Baby Villager" : formatProfessionName(profId));
			vo.addProperty("level", d.level());
			vo.addProperty("baby", v.isBaby());
			vo.addProperty("dist", Math.round(Math.sqrt(player.squaredDistanceTo(v)) * 10.0D) / 10.0D);
			vo.addProperty("trade", v.isBaby() ? "Growing" : describeTopTrade(v));
			arr.add(vo);
		}
		return arr;
	}

	// ==================== CORE VILLAGER HELPERS ====================

	private static Merchant getOpenMerchant(ServerPlayerEntity player) {
		if (player.currentScreenHandler instanceof MerchantScreenHandler msh) {
			return ((MerchantScreenHandlerAccessor) msh).hardcoreTools$getMerchant();
		}
		return null;
	}

	private static MerchantEntity resolveTargetMerchant(ServerWorld world, ServerPlayerEntity player, int entityId) {
		if (entityId >= 0) {
			Entity e = world.getEntityById(entityId);
			if (e instanceof MerchantEntity me && me.isAlive() && player.squaredDistanceTo(me) <= 40.0D * 40.0D) {
				return me;
			}
		}
		Merchant open = getOpenMerchant(player);
		if (open instanceof MerchantEntity me && me.isAlive()) {
			return me;
		}
		List<MerchantEntity> nearby = world.getEntitiesByClass(
				MerchantEntity.class,
				player.getBoundingBox().expand(12.0D),
				Entity::isAlive
		);
		if (nearby.isEmpty()) {
			return null;
		}
		nearby.sort(Comparator.comparingDouble(player::squaredDistanceTo));
		return nearby.get(0);
	}

	private static void rebuildVillagerOffers(ServerWorld world, VillagerEntity villager, int targetLevel) {
		int clamped = Math.max(1, Math.min(5, targetLevel));
		villager.getOffers().clear();
		villager.setVillagerData(villager.getVillagerData().withLevel(1));
		villager.setExperience(0);
		((MerchantEntityAccessor) villager).hardcoreTools$invokeFillRecipes(world);

		for (int lv = 2; lv <= clamped; lv++) {
			villager.setVillagerData(villager.getVillagerData().withLevel(lv));
			((MerchantEntityAccessor) villager).hardcoreTools$invokeFillRecipes(world);
		}
		if (clamped > 1) {
			villager.setExperience(VillagerData.getLowerLevelExperience(clamped));
		}
	}

	private static void promoteVillagerToMaster(ServerWorld world, VillagerEntity villager) {
		VillagerData cur = villager.getVillagerData();
		int curLv = Math.max(1, cur.level());
		if (villager.getOffers().isEmpty()) {
			((MerchantEntityAccessor) villager).hardcoreTools$invokeFillRecipes(world);
		}
		for (int lv = curLv + 1; lv <= 5; lv++) {
			villager.setVillagerData(villager.getVillagerData().withLevel(lv));
			((MerchantEntityAccessor) villager).hardcoreTools$invokeFillRecipes(world);
		}
		villager.setVillagerData(villager.getVillagerData().withLevel(5));
		villager.setExperience(VillagerData.getLowerLevelExperience(5));
	}

	private static boolean restockMerchantOffers(MerchantEntity merchant) {
		TradeOfferList offers = merchant.getOffers();
		boolean changed = false;
		for (int i = 0, n = offers.size(); i < n; i++) {
			TradeOffer offer = offers.get(i);
			if (offer.getUses() > 0 || offer.getDemandBonus() > 0) {
				offer.resetUses();
				((TradeOfferAccessor) offer).hardcoreTools$setDemandBonus(0);
				changed = true;
			}
		}
		return changed;
	}

	private static boolean applyOneEmeraldDiscount(VillagerEntity villager, ServerPlayerEntity player) {
		UUID uuid = player.getUuid();
		VillagerGossips gossips = villager.getGossip();
		for (VillagerGossipType gt : VillagerGossipType.values()) {
			if (gt.multiplier < 0) {
				gossips.remove(uuid, gt);
			} else if ("major_positive".equals(gt.id) || "minor_positive".equals(gt.id)) {
				gossips.startGossip(uuid, gt, 100);
			}
		}
		((VillagerEntityAccessor) villager).hardcoreTools$invokePrepareOffersFor(player);
		return forceOffersToOneEmerald(villager.getOffers());
	}

	private static boolean forceOffersToOneEmerald(TradeOfferList offers) {
		boolean changed = false;
		for (int i = 0, n = offers.size(); i < n; i++) {
			TradeOffer offer = offers.get(i);
			((TradeOfferAccessor) offer).hardcoreTools$setDemandBonus(0);
			ItemStack orig = offer.getOriginalFirstBuyItem();
			if (!orig.isEmpty() && orig.getCount() > 1) {
				int targetSpecial = -(orig.getCount() - 1);
				if (offer.getSpecialPrice() != targetSpecial) {
					offer.setSpecialPrice(targetSpecial);
					changed = true;
				}
			}
		}
		return changed;
	}

	private static boolean hasBookOffer(TradeOfferList offers, RegistryEntry<Enchantment> targetEnch, int minLv) {
		for (int i = 0, n = offers.size(); i < n; i++) {
			ItemStack sell = offers.get(i).getSellItem();
			if (sell.isOf(Items.ENCHANTED_BOOK)) {
				ItemEnchantmentsComponent comp = sell.getOrDefault(
						DataComponentTypes.STORED_ENCHANTMENTS,
						ItemEnchantmentsComponent.DEFAULT
				);
				if (comp.getLevel(targetEnch) >= minLv) {
					return true;
				}
			}
		}
		return false;
	}

	private static void syncIfCurrentlyOpen(ServerPlayerEntity player, MerchantEntity target) {
		if (player.currentScreenHandler instanceof MerchantScreenHandler msh) {
			Merchant open = ((MerchantScreenHandlerAccessor) msh).hardcoreTools$getMerchant();
			if (open == target) {
				syncOpenMerchantScreen(player, msh, open);
			}
		}
	}

	private static void syncOpenMerchantScreen(ServerPlayerEntity player, MerchantScreenHandler msh, Merchant merchant) {
		TradeOfferList offers = merchant.getOffers();
		msh.setOffers(offers);
		int level = 1;
		if (merchant instanceof VillagerEntity v) {
			level = v.getVillagerData().level();
		}
		player.sendTradeOffers(
				msh.syncId,
				offers,
				level,
				merchant.getExperience(),
				merchant.isLeveledMerchant(),
				merchant.canRefreshTrades()
		);
	}

	private static String getProfessionPath(VillagerData data) {
		Identifier id = Registries.VILLAGER_PROFESSION.getId(data.profession().value());
		return id == null ? "none" : id.getPath();
	}

	private static RegistryEntry<VillagerProfession> resolveProfessionEntry(String path) {
		return Registries.VILLAGER_PROFESSION.getEntry(Identifier.ofVanilla(path)).orElse(null);
	}

	public static String formatProfessionName(String path) {
		if (path == null || path.isEmpty() || "none".equals(path)) {
			return "Unemployed";
		}
		String[] parts = path.split("_");
		StringBuilder sb = new StringBuilder();
		for (String p : parts) {
			if (p.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(p.charAt(0))).append(p.substring(1));
		}
		return sb.toString();
	}

	private static String describeTopTrade(MerchantEntity me) {
		TradeOfferList offers = me.getOffers();
		if (offers.isEmpty()) {
			return "No trades";
		}
		// Prefer showing an Enchanted Book trade if the villager has one
		for (int i = 0, n = offers.size(); i < n; i++) {
			TradeOffer o = offers.get(i);
			ItemStack sell = o.getSellItem();
			if (sell.isOf(Items.ENCHANTED_BOOK)) {
				ItemEnchantmentsComponent comp = sell.getOrDefault(
						DataComponentTypes.STORED_ENCHANTMENTS,
						ItemEnchantmentsComponent.DEFAULT
				);
				for (RegistryEntry<Enchantment> entry : comp.getEnchantments()) {
					int lv = comp.getLevel(entry);
					int price = o.getDisplayedFirstBuyItem().getCount();
					return Enchantment.getName(entry, lv).getString() + " (" + price + "💎)";
				}
			}
		}
		TradeOffer first = offers.get(0);
		return first.getSellItem().getName().getString() + " (" + first.getDisplayedFirstBuyItem().getCount() + ")";
	}

	private static void playVillagerChime(ServerWorld world, Entity target, float pitch) {
		world.playSound(null, target.getX(), target.getY(), target.getZ(),
				SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, SoundCategory.PLAYERS, 0.85F, pitch);
	}

	private static int getInt(JsonObject o, String key, int def) {
		try {
			return (o != null && o.has(key) && !o.get(key).isJsonNull()) ? o.get(key).getAsInt() : def;
		} catch (Exception e) {
			return def;
		}
	}

	private static String getStr(JsonObject o, String key, String def) {
		return (o != null && o.has(key) && !o.get(key).isJsonNull()) ? o.get(key).getAsString() : def;
	}
}
