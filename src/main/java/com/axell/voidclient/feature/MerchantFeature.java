package com.axell.voidclient.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.UUID;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.mixin.MerchantEntityAccessor;
import com.axell.voidclient.mixin.MerchantScreenHandlerAccessor;
import com.axell.voidclient.mixin.TradeOfferAccessor;
import com.axell.voidclient.mixin.VillagerEntityAccessor;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;
import com.google.gson.JsonArray;
import com.google.gson.JsonObject;

import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.core.Holder;
import net.minecraft.core.Registry;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.AgeableMob;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.ai.gossip.GossipContainer;
import net.minecraft.world.entity.ai.gossip.GossipType;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.npc.villager.VillagerData;
import net.minecraft.world.entity.npc.villager.VillagerProfession;
import net.minecraft.world.inventory.MerchantMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.enchantment.Enchantment;
import net.minecraft.world.item.enchantment.ItemEnchantments;
import net.minecraft.world.item.trading.ItemCost;
import net.minecraft.world.item.trading.Merchant;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.item.trading.MerchantOffers;
import net.minecraft.world.phys.AABB;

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
			if (server.getTickCount() % 20 == 0) {
				tickVillageAuras(server);
			}
		});
	}

	private static void tickVillageAuras(MinecraftServer server) {
		List<ServerPlayer> players = server.getPlayerList().getPlayers();
		if (players.isEmpty()) {
			return;
		}
		for (int i = 0, n = players.size(); i < n; i++) {
			ServerPlayer player = players.get(i);
			if (!player.isAlive() || player.isSpectator()) {
				continue;
			}
			PlayerProfile profile = VoidStateManager.getProfile(player);
			if (!profile.merchantInfiniteRestock && !profile.merchantDiscountAura) {
				continue;
			}
			ServerLevel world = McCompat.world(player);
			AABB box = player.getBoundingBox().inflate(AURA_RADIUS);
			List<AbstractVillager> merchants = world.getEntitiesOfClass(AbstractVillager.class, box, Entity::isAlive);
			if (merchants.isEmpty()) {
				continue;
			}
			Merchant openMerchant = getOpenMerchant(player);
			boolean refreshOpenWindow = false;

			for (int m = 0, mn = merchants.size(); m < mn; m++) {
				AbstractVillager me = merchants.get(m);
				boolean changed = false;
				if (profile.merchantInfiniteRestock) {
					changed |= restockMerchantOffers(me);
				}
				if (profile.merchantDiscountAura && me instanceof Villager villager) {
					changed |= applyOneEmeraldDiscount(villager, player);
				}
				if (changed && me == openMerchant) {
					refreshOpenWindow = true;
				}
			}
			if (refreshOpenWindow && player.containerMenu instanceof MerchantMenu msh) {
				syncOpenMerchantScreen(player, msh, openMerchant);
			}
		}
	}

	public static String handleAction(ServerPlayer player, PlayerProfile profile, String action, JsonObject obj) {
		MinecraftServer server = McCompat.server(player);
		if (server == null) {
			return "";
		}
		ServerLevel world = McCompat.world(player);

		return switch (action) {
			case "merchant_toggle_restock_aura" -> {
				profile.merchantInfiniteRestock = !profile.merchantInfiniteRestock;
				VoidStateManager.save(server);
				yield "Infinite Restock Aura: " + (profile.merchantInfiniteRestock ? "ON" : "OFF");
			}
			case "merchant_toggle_discount_aura" -> {
				profile.merchantDiscountAura = !profile.merchantDiscountAura;
				VoidStateManager.save(server);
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

	private static String rerollTargetMerchant(ServerLevel world, ServerPlayer player, PlayerProfile profile, int entityId) {
		AbstractVillager target = resolveTargetMerchant(world, player, entityId);
		if (target == null) {
			return "No Villager or Trader selected";
		}

		if (target instanceof Villager villager) {
			if (villager.isBaby()) {
				return "Cannot reroll a baby Villager";
			}
			VillagerData data = villager.getVillagerData();
			String profPath = getProfessionPath(data);
			if ("none".equals(profPath) || "nitwit".equals(profPath)) {
				Holder<VillagerProfession> lib = resolveProfessionEntry("librarian");
				if (lib != null) {
					data = data.withProfession(lib);
					villager.setVillagerData(data);
				}
			}
			rebuildVillagerOffers(world, villager, Math.max(1, data.level()));
			if (profile.merchantDiscountAura) {
				applyOneEmeraldDiscount(villager, player);
			} else {
				((VillagerEntityAccessor) villager).void$invokePrepareOffersFor(player);
			}
		} else {
			target.getOffers().clear();
			((MerchantEntityAccessor) target).void$invokeFillRecipes(world);
		}

		syncIfCurrentlyOpen(player, target);
		playVillagerChime(world, target, 1.18F);
		world.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1.2D, target.getZ(),
				6, 0.28D, 0.35D, 0.28D, 0.02D);
		return "Rerolled trades: " + describeTopTrade(target);
	}

	private static String restockTargetMerchant(ServerLevel world, ServerPlayer player, int entityId) {
		AbstractVillager target = resolveTargetMerchant(world, player, entityId);
		if (target == null) {
			return "No Villager or Trader selected";
		}
		restockMerchantOffers(target);
		if (target instanceof Villager villager) {
			((VillagerEntityAccessor) villager).void$invokeClearDailyRestockCount();
		}
		syncIfCurrentlyOpen(player, target);
		world.playSound(null, target.getX(), target.getY(), target.getZ(),
				SoundEvents.VILLAGER_WORK_LIBRARIAN, SoundSource.NEUTRAL, 0.8F, 1.15F);
		return "Restocked all trades";
	}

	private static String discountTargetMerchant(ServerLevel world, ServerPlayer player, int entityId) {
		AbstractVillager target = resolveTargetMerchant(world, player, entityId);
		if (target == null) {
			return "No Villager or Trader selected";
		}
		if (target instanceof Villager villager) {
			applyOneEmeraldDiscount(villager, player);
		} else {
			forceOffersToOneEmerald(target.getOffers());
		}
		syncIfCurrentlyOpen(player, target);
		playVillagerChime(world, target, 1.30F);
		world.sendParticles(ParticleTypes.HAPPY_VILLAGER, target.getX(), target.getY() + 1.25D, target.getZ(),
				8, 0.32D, 0.38D, 0.32D, 0.02D);
		return "Applied 1-Emerald Decree";
	}

	private static String maxLevelTargetVillager(ServerLevel world, ServerPlayer player, PlayerProfile profile, int entityId) {
		AbstractVillager target = resolveTargetMerchant(world, player, entityId);
		if (!(target instanceof Villager villager)) {
			return "No Villager selected";
		}
		if (villager.isBaby()) {
			return "Cannot level up a baby Villager";
		}
		VillagerData data = villager.getVillagerData();
		String profPath = getProfessionPath(data);
		if ("none".equals(profPath) || "nitwit".equals(profPath)) {
			Holder<VillagerProfession> lib = resolveProfessionEntry("librarian");
			if (lib != null) {
				data = data.withProfession(lib);
				villager.setVillagerData(data);
			}
		}
		promoteVillagerToMaster(world, villager);
		if (profile.merchantDiscountAura) {
			applyOneEmeraldDiscount(villager, player);
		} else {
			((VillagerEntityAccessor) villager).void$invokePrepareOffersFor(player);
		}
		syncIfCurrentlyOpen(player, villager);
		playVillagerChime(world, villager, 1.25F);
		world.sendParticles(ParticleTypes.TOTEM_OF_UNDYING, villager.getX(), villager.getY() + 1.2D, villager.getZ(),
				12, 0.32D, 0.45D, 0.32D, 0.08D);
		return "Promoted " + formatProfessionName(getProfessionPath(villager.getVillagerData())) + " to Master (Lv.5)";
	}

	private static String setTargetVillagerProfession(
			ServerLevel world,
			ServerPlayer player,
			PlayerProfile profile,
			int entityId,
			String rawProfession
	) {
		AbstractVillager target = resolveTargetMerchant(world, player, entityId);
		if (!(target instanceof Villager villager)) {
			return "No Villager selected";
		}
		if (villager.isBaby()) {
			return "Cannot assign profession to a baby Villager";
		}
		String cleanProf = rawProfession == null ? "librarian" : rawProfession.trim().toLowerCase(Locale.ROOT);
		if (cleanProf.startsWith("minecraft:")) {
			cleanProf = cleanProf.substring("minecraft:".length());
		}
		Holder<VillagerProfession> profEntry = resolveProfessionEntry(cleanProf);
		if (profEntry == null) {
			return "Unknown profession: " + cleanProf;
		}
		int keepLevel = Math.max(1, villager.getVillagerData().level());
		villager.setVillagerData(villager.getVillagerData().withProfession(profEntry).withLevel(1));
		rebuildVillagerOffers(world, villager, keepLevel);
		if (profile.merchantDiscountAura) {
			applyOneEmeraldDiscount(villager, player);
		} else {
			((VillagerEntityAccessor) villager).void$invokePrepareOffersFor(player);
		}
		syncIfCurrentlyOpen(player, villager);
		playVillagerChime(world, villager, 1.12F);
		return "Profession set to " + formatProfessionName(cleanProf) + " (Lv." + keepLevel + ")";
	}

	private static String snipeEnchantedBook(
			ServerLevel world,
			ServerPlayer player,
			PlayerProfile profile,
			int entityId,
			String enchantIdStr
	) {
		AbstractVillager target = resolveTargetMerchant(world, player, entityId);
		if (!(target instanceof Villager villager)) {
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
		Registry<Enchantment> enchReg = server.registryAccess().lookupOrThrow(Registries.ENCHANTMENT);
		Holder.Reference<Enchantment> targetEnch = enchReg.get(enchId).orElse(null);
		if (targetEnch == null) {
			return "Unknown enchantment";
		}

		int targetLv = targetEnch.value().getMaxLevel();
		Holder<VillagerProfession> libEntry = resolveProfessionEntry("librarian");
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
			ItemEnchantments.Mutable builder = new ItemEnchantments.Mutable(ItemEnchantments.EMPTY);
			builder.set(targetEnch, targetLv);
			book.set(DataComponents.STORED_ENCHANTMENTS, builder.toImmutable());

			int baseEmeralds = Math.min(64, 5 + targetLv * 6);
			MerchantOffer guaranteed = new MerchantOffer(
					new ItemCost(Items.EMERALD, baseEmeralds),
					Optional.of(new ItemCost(Items.BOOK, 1)),
					book,
					12,
					5,
					0.2F
			);
			MerchantOffers offers = villager.getOffers();
			if (offers.isEmpty()) {
				offers.add(guaranteed);
			} else {
				offers.set(0, guaranteed);
			}
		}

		applyOneEmeraldDiscount(villager, player);
		syncIfCurrentlyOpen(player, villager);
		playVillagerChime(world, villager, 1.34F);
		world.sendParticles(ParticleTypes.ENCHANT, villager.getX(), villager.getY() + 1.4D, villager.getZ(),
				22, 0.35D, 0.45D, 0.35D, 0.35D);

		String enchName = Enchantment.getFullname(targetEnch, targetLv).getString();
		return "Sniped " + enchName + " · 1 Emerald!";
	}

	// ==================== VILLAGE-WIDE ACTIONS ====================

	private static String villageRestockAll(ServerLevel world, ServerPlayer player) {
		List<AbstractVillager> merchants = world.getEntitiesOfClass(
				AbstractVillager.class,
				player.getBoundingBox().inflate(VILLAGE_RADIUS),
				Entity::isAlive
		);
		if (merchants.isEmpty()) {
			return "No Villagers found within 28m";
		}
		for (AbstractVillager me : merchants) {
			restockMerchantOffers(me);
			if (me instanceof Villager v) {
				((VillagerEntityAccessor) v).void$invokeClearDailyRestockCount();
			}
		}
		Merchant open = getOpenMerchant(player);
		if (open instanceof AbstractVillager me) {
			syncIfCurrentlyOpen(player, me);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.BELL_BLOCK, SoundSource.PLAYERS, 0.75F, 1.25F);
		return "Restocked " + merchants.size() + " Villagers";
	}

	private static String villageDiscountAll(ServerLevel world, ServerPlayer player) {
		List<AbstractVillager> merchants = world.getEntitiesOfClass(
				AbstractVillager.class,
				player.getBoundingBox().inflate(VILLAGE_RADIUS),
				Entity::isAlive
		);
		if (merchants.isEmpty()) {
			return "No Villagers found within 28m";
		}
		for (AbstractVillager me : merchants) {
			if (me instanceof Villager v) {
				applyOneEmeraldDiscount(v, player);
			} else {
				forceOffersToOneEmerald(me.getOffers());
			}
			world.sendParticles(ParticleTypes.HAPPY_VILLAGER, me.getX(), me.getY() + 1.2D, me.getZ(),
					4, 0.25D, 0.3D, 0.25D, 0.02D);
		}
		Merchant open = getOpenMerchant(player);
		if (open instanceof AbstractVillager me) {
			syncIfCurrentlyOpen(player, me);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.UI_TOAST_CHALLENGE_COMPLETE, SoundSource.PLAYERS, 0.45F, 1.35F);
		return "1-Emerald Decree applied to " + merchants.size() + " Villagers";
	}

	private static String villageMaxLevelAll(ServerLevel world, ServerPlayer player, PlayerProfile profile) {
		List<Villager> villagers = world.getEntitiesOfClass(
				Villager.class,
				player.getBoundingBox().inflate(VILLAGE_RADIUS),
				v -> v.isAlive() && !v.isBaby()
		);
		if (villagers.isEmpty()) {
			return "No adult Villagers found within 28m";
		}
		int promoted = 0;
		for (Villager v : villagers) {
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
		if (open instanceof AbstractVillager me) {
			syncIfCurrentlyOpen(player, me);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.75F, 1.2F);
		return "Promoted " + promoted + " Villagers to Master (Lv.5)";
	}

	private static String villageInstantBreed(ServerLevel world, ServerPlayer player) {
		List<Villager> adults = world.getEntitiesOfClass(
				Villager.class,
				player.getBoundingBox().inflate(VILLAGE_RADIUS),
				v -> v.isAlive() && !v.isBaby()
		);
		if (adults.size() < 2) {
			return "Need at least 2 adult Villagers within 28m";
		}
		adults.sort(Comparator.comparingDouble(player::distanceToSqr));
		for (Villager v : adults) {
			v.setHealth(v.getMaxHealth());
			v.setAge(0);
			((VillagerEntityAccessor) v).void$setFoodLevel(24);
			world.sendParticles(ParticleTypes.HEART, v.getX(), v.getY() + 1.45D, v.getZ(),
					4, 0.25D, 0.25D, 0.25D, 0.02D);
		}

		int babiesSpawned = 0;
		int maxPairs = Math.min(4, adults.size() / 2);
		for (int p = 0; p < maxPairs; p++) {
			Villager a = adults.get(p * 2);
			Villager b = adults.get(p * 2 + 1);
			Villager baby = a.getBreedOffspring(world, b);
			if (baby != null) {
				baby.setAge(AgeableMob.BABY_START_AGE);
				double mx = (a.getX() + b.getX()) * 0.5D;
				double my = Math.max(a.getY(), b.getY());
				double mz = (a.getZ() + b.getZ()) * 0.5D;
				baby.snapTo(mx, my, mz, world.getRandom().nextFloat() * 360.0F, 0.0F);
				if (world.addFreshEntity(baby)) {
					babiesSpawned++;
					world.sendParticles(ParticleTypes.HEART, mx, my + 0.9D, mz,
							7, 0.28D, 0.28D, 0.28D, 0.03D);
				}
			}
		}

		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.VILLAGER_CELEBRATE, SoundSource.NEUTRAL, 0.85F, 1.15F);
		return "Spawned " + babiesSpawned + " baby Villager" + (babiesSpawned == 1 ? "" : "s") + "!";
	}

	private static String villageGrowBabies(ServerLevel world, ServerPlayer player) {
		List<Villager> babies = world.getEntitiesOfClass(
				Villager.class,
				player.getBoundingBox().inflate(VILLAGE_RADIUS),
				v -> v.isAlive() && v.isBaby()
		);
		if (babies.isEmpty()) {
			return "No baby Villagers found within 28m";
		}
		for (Villager b : babies) {
			b.setAge(0);
			world.sendParticles(ParticleTypes.HAPPY_VILLAGER, b.getX(), b.getY() + 1.1D, b.getZ(),
					6, 0.25D, 0.3D, 0.25D, 0.02D);
		}
		world.playSound(null, player.getX(), player.getY(), player.getZ(),
				SoundEvents.EXPERIENCE_ORB_PICKUP, SoundSource.PLAYERS, 0.75F, 1.2F);
		return "Grew " + babies.size() + " baby Villager" + (babies.size() == 1 ? "" : "s") + " into adults";
	}

	// ==================== SNAPSHOT JSON BUILDER ====================

	public static JsonArray buildNearbyVillagersJson(ServerPlayer player) {
		JsonArray arr = new JsonArray();
		ServerLevel world = McCompat.world(player);
		List<Villager> list = world.getEntitiesOfClass(
				Villager.class,
				player.getBoundingBox().inflate(VILLAGE_RADIUS),
				Entity::isAlive
		);
		if (list.isEmpty()) {
			return arr;
		}
		list.sort(Comparator.comparingDouble(player::distanceToSqr));
		int cap = Math.min(16, list.size());
		for (int i = 0; i < cap; i++) {
			Villager v = list.get(i);
			VillagerData d = v.getVillagerData();
			String profId = getProfessionPath(d);
			JsonObject vo = new JsonObject();
			vo.addProperty("id", v.getId());
			vo.addProperty("prof", profId);
			vo.addProperty("profName", v.isBaby() ? "Baby Villager" : formatProfessionName(profId));
			vo.addProperty("level", d.level());
			vo.addProperty("baby", v.isBaby());
			vo.addProperty("dist", Math.round(Math.sqrt(player.distanceToSqr(v)) * 10.0D) / 10.0D);
			vo.addProperty("trade", v.isBaby() ? "Growing" : describeTopTrade(v));
			arr.add(vo);
		}
		return arr;
	}

	// ==================== CORE VILLAGER HELPERS ====================

	private static Merchant getOpenMerchant(ServerPlayer player) {
		if (player.containerMenu instanceof MerchantMenu msh) {
			return ((MerchantScreenHandlerAccessor) msh).void$getMerchant();
		}
		return null;
	}

	private static AbstractVillager resolveTargetMerchant(ServerLevel world, ServerPlayer player, int entityId) {
		if (entityId >= 0) {
			Entity e = world.getEntity(entityId);
			if (e instanceof AbstractVillager me && me.isAlive() && player.distanceToSqr(me) <= 40.0D * 40.0D) {
				return me;
			}
		}
		Merchant open = getOpenMerchant(player);
		if (open instanceof AbstractVillager me && me.isAlive()) {
			return me;
		}
		List<AbstractVillager> nearby = world.getEntitiesOfClass(
				AbstractVillager.class,
				player.getBoundingBox().inflate(12.0D),
				Entity::isAlive
		);
		if (nearby.isEmpty()) {
			return null;
		}
		nearby.sort(Comparator.comparingDouble(player::distanceToSqr));
		return nearby.get(0);
	}

	private static void rebuildVillagerOffers(ServerLevel world, Villager villager, int targetLevel) {
		int clamped = Math.max(1, Math.min(5, targetLevel));
		villager.getOffers().clear();
		villager.setVillagerData(villager.getVillagerData().withLevel(1));
		villager.setVillagerXp(0);
		((MerchantEntityAccessor) villager).void$invokeFillRecipes(world);

		for (int lv = 2; lv <= clamped; lv++) {
			villager.setVillagerData(villager.getVillagerData().withLevel(lv));
			((MerchantEntityAccessor) villager).void$invokeFillRecipes(world);
		}
		if (clamped > 1) {
			villager.setVillagerXp(VillagerData.getMinXpPerLevel(clamped));
		}
	}

	private static void promoteVillagerToMaster(ServerLevel world, Villager villager) {
		VillagerData cur = villager.getVillagerData();
		int curLv = Math.max(1, cur.level());
		if (villager.getOffers().isEmpty()) {
			((MerchantEntityAccessor) villager).void$invokeFillRecipes(world);
		}
		for (int lv = curLv + 1; lv <= 5; lv++) {
			villager.setVillagerData(villager.getVillagerData().withLevel(lv));
			((MerchantEntityAccessor) villager).void$invokeFillRecipes(world);
		}
		villager.setVillagerData(villager.getVillagerData().withLevel(5));
		villager.setVillagerXp(VillagerData.getMinXpPerLevel(5));
	}

	private static boolean restockMerchantOffers(AbstractVillager merchant) {
		MerchantOffers offers = merchant.getOffers();
		boolean changed = false;
		for (int i = 0, n = offers.size(); i < n; i++) {
			MerchantOffer offer = offers.get(i);
			if (offer.getUses() > 0 || offer.getDemand() > 0) {
				offer.resetUses();
				((TradeOfferAccessor) offer).void$setDemandBonus(0);
				changed = true;
			}
		}
		return changed;
	}

	private static boolean applyOneEmeraldDiscount(Villager villager, ServerPlayer player) {
		UUID uuid = player.getUUID();
		GossipContainer gossips = villager.getGossips();
		for (GossipType gt : GossipType.values()) {
			if (gt.weight < 0) {
				gossips.remove(uuid, gt);
			} else if ("major_positive".equals(gt.id) || "minor_positive".equals(gt.id)) {
				gossips.add(uuid, gt, 100);
			}
		}
		((VillagerEntityAccessor) villager).void$invokePrepareOffersFor(player);
		return forceOffersToOneEmerald(villager.getOffers());
	}

	private static boolean forceOffersToOneEmerald(MerchantOffers offers) {
		boolean changed = false;
		for (int i = 0, n = offers.size(); i < n; i++) {
			MerchantOffer offer = offers.get(i);
			((TradeOfferAccessor) offer).void$setDemandBonus(0);
			ItemStack orig = offer.getBaseCostA();
			if (!orig.isEmpty() && orig.getCount() > 1) {
				int targetSpecial = -(orig.getCount() - 1);
				if (offer.getSpecialPriceDiff() != targetSpecial) {
					offer.setSpecialPriceDiff(targetSpecial);
					changed = true;
				}
			}
		}
		return changed;
	}

	private static boolean hasBookOffer(MerchantOffers offers, Holder<Enchantment> targetEnch, int minLv) {
		for (int i = 0, n = offers.size(); i < n; i++) {
			ItemStack sell = offers.get(i).getResult();
			if (sell.is(Items.ENCHANTED_BOOK)) {
				ItemEnchantments comp = sell.getOrDefault(
						DataComponents.STORED_ENCHANTMENTS,
						ItemEnchantments.EMPTY
				);
				if (comp.getLevel(targetEnch) >= minLv) {
					return true;
				}
			}
		}
		return false;
	}

	private static void syncIfCurrentlyOpen(ServerPlayer player, AbstractVillager target) {
		if (player.containerMenu instanceof MerchantMenu msh) {
			Merchant open = ((MerchantScreenHandlerAccessor) msh).void$getMerchant();
			if (open == target) {
				syncOpenMerchantScreen(player, msh, open);
			}
		}
	}

	private static void syncOpenMerchantScreen(ServerPlayer player, MerchantMenu msh, Merchant merchant) {
		MerchantOffers offers = merchant.getOffers();
		msh.setOffers(offers);
		int level = 1;
		if (merchant instanceof Villager v) {
			level = v.getVillagerData().level();
		}
		player.sendMerchantOffers(
				msh.containerId,
				offers,
				level,
				merchant.getVillagerXp(),
				merchant.showProgressBar(),
				merchant.canRestock()
		);
	}

	private static String getProfessionPath(VillagerData data) {
		Identifier id = BuiltInRegistries.VILLAGER_PROFESSION.getKey(data.profession().value());
		return id == null ? "none" : id.getPath();
	}

	private static Holder<VillagerProfession> resolveProfessionEntry(String path) {
		return BuiltInRegistries.VILLAGER_PROFESSION.get(Identifier.withDefaultNamespace(path)).orElse(null);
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

	private static String describeTopTrade(AbstractVillager me) {
		MerchantOffers offers = me.getOffers();
		if (offers.isEmpty()) {
			return "No trades";
		}
		// Prefer showing an Enchanted Book trade if the villager has one
		for (int i = 0, n = offers.size(); i < n; i++) {
			MerchantOffer o = offers.get(i);
			ItemStack sell = o.getResult();
			if (sell.is(Items.ENCHANTED_BOOK)) {
				ItemEnchantments comp = sell.getOrDefault(
						DataComponents.STORED_ENCHANTMENTS,
						ItemEnchantments.EMPTY
				);
				for (Holder<Enchantment> entry : comp.keySet()) {
					int lv = comp.getLevel(entry);
					int price = o.getCostA().getCount();
					return Enchantment.getFullname(entry, lv).getString() + " (" + price + "💎)";
				}
			}
		}
		MerchantOffer first = offers.get(0);
		return first.getResult().getHoverName().getString() + " (" + first.getCostA().getCount() + ")";
	}

	private static void playVillagerChime(ServerLevel world, Entity target, float pitch) {
		world.playSound(null, target.getX(), target.getY(), target.getZ(),
				SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.PLAYERS, 0.85F, pitch);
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
