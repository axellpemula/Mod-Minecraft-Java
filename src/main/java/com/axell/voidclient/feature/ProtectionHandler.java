package com.axell.voidclient.feature;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import com.axell.voidclient.compat.McCompat;
import com.axell.voidclient.state.PlayerProfile;
import com.axell.voidclient.state.VoidStateManager;

import net.fabricmc.fabric.api.entity.event.v1.ServerLivingEntityEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.advancements.CriteriaTriggers;
import net.minecraft.core.Holder;
import net.minecraft.core.NonNullList;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityEvent;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

public final class ProtectionHandler {
	private ProtectionHandler() {
	}

	public static void register() {
		// 1. Immortal Mode, Return by Death Grace Shield & Wheel of Adaptation 100% Nullification
		ServerLivingEntityEvents.ALLOW_DAMAGE.register((entity, source, amount) -> {
			if (entity instanceof ServerPlayer player) {
				PlayerProfile profile = VoidStateManager.getProfile(player);
				if (profile.immortal || ReturnByDeathFeature.isProtectedOrRewinding(player)) {
					player.setRemainingFireTicks(0);
					player.fallDistance = 0.0;
					return false;
				}
				if (AdaptationFeature.shouldNullifyIncomingHit(player, source, amount)) {
					return false;
				}
			}
			return true;
		});

		// 2. Lethal Hit Priority Chain:
		//    (A) Immortal / Active Rewind Grace
		//    (B) Held Totem in Offhand or Mainhand (even when Auto-Totem is OFF -> let vanilla tryUseTotem pop it first!)
		//    (C) Auto-Totem from anywhere in inventory (when Auto-Totem is ON)
		//    (D) Wheel of Adaptation Divine Undying Recovery (when Wheel is equipped & Undying is ready)
		//    (E) Return by Death (True 60s Chrono Rewind when no Totem/Wheel saved the player!)
		ServerLivingEntityEvents.ALLOW_DEATH.register((entity, source, amount) -> {
			if (!(entity instanceof ServerPlayer player)) {
				return true;
			}
			PlayerProfile profile = VoidStateManager.getProfile(player);
			if (profile.immortal || ReturnByDeathFeature.isProtectedOrRewinding(player)) {
				player.setHealth(profile.immortal ? player.getMaxHealth() : Math.max(1.0F, player.getHealth()));
				return false;
			}

			boolean canUseTotemAgainstSource = !source.is(DamageTypeTags.BYPASSES_INVULNERABILITY);
			boolean holdingTotemInHand = player.getOffhandItem().is(Items.TOTEM_OF_UNDYING)
					|| player.getMainHandItem().is(Items.TOTEM_OF_UNDYING);

			// Priority 1: If player is holding a Totem in Offhand/Mainhand against normal lethal damage,
			// return true so vanilla LivingEntity#tryUseTotem consumes & pops that held Totem first!
			if (canUseTotemAgainstSource && holdingTotemInHand) {
				return true;
			}

			// Priority 2: Auto-Totem (searches entire inventory)
			if (profile.autoTotem && (canUseTotemAgainstSource || player.getY() < McCompat.world(player).getMinY() - 64)) {
				ItemStack consumed = consumeOneTotem(player);
				if (!consumed.isEmpty()) {
					applyVanillaTotemPop(player, consumed);
					if (profile.autoTotemOffhand) {
						refillOffhandTotem(player);
					}
					int remaining = countTotems(player);
					player.displayClientMessage(
							Component.literal("✦ Auto-Totem ")
									.withStyle(ChatFormatting.GOLD)
									.append(Component.literal("saved your life! (" + remaining + " left)").withStyle(ChatFormatting.YELLOW)),
							true
					);
					return false;
				}
			}

			// Priority 3: Wheel of Adaptation Divine Undying Spin
			if (AdaptationFeature.tryTriggerWheelUndying(player, source, amount)) {
				return false;
			}

			// Priority 4: Return by Death (Chrono Rewind to 1 minute ago!)
			if (profile.returnByDeath && ReturnByDeathFeature.tryTriggerReturnByDeath(player, source)) {
				return false;
			}

			// Real player death -> apply Keep-on-Death / Drop-Wheel policy
			AdaptationFeature.onRealPlayerDeath(player);
			return true;
		});

		// 3. Per-tick upkeep: Immortal full-restore + Auto-Totem Offhand Refill & Panic Low-HP Saver
		ServerTickEvents.END_SERVER_TICK.register(ProtectionHandler::onServerTick);
	}

	private static void onServerTick(MinecraftServer server) {
		int tick = server.getTickCount();
		for (ServerPlayer player : server.getPlayerList().getPlayers()) {
			if (!player.isAlive() || player.isSpectator()) continue;
			PlayerProfile profile = VoidStateManager.getProfile(player);

			if (profile.immortal) {
				if (player.getHealth() < player.getMaxHealth()) {
					player.setHealth(player.getMaxHealth());
				}
				player.setRemainingFireTicks(0);
				player.setAirSupply(player.getMaxAirSupply());
				player.fallDistance = 0.0;
				if (tick % 10 == 0) {
					if (player.getFoodData().getFoodLevel() < 20) {
						player.getFoodData().setFoodLevel(20);
						player.getFoodData().setSaturation(20.0F);
					}
					clearHarmfulEffects(player);
				}
				// Rescue from void if falling deep below world bottom
				ServerLevel sw = McCompat.world(player);
				if (player.getY() < sw.getMinY() - 32) {
					player.teleportTo(
							sw,
							player.getX(),
							sw.getMaxY() + 2,
							player.getZ(),
							Set.of(),
							player.getYRot(),
							player.getXRot(),
							false
					);
				}
			}

			if (profile.autoTotem && !ReturnByDeathFeature.isRewinding(player.getUUID())) {
				if (profile.autoTotemOffhand && tick % 5 == 0) {
					refillOffhandTotem(player);
				}
				if (profile.panicSaver && player.getHealth() > 0.0F && player.getHealth() <= profile.panicHpThreshold) {
					if (!player.hasEffect(MobEffects.REGENERATION) || player.getAbsorptionAmount() <= 1.0F) {
						ItemStack consumed = consumeOneTotem(player);
						if (!consumed.isEmpty()) {
							applyVanillaTotemPop(player, consumed);
							if (profile.autoTotemOffhand) {
								refillOffhandTotem(player);
							}
							int remaining = countTotems(player);
							player.displayClientMessage(
									Component.literal("✦ Panic Totem ")
											.withStyle(ChatFormatting.RED)
											.append(Component.literal("triggered at low HP! (" + remaining + " left)").withStyle(ChatFormatting.GRAY)),
									true
							);
						}
					}
				}
			}
		}
	}

	public static void clearHarmfulEffects(ServerPlayer player) {
		List<Holder<net.minecraft.world.effect.MobEffect>> toRemove = new ArrayList<>();
		for (MobEffectInstance inst : player.getActiveEffects()) {
			if (inst.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
				toRemove.add(inst.getEffect());
			}
		}
		for (var effect : toRemove) {
			player.removeEffect(effect);
		}
	}

	private static void applyVanillaTotemPop(ServerPlayer player, ItemStack totemCopy) {
		player.awardStat(Stats.ITEM_USED.get(Items.TOTEM_OF_UNDYING));
		CriteriaTriggers.USED_TOTEM.trigger(player, totemCopy);

		player.setHealth(Math.max(player.getHealth(), 4.0F));
		player.removeAllEffects();
		player.addEffect(new MobEffectInstance(MobEffects.REGENERATION, 900, 1));
		player.addEffect(new MobEffectInstance(MobEffects.ABSORPTION, 100, 1));
		player.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 800, 0));
		player.addEffect(new MobEffectInstance(MobEffects.RESISTANCE, 60, 1));
		player.setRemainingFireTicks(0);
		player.fallDistance = 0.0;

		ServerLevel world = McCompat.world(player);
		world.broadcastEntityEvent(player, EntityEvent.PROTECTED_FROM_DEATH);
		world.playSound(
				null,
				player.getX(),
				player.getY(),
				player.getZ(),
				SoundEvents.TOTEM_USE,
				SoundSource.PLAYERS,
				1.0F,
				1.0F
		);
	}

	public static void refillOffhandTotem(ServerPlayer player) {
		Inventory inv = player.getInventory();
		ItemStack offhand = inv.getItem(Inventory.SLOT_OFFHAND);
		if (!offhand.isEmpty()) {
			return;
		}
		NonNullList<ItemStack> main = inv.getNonEquipmentItems();
		// Prefer non-selected main inventory slots first so we don't steal active hotbar weapon unless needed
		for (int i = 9; i < main.size(); i++) {
			ItemStack stack = main.get(i);
			if (stack.is(Items.TOTEM_OF_UNDYING)) {
				inv.setItem(Inventory.SLOT_OFFHAND, stack.split(1));
				return;
			}
		}
		int selected = McCompat.selectedSlot(inv);
		for (int i = 0; i < 9; i++) {
			if (i == selected) continue;
			ItemStack stack = main.get(i);
			if (stack.is(Items.TOTEM_OF_UNDYING)) {
				inv.setItem(Inventory.SLOT_OFFHAND, stack.split(1));
				return;
			}
		}
	}

	private static ItemStack consumeOneTotem(ServerPlayer player) {
		Inventory inv = player.getInventory();
		ItemStack offhand = inv.getItem(Inventory.SLOT_OFFHAND);
		if (offhand.is(Items.TOTEM_OF_UNDYING)) {
			ItemStack copy = offhand.copyWithCount(1);
			offhand.shrink(1);
			return copy;
		}
		NonNullList<ItemStack> main = inv.getNonEquipmentItems();
		for (int i = 0; i < main.size(); i++) {
			ItemStack stack = main.get(i);
			if (stack.is(Items.TOTEM_OF_UNDYING)) {
				ItemStack copy = stack.copyWithCount(1);
				stack.shrink(1);
				return copy;
			}
		}
		return ItemStack.EMPTY;
	}

	public static int countTotems(Player player) {
		int total = 0;
		Inventory inv = player.getInventory();
		ItemStack off = inv.getItem(Inventory.SLOT_OFFHAND);
		if (off.is(Items.TOTEM_OF_UNDYING)) {
			total += off.getCount();
		}
		for (ItemStack s : inv.getNonEquipmentItems()) {
			if (s.is(Items.TOTEM_OF_UNDYING)) {
				total += s.getCount();
			}
		}
		return total;
	}
}
