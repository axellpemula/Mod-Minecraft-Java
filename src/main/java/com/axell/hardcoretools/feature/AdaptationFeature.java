package com.axell.hardcoretools.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.UUID;

import com.axell.hardcoretools.item.HardcoreItems;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.axell.hardcoretools.sound.HardcoreSounds;
import com.axell.hardcoretools.state.HardcoreStateManager;
import com.axell.hardcoretools.state.PlayerProfile;

import net.fabricmc.fabric.api.entity.event.v1.ServerPlayerEvents;
import net.fabricmc.fabric.api.event.lifecycle.v1.ServerTickEvents;
import net.minecraft.entity.Entity;
import net.minecraft.entity.ItemEntity;
import net.minecraft.entity.LivingEntity;
import net.minecraft.entity.attribute.EntityAttributeInstance;
import net.minecraft.entity.attribute.EntityAttributes;
import net.minecraft.entity.damage.DamageSource;
import net.minecraft.entity.effect.StatusEffect;
import net.minecraft.entity.effect.StatusEffectCategory;
import net.minecraft.entity.effect.StatusEffectInstance;
import net.minecraft.entity.effect.StatusEffects;
import net.minecraft.entity.player.PlayerInventory;
import net.minecraft.entity.projectile.ProjectileEntity;
import net.minecraft.item.ItemStack;
import net.minecraft.registry.Registries;
import net.minecraft.registry.entry.RegistryEntry;
import net.minecraft.registry.tag.DamageTypeTags;
import net.minecraft.screen.ScreenHandler;
import net.minecraft.screen.slot.Slot;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.network.ServerPlayerEntity;
import net.minecraft.server.world.ServerWorld;
import net.minecraft.sound.SoundCategory;
import net.minecraft.sound.SoundEvent;
import net.minecraft.util.Hand;
import net.minecraft.util.Identifier;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;

public final class AdaptationFeature {
	public static final int MODE_DEFENSE = 0;
	public static final int MODE_BALANCE = 1;
	public static final int MODE_ATTACK = 2;

	public static final int ANIM_NONE = 0;
	public static final int ANIM_STEP_45 = 1;
	public static final int ANIM_FULL_360 = 2;
	public static final int ANIM_RAPID_720 = 3;
	public static final int ANIM_NULLIFY_PULSE = 4;

	public static final String[] TIER_NAMES = {
			"Simple", "Basic", "Moderate", "Advanced",
			"Complex", "Vast", "Absolute", "Fundamental"
	};

	private static final int UNDYING_COOLDOWN_TICKS = 20 * 90; // 90s cooldown

	// Rate-limiting per player so rapid multi-tick fire/lava/poison hits feel crisp without sound spam
	private static final Map<UUID, Map<String, Long>> LAST_SPIN_TICK = new HashMap<>();
	private static final Map<UUID, Long> LAST_NULLIFY_FX_TICK = new HashMap<>();
	private static final Map<UUID, Long> LAST_HEAL_TICK = new HashMap<>();
	private static final Map<UUID, Long> LAST_ATTACK_SPIN_TICK = new HashMap<>();
	private static final Map<UUID, Map<String, Long>> LAST_ENGAGED_TICK = new HashMap<>();

	public record ThreatDescriptor(String key, String category, String label, int needed, int tierIndex) {
	}

	private AdaptationFeature() {
	}

	public static void register() {
		ServerTickEvents.END_SERVER_TICK.register(AdaptationFeature::onServerTick);
		ServerPlayerEvents.AFTER_RESPAWN.register((oldPlayer, newPlayer, alive) -> {
			MinecraftServer server = newPlayer.getEntityWorld().getServer();
			if (server != null) {
				server.execute(() -> {
					broadcastAllEquippedWheelsTo(server, newPlayer);
					broadcastPlayerWheelState(newPlayer, ANIM_NONE);
					HardcoreNetworking.sendSyncState(newPlayer, "", true);
				});
			}
		});
	}

	public static void syncOnPlayerJoin(MinecraftServer server, ServerPlayerEntity joined) {
		broadcastAllEquippedWheelsTo(server, joined);
		broadcastPlayerWheelState(joined, ANIM_NONE);
	}

	public static void onPlayerDisconnect(UUID uuid) {
		LAST_SPIN_TICK.remove(uuid);
		LAST_NULLIFY_FX_TICK.remove(uuid);
		LAST_HEAL_TICK.remove(uuid);
		LAST_ATTACK_SPIN_TICK.remove(uuid);
		LAST_ENGAGED_TICK.remove(uuid);
	}

	// =========================================================================
	// 1. Head Pop-out Sub-Slot & Equip / Unequip Management
	// =========================================================================

	public static boolean equipFromHand(ServerPlayerEntity player, Hand hand) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;
		ItemStack held = player.getStackInHand(hand);
		if (!held.isOf(HardcoreItems.WHEEL_OF_ADAPTATION)) {
			return false;
		}
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (profile.wheelEquipped) {
			// Cycle adaptation mode cleanly when right-clicking a spare wheel while already equipped
			profile.adaptationMode = (profile.adaptationMode + 1) % 3;
			HardcoreStateManager.save(server);
			playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.75F, 1.08F);
			broadcastPlayerWheelState(player, ANIM_STEP_45);
			HardcoreNetworking.sendSyncState(player, "", true);
			return true;
		}
		if (!player.isCreative()) {
			held.decrement(1);
		}
		profile.wheelEquipped = true;
		profile.totalWheelSteps += 8;
		HardcoreStateManager.save(server);
		playWheelSound(player, HardcoreSounds.WHEEL_FIRST, 0.85F, 1.0F);
		broadcastPlayerWheelState(player, ANIM_FULL_360);
		HardcoreNetworking.sendSyncState(player, "", true);
		return true;
	}

	public static void handleHeadSubSlotClick(ServerPlayerEntity player, int button, boolean shiftClick) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return;
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		ScreenHandler handler = player.currentScreenHandler;
		if (handler == null) return;

		if (shiftClick) {
			if (profile.wheelEquipped) {
				ItemStack wheelStack = new ItemStack(HardcoreItems.WHEEL_OF_ADAPTATION);
				if (!player.getInventory().insertStack(wheelStack)) {
					ItemEntity drop = player.dropItem(wheelStack, false);
					if (drop != null) drop.resetPickupDelay();
				}
				profile.wheelEquipped = false;
				HardcoreStateManager.save(server);
				handler.syncState();
				broadcastPlayerWheelState(player, ANIM_NONE);
				HardcoreNetworking.sendSyncState(player, "", true);
			}
			return;
		}

		if (button != 0 && button != 1) {
			return;
		}

		ItemStack cursor = handler.getCursorStack();
		if (!profile.wheelEquipped) {
			if (cursor.isOf(HardcoreItems.WHEEL_OF_ADAPTATION)) {
				cursor.decrement(1);
				handler.setCursorStack(cursor.isEmpty() ? ItemStack.EMPTY : cursor);
				profile.wheelEquipped = true;
				profile.totalWheelSteps += 8;
				HardcoreStateManager.save(server);
				handler.syncState();
				playWheelSound(player, HardcoreSounds.WHEEL_FIRST, 0.85F, 1.0F);
				broadcastPlayerWheelState(player, ANIM_FULL_360);
				HardcoreNetworking.sendSyncState(player, "", true);
			}
		} else {
			if (cursor.isEmpty()) {
				handler.setCursorStack(new ItemStack(HardcoreItems.WHEEL_OF_ADAPTATION));
				profile.wheelEquipped = false;
				HardcoreStateManager.save(server);
				handler.syncState();
				broadcastPlayerWheelState(player, ANIM_NONE);
				HardcoreNetworking.sendSyncState(player, "", true);
			}
		}
	}

	public static boolean handleShiftEquipFromSlot(ServerPlayerEntity player, int slotIndex) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (profile.wheelEquipped) return false;

		ScreenHandler handler = player.currentScreenHandler;
		if (handler == null || slotIndex < 0 || slotIndex >= handler.slots.size()) {
			return false;
		}
		Slot slot = handler.slots.get(slotIndex);
		ItemStack stack = slot.getStack();
		if (!stack.isOf(HardcoreItems.WHEEL_OF_ADAPTATION)) {
			return false;
		}
		stack.decrement(1);
		slot.setStack(stack.isEmpty() ? ItemStack.EMPTY : stack);
		slot.markDirty();
		profile.wheelEquipped = true;
		profile.totalWheelSteps += 8;
		HardcoreStateManager.save(server);
		handler.syncState();
		playWheelSound(player, HardcoreSounds.WHEEL_FIRST, 0.85F, 1.0F);
		broadcastPlayerWheelState(player, ANIM_FULL_360);
		HardcoreNetworking.sendSyncState(player, "", true);
		return true;
	}

	public static String toggleEquipFromDashboard(ServerPlayerEntity player) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return "";
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (profile.wheelEquipped) {
			ItemStack wheelStack = new ItemStack(HardcoreItems.WHEEL_OF_ADAPTATION);
			if (!player.getInventory().insertStack(wheelStack)) {
				ItemEntity drop = player.dropItem(wheelStack, false);
				if (drop != null) drop.resetPickupDelay();
			}
			profile.wheelEquipped = false;
			HardcoreStateManager.save(server);
			broadcastPlayerWheelState(player, ANIM_NONE);
			return "Wheel unequipped to Inventory.";
		} else {
			// Consume from inventory if player carries one; if in Creative or claiming via tools, equip cleanly
			PlayerInventory inv = player.getInventory();
			boolean consumed = false;
			for (int i = 0; i < inv.size(); i++) {
				ItemStack st = inv.getStack(i);
				if (st.isOf(HardcoreItems.WHEEL_OF_ADAPTATION)) {
					st.decrement(1);
					if (st.isEmpty()) inv.setStack(i, ItemStack.EMPTY);
					consumed = true;
					break;
				}
			}
			if (!consumed && !HardcoreStateManager.canUseTools(player)) {
				return "Craft or hold Wheel of Adaptation first.";
			}
			profile.wheelEquipped = true;
			profile.totalWheelSteps += 8;
			HardcoreStateManager.save(server);
			playWheelSound(player, HardcoreSounds.WHEEL_FIRST, 0.85F, 1.0F);
			broadcastPlayerWheelState(player, ANIM_FULL_360);
			return "Wheel equipped in Head Sub-Slot!";
		}
	}

	public static String claimWheelItem(ServerPlayerEntity player) {
		ItemStack stack = new ItemStack(HardcoreItems.WHEEL_OF_ADAPTATION);
		if (!player.getInventory().insertStack(stack)) {
			ItemEntity drop = player.dropItem(stack, false);
			if (drop != null) drop.resetPickupDelay();
		}
		playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.75F, 1.12F);
		return "Claimed Wheel of Adaptation!";
	}

	public static void onRealPlayerDeath(ServerPlayerEntity player) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return;
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.wheelEquipped) return;

		if (!profile.wheelKeepOnDeath) {
			ItemEntity dropped = player.dropItem(new ItemStack(HardcoreItems.WHEEL_OF_ADAPTATION), true, false);
			if (dropped != null) {
				dropped.setGlowing(true);
			}
			profile.wheelEquipped = false;
			profile.adaptations.removeIf(a -> !a.locked);
			profile.attackAdaptations.removeIf(a -> !a.locked);
			HardcoreStateManager.save(server);
			broadcastPlayerWheelState(player, ANIM_NONE);
		}
	}

	// =========================================================================
	// 2. Universal Dynamic Phenomenon Classifier (Vanilla + All External Mods!)
	// =========================================================================

	public static ThreatDescriptor classifyThreat(DamageSource source, float incomingAmount) {
		if (source == null) {
			return null;
		}
		if (source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return null;
		}

		// A. Projectile Threat (Vanilla & Modded Projectiles: Arrows, Tridents, Spell Bolts, Bullets, Dragon Fireballs)
		Entity direct = source.getSource();
		if (direct instanceof ProjectileEntity proj) {
			Identifier projId = Registries.ENTITY_TYPE.getId(proj.getType());
			String key = "proj:" + projId.toString();
			String label = proj.getType().getName().getString();
			if (label == null || label.isBlank()) {
				label = prettifyPath(projId.getPath());
			}
			double speed = proj.getVelocity().length();
			double power = incomingAmount * 4.2 + speed * 5.0;
			if (source.getAttacker() instanceof LivingEntity shooter) {
				power += Math.min(120.0, shooter.getMaxHealth() * 0.22);
			}
			int tierIdx = powerToTierIndex(power, 1, 6);
			return new ThreatDescriptor(key, "proj", label, tierIdx + 1, tierIdx);
		}

		// B. Living Entity Threat (100% Dynamic: Vanilla Mobs + ANY External Modded Mob/Boss!)
		Entity attackerEntity = source.getAttacker();
		if (attackerEntity instanceof LivingEntity attacker) {
			Identifier mobId = Registries.ENTITY_TYPE.getId(attacker.getType());
			String key = "mob:" + mobId.toString();
			String label = attacker.getType().getName().getString();
			if (label == null || label.isBlank()) {
				label = prettifyPath(mobId.getPath());
			}

			double maxHp = Math.max(1.0, attacker.getMaxHealth());
			EntityAttributeInstance atkAttr = attacker.getAttributeInstance(EntityAttributes.ATTACK_DAMAGE);
			double baseAtk = (atkAttr != null) ? atkAttr.getValue() : Math.max(2.0, incomingAmount);
			double effectiveAtk = Math.max(baseAtk, incomingAmount);
			double armor = Math.max(0.0, attacker.getArmor());

			// Dynamic Power Score across all vanilla & modded creatures:
			// Critter (~12) -> 1 | Zombie (~24) -> 2 | Creeper/Blaze (~38) -> 3 | Enderman/Brute (~62) -> 4
			// Ravager/Elder Guardian (~110) -> 5 | Mini-Boss (~200) -> 6 | Wither/Dragon (~350) -> 7 | Warden/Cataclysm Boss (450+) -> 8
			double powerScore = maxHp * 0.45 + effectiveAtk * 4.5 + armor * 1.25;
			int tierIdx = powerToTierIndex(powerScore, 0, 7);
			return new ThreatDescriptor(key, "mob", label, tierIdx + 1, tierIdx);
		}

		// C. Environmental / Elemental / Magic / Modded DamageType Threat
		Identifier dmgId = source.getTypeRegistryEntry()
				.getKey()
				.map(k -> k.getValue())
				.orElseGet(() -> Identifier.ofVanilla("generic"));
		String path = dmgId.getPath();
		String key = "env:" + dmgId.toString();
		String label = prettifyDamageName(dmgId);

		int tierIdx;
		if (path.contains("sonic_boom")) {
			tierIdx = 6; // 7 spins (Absolute)
		} else if (path.contains("explosion") || path.contains("lightning") || path.contains("dragon_breath")) {
			tierIdx = 4; // 5 spins (Complex)
		} else if (path.contains("magic") || path.contains("wither") || path.contains("thorns") || path.contains("laser")) {
			tierIdx = 3; // 4 spins (Advanced)
		} else if (path.contains("lava") || path.contains("fire") || path.contains("hot_floor")
				|| path.contains("drown") || path.contains("freeze") || path.contains("in_wall") || path.contains("cramming")) {
			tierIdx = 2; // 3 spins (Moderate)
		} else if (path.contains("fall") || path.contains("cactus") || path.contains("berry") || path.contains("stalagmite")) {
			tierIdx = 1; // 2 spins (Basic)
		} else {
			tierIdx = MathHelper.clamp(1 + Math.round(incomingAmount / 4.5F), 1, 6);
		}
		return new ThreatDescriptor(key, "env", label, tierIdx + 1, tierIdx);
	}

	private static int powerToTierIndex(double power, int minIdx, int maxIdx) {
		int idx;
		if (power < 16.0) idx = 0;       // 1 Spin  - Simple
		else if (power < 28.0) idx = 1;  // 2 Spins - Basic
		else if (power < 45.0) idx = 2;  // 3 Spins - Moderate
		else if (power < 75.0) idx = 3;  // 4 Spins - Advanced
		else if (power < 130.0) idx = 4; // 5 Spins - Complex
		else if (power < 240.0) idx = 5; // 6 Spins - Vast
		else if (power < 420.0) idx = 6; // 7 Spins - Absolute
		else idx = 7;                    // 8 Spins - Fundamental
		return MathHelper.clamp(idx, minIdx, maxIdx);
	}

	// =========================================================================
	// 3. Incoming Hit Nullification, Progressive Mitigation & Tier II Evolution
	// =========================================================================

	/**
	 * Called from ALLOW_DAMAGE: returns true if the hit is 100% NULLIFIED by an already-Adapted phenomenon!
	 */
	public static boolean shouldNullifyIncomingHit(ServerPlayerEntity player, DamageSource source, float amount) {
		if (amount <= 0.0F || player.isSpectator()) return false;
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;

		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.wheelEquipped) return false;

		ThreatDescriptor desc = classifyThreat(source, amount);
		if (desc == null) return false;

		PlayerProfile.AdaptationEntry entry = findAdaptation(profile, desc.key());
		if (entry == null || !entry.adapted) {
			return false;
		}

		// 100% Nullified! Extinguish fire & clear fall distance when relevant
		if (source.isIn(DamageTypeTags.IS_FIRE)) {
			player.setFireTicks(0);
		}
		if (source.isIn(DamageTypeTags.IS_FALL)) {
			player.fallDistance = 0.0;
		}

		long nowTick = server.getTicks();
		UUID uuid = player.getUuid();

		// Advance toward Tier II Evolution (Counter / Reflect / Absorb)
		boolean evolvedJustNow = false;
		if (!entry.evolved && profile.adaptationMode != MODE_ATTACK) {
			Map<String, Long> spinMap = LAST_SPIN_TICK.computeIfAbsent(uuid, k -> new HashMap<>());
			long cooldown = (profile.adaptationMode == MODE_DEFENSE) ? 20L : 28L;
			long lastSpin = spinMap.getOrDefault(entry.key, -9999L);
			if (nowTick - lastSpin >= cooldown) {
				spinMap.put(entry.key, nowTick);
				entry.evoTurns = Math.min(entry.evoNeeded, entry.evoTurns + 1);
				entry.updatedAt = System.currentTimeMillis();
				profile.totalWheelSteps += 1;
				if (entry.evoTurns >= entry.evoNeeded) {
					entry.evolved = true;
					evolvedJustNow = true;
					profile.totalWheelSteps += 7;
				}
				HardcoreStateManager.save(server);
				if (evolvedJustNow) {
					playWheelSound(player, HardcoreSounds.WHEEL_ADAPTED, 0.9F, 1.15F);
					broadcastPlayerWheelState(player, ANIM_FULL_360);
				} else {
					playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.65F, 1.06F);
					broadcastPlayerWheelState(player, ANIM_STEP_45);
				}
				HardcoreNetworking.sendSyncState(player, "", true);
			}
		}

		// Rate-limited Nullify sound + clean golden glow pulse on the 3D Wheel
		if (!evolvedJustNow) {
			long lastFx = LAST_NULLIFY_FX_TICK.getOrDefault(uuid, -9999L);
			if (nowTick - lastFx >= 16L) {
				LAST_NULLIFY_FX_TICK.put(uuid, nowTick);
				playWheelSound(player, HardcoreSounds.WHEEL_NULLIFY, 0.68F, 1.0F);
				broadcastPlayerWheelState(player, ANIM_NULLIFY_PULSE);
			}
		}

		// Execute Tier II Evolved Passive Counter / Reflect / Elemental Absorb!
		if (entry.evolved) {
			triggerEvolvedCounter(player, source, entry.category, amount, nowTick);
		}
		return true;
	}

	/**
	 * Called at HEAD of LivingEntity#damage when victim is a ServerPlayerEntity and hit was NOT 100% nullified yet.
	 * Applies progressive damage reduction (-20% .. -85%) and advances adaptation turns!
	 */
	public static float modifyIncomingDamageAndSpin(ServerPlayerEntity player, DamageSource source, float amount) {
		if (amount <= 0.0F || player.isSpectator()) return amount;
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return amount;

		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.wheelEquipped || profile.immortal || ReturnByDeathFeature.isProtectedOrRewinding(player)) {
			return amount;
		}

		ThreatDescriptor desc = classifyThreat(source, amount);
		if (desc == null) return amount;

		PlayerProfile.AdaptationEntry entry = findAdaptation(profile, desc.key());
		if (entry != null && entry.adapted) {
			return 0.0F;
		}

		// Apply progressive mitigation from turns already completed before this hit
		float reduced = amount;
		if (entry != null && entry.turns > 0) {
			float progress = MathHelper.clamp((float) entry.turns / (float) Math.max(1, entry.needed), 0.0F, 0.95F);
			float mitigation = progress * 0.85F;
			if (profile.adaptationMode == MODE_DEFENSE) {
				mitigation = Math.min(0.90F, mitigation + 0.10F);
			}
			reduced = Math.max(0.05F, amount * (1.0F - mitigation));
		} else if (profile.adaptationMode == MODE_DEFENSE) {
			reduced = amount * 0.88F;
		}

		// Advance wheel spin if spin cooldown has elapsed
		long nowTick = server.getTicks();
		UUID uuid = player.getUuid();
		LAST_ENGAGED_TICK.computeIfAbsent(uuid, k -> new HashMap<>()).put(desc.key(), nowTick);

		Map<String, Long> spinMap = LAST_SPIN_TICK.computeIfAbsent(uuid, k -> new HashMap<>());
		long spinCooldown = switch (profile.adaptationMode) {
			case MODE_DEFENSE -> 16L;
			case MODE_ATTACK -> 36L;
			default -> 24L;
		};
		long lastSpin = spinMap.getOrDefault(desc.key(), -9999L);
		if (nowTick - lastSpin >= spinCooldown) {
			spinMap.put(desc.key(), nowTick);
			advanceAdaptationTurn(server, player, profile, desc, 1);
		}

		return reduced;
	}

	private static void advanceAdaptationTurn(
			MinecraftServer server,
			ServerPlayerEntity player,
			PlayerProfile profile,
			ThreatDescriptor desc,
			int addTurns
	) {
		PlayerProfile.AdaptationEntry entry = findAdaptation(profile, desc.key());
		boolean isFirstDiscovery = false;
		if (entry == null) {
			if (!ensureAdaptationCapacity(profile)) {
				// All slots are locked by the player — cannot evict any locked slot
				return;
			}
			entry = new PlayerProfile.AdaptationEntry();
			entry.key = desc.key();
			entry.category = desc.category();
			entry.label = desc.label();
			entry.needed = desc.needed();
			entry.tierIndex = desc.tierIndex();
			entry.evoNeeded = Math.max(2, desc.needed());
			entry.turns = 0;
			entry.evoTurns = 0;
			entry.adapted = false;
			entry.evolved = false;
			entry.locked = false;
			profile.adaptations.add(entry);
			isFirstDiscovery = true;
		} else {
			// Keep label fresh if localized entity name became available
			if ((entry.label == null || entry.label.isBlank()) && desc.label() != null) {
				entry.label = desc.label();
			}
		}

		int prevTurns = entry.turns;
		entry.turns = Math.min(entry.needed, entry.turns + Math.max(1, addTurns));
		entry.updatedAt = System.currentTimeMillis();

		if (entry.turns >= entry.needed && !entry.adapted) {
			entry.adapted = true;
			profile.totalWheelSteps += 8;
			HardcoreStateManager.save(server);
			playWheelSound(player, HardcoreSounds.WHEEL_ADAPTED, 0.88F, 1.0F);
			broadcastPlayerWheelState(player, ANIM_FULL_360);
		} else if (entry.turns > prevTurns) {
			profile.totalWheelSteps += 1;
			HardcoreStateManager.save(server);
			if (isFirstDiscovery) {
				playWheelSound(player, HardcoreSounds.WHEEL_FIRST, 0.82F, 1.0F);
			} else {
				playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.72F, 1.0F);
			}
			broadcastPlayerWheelState(player, ANIM_STEP_45);
		}
		HardcoreNetworking.sendSyncState(player, "", true);
	}

	private static void triggerEvolvedCounter(
			ServerPlayerEntity player,
			DamageSource source,
			String category,
			float blockedAmount,
			long nowTick
	) {
		ServerWorld world = player.getEntityWorld();
		UUID uuid = player.getUuid();

		if ("proj".equals(category) && source.getSource() instanceof ProjectileEntity proj) {
			Vec3d vel = proj.getVelocity();
			Entity shooter = source.getAttacker();
			Vec3d reflectDir;
			if (shooter != null && shooter != player) {
				reflectDir = shooter.getEyePos().subtract(proj.getEntityPos()).normalize();
			} else if (vel.lengthSquared() > 1.0E-4) {
				reflectDir = vel.negate().normalize();
			} else {
				reflectDir = player.getRotationVec(1.0F);
			}
			double speed = Math.max(1.4, vel.length() * 1.55);
			proj.setOwner(player);
			proj.setVelocity(reflectDir.multiply(speed));
			proj.velocityDirty = true;
			return;
		}

		if ("mob".equals(category) && source.getAttacker() instanceof LivingEntity attacker && attacker != player && attacker.isAlive()) {
			Vec3d push = attacker.getEntityPos().subtract(player.getEntityPos());
			double horiz = Math.hypot(push.x, push.z);
			if (horiz > 1.0E-4) {
				attacker.takeKnockback(0.85, -push.x / horiz, -push.z / horiz);
			}
			float counterDmg = Math.min(18.0F, Math.max(3.0F, blockedAmount * 0.35F));
			attacker.damage(world, world.getDamageSources().thorns(player), counterDmg);
			return;
		}

		if ("env".equals(category)) {
			long lastHeal = LAST_HEAL_TICK.getOrDefault(uuid, -9999L);
			if (nowTick - lastHeal >= 35L && player.getHealth() < player.getMaxHealth()) {
				LAST_HEAL_TICK.put(uuid, nowTick);
				float healAmt = Math.min(3.0F, Math.max(1.0F, blockedAmount * 0.25F));
				player.heal(healAmt);
				playWheelSound(player, HardcoreSounds.WHEEL_HEAL, 0.55F, 1.05F);
			}
		}
	}

	// =========================================================================
	// 4. Divine Undying Emergency Recovery (Lethal Hit Save + Instant Spin)
	// =========================================================================

	public static boolean tryTriggerWheelUndying(ServerPlayerEntity player, DamageSource source, float fatalAmount) {
		if (source != null && source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return false;
		}
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;

		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.wheelEquipped || !profile.wheelUndyingEnabled) {
			return false;
		}

		long nowTick = server.getTicks();
		if (nowTick < profile.wheelUndyingReadyTick) {
			return false;
		}

		profile.wheelUndyingReadyTick = nowTick + UNDYING_COOLDOWN_TICKS;
		player.setHealth(Math.max(4.0F, player.getMaxHealth() * 0.35F));
		player.setFireTicks(0);
		player.fallDistance = 0.0;
		ProtectionHandler.clearHarmfulEffects(player);
		player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 200, 1, false, false, true));
		player.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 160, 1, false, false, true));
		player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, 60, 1, false, false, true));

		ThreatDescriptor desc = classifyThreat(source, fatalAmount);
		if (desc != null) {
			advanceAdaptationTurn(server, player, profile, desc, 2);
		}
		profile.totalWheelSteps += 16;
		HardcoreStateManager.save(server);

		playWheelSound(player, HardcoreSounds.WHEEL_UNDYING, 0.85F, 1.0F);
		playWheelSound(player, HardcoreSounds.WHEEL_FAST, 0.82F, 1.0F);
		broadcastPlayerWheelState(player, ANIM_RAPID_720);
		HardcoreNetworking.sendSyncState(player, "", true);
		return true;
	}

	// =========================================================================
	// 5. Offensive Attack Adaptation (Armor & Resistance Pierce)
	// =========================================================================

	public static float modifyOutgoingAttackDamage(
			ServerPlayerEntity attacker,
			LivingEntity target,
			DamageSource source,
			float baseAmount
	) {
		if (baseAmount <= 0.0F || target == attacker || !target.isAlive()) {
			return baseAmount;
		}
		MinecraftServer server = attacker.getEntityWorld().getServer();
		if (server == null) return baseAmount;

		PlayerProfile profile = HardcoreStateManager.getProfile(attacker);
		if (!profile.wheelEquipped || profile.adaptationMode == MODE_DEFENSE) {
			return baseAmount;
		}

		Identifier targetId = Registries.ENTITY_TYPE.getId(target.getType());
		String key = "mob:" + targetId.toString();
		String label = target.getType().getName().getString();
		if (label == null || label.isBlank()) {
			label = prettifyPath(targetId.getPath());
		}

		PlayerProfile.AttackAdaptEntry atkEntry = null;
		for (PlayerProfile.AttackAdaptEntry e : profile.attackAdaptations) {
			if (key.equals(e.key)) {
				atkEntry = e;
				break;
			}
		}

		long nowTick = server.getTicks();
		UUID uuid = attacker.getUuid();
		long lastAtkSpin = LAST_ATTACK_SPIN_TICK.getOrDefault(uuid, -9999L);
		int gain = (profile.adaptationMode == MODE_ATTACK) ? 2 : 1;

		if (nowTick - lastAtkSpin >= 18L) {
			LAST_ATTACK_SPIN_TICK.put(uuid, nowTick);
			if (atkEntry == null) {
				if (profile.attackAdaptations.size() >= 16) {
					profile.attackAdaptations.stream()
							.filter(a -> !a.locked)
							.min(Comparator.comparingLong(a -> a.updatedAt))
							.ifPresent(oldest -> profile.attackAdaptations.remove(oldest));
				}
				if (profile.attackAdaptations.size() < 16) {
					atkEntry = new PlayerProfile.AttackAdaptEntry();
					atkEntry.key = key;
					atkEntry.label = label;
					atkEntry.hits = 0;
					profile.attackAdaptations.add(atkEntry);
				}
			}
			if (atkEntry != null && atkEntry.hits < 8) {
				int before = atkEntry.hits;
				atkEntry.hits = Math.min(8, atkEntry.hits + gain);
				atkEntry.updatedAt = System.currentTimeMillis();
				if (atkEntry.hits > before) {
					profile.totalWheelSteps += 1;
					HardcoreStateManager.save(server);
					if (atkEntry.hits == 8) {
						playWheelSound(attacker, HardcoreSounds.WHEEL_ADAPTED, 0.78F, 1.12F);
						broadcastPlayerWheelState(attacker, ANIM_FULL_360);
					} else {
						playWheelSound(attacker, HardcoreSounds.WHEEL_SPIN, 0.58F, 1.14F);
						broadcastPlayerWheelState(attacker, ANIM_STEP_45);
					}
					HardcoreNetworking.sendSyncState(attacker, "", true);
				}
			}
		}

		if (atkEntry == null || atkEntry.hits <= 0) {
			return baseAmount;
		}

		// Pierce up to 80% (Balance) or 88% (Attack) of target's Armor + Resistance mitigation!
		float maxPierce = (profile.adaptationMode == MODE_ATTACK) ? 0.88F : 0.80F;
		float pierceRatio = (atkEntry.hits / 8.0F) * maxPierce;

		// Estimate target's armor + Resistance absorption and compensate incoming raw damage cleanly
		float armor = Math.min(30.0F, Math.max(0.0F, target.getArmor()));
		float armorBlockFraction = Math.min(0.80F, armor * 0.032F);
		StatusEffectInstance res = target.getStatusEffect(StatusEffects.RESISTANCE);
		float resBlockFraction = (res != null) ? Math.min(0.80F, (res.getAmplifier() + 1) * 0.20F) : 0.0F;
		float remainingFactor = Math.max(0.15F, (1.0F - armorBlockFraction) * (1.0F - resBlockFraction));

		// Blend between normal unpierced hit (baseAmount) and defense-piercing hit (baseAmount / remainingFactor)
		float fullPiercedRaw = baseAmount / remainingFactor;
		float boosted = MathHelper.lerp(pierceRatio, baseAmount, fullPiercedRaw);
		if (profile.adaptationMode == MODE_ATTACK) {
			boosted *= (1.0F + 0.03F * atkEntry.hits); // Up to +24% adaptive strike bonus in Attack mode
		}
		return boosted;
	}

	// =========================================================================
	// 6. Server Tick: Harmful Effect Adaptation/Flip & Canon Ongoing Analysis
	// =========================================================================

	private static void onServerTick(MinecraftServer server) {
		int tick = server.getTicks();
		if (tick % 10 != 0) {
			return;
		}
		long nowTick = tick;

		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			if (!player.isAlive() || player.isSpectator()) continue;
			PlayerProfile profile = HardcoreStateManager.getProfile(player);
			if (!profile.wheelEquipped) continue;

			// A. Harmful Status Effect Adaptation (Supports ALL Vanilla + Modded Harmful Effects!)
			tickStatusEffectAdaptation(server, player, profile, nowTick);

			// B. Canon Mahoraga Post-Exposure Analysis:
			//    Phenomena currently being analysed (0 < turns < needed) that hit the player within the last 24s
			//    slowly click forward as the Wheel finishes deciphering the attack pattern!
			if (tick % 20 == 0 && profile.adaptationMode != MODE_ATTACK) {
				tickOngoingCombatAnalysis(server, player, profile, nowTick);
			}
		}
	}

	private static void tickStatusEffectAdaptation(
			MinecraftServer server,
			ServerPlayerEntity player,
			PlayerProfile profile,
			long nowTick
	) {
		List<StatusEffectInstance> activeHarmful = new ArrayList<>();
		for (StatusEffectInstance inst : player.getStatusEffects()) {
			RegistryEntry<StatusEffect> type = inst.getEffectType();
			if (type.value().getCategory() == StatusEffectCategory.HARMFUL) {
				activeHarmful.add(inst);
			}
		}
		if (activeHarmful.isEmpty()) {
			return;
		}

		UUID uuid = player.getUuid();
		Map<String, Long> spinMap = LAST_SPIN_TICK.computeIfAbsent(uuid, k -> new HashMap<>());
		boolean dirty = false;

		for (StatusEffectInstance inst : activeHarmful) {
			RegistryEntry<StatusEffect> effectEntry = inst.getEffectType();
			Identifier effId = Registries.STATUS_EFFECT.getId(effectEntry.value());
			if (effId == null) continue;

			String key = "effect:" + effId.toString();
			String label = effectEntry.value().getName().getString();
			if (label == null || label.isBlank()) {
				label = prettifyPath(effId.getPath());
			}
			int tierIdx = MathHelper.clamp(1 + inst.getAmplifier(), 1, 5);
			ThreatDescriptor desc = new ThreatDescriptor(key, "effect", label, tierIdx + 1, tierIdx);

			PlayerProfile.AdaptationEntry entry = findAdaptation(profile, key);
			if (entry != null && entry.adapted) {
				// Instantly purify the adapted debuff!
				player.removeStatusEffect(effectEntry);

				// Advance toward Evolved II or trigger Buff-Flip if already Evolved!
				long lastSpin = spinMap.getOrDefault(key, -9999L);
				if (!entry.evolved && profile.adaptationMode != MODE_ATTACK && nowTick - lastSpin >= 30L) {
					spinMap.put(key, nowTick);
					entry.evoTurns = Math.min(entry.evoNeeded, entry.evoTurns + 1);
					entry.updatedAt = System.currentTimeMillis();
					profile.totalWheelSteps += 1;
					if (entry.evoTurns >= entry.evoNeeded) {
						entry.evolved = true;
						profile.totalWheelSteps += 7;
						playWheelSound(player, HardcoreSounds.WHEEL_ADAPTED, 0.88F, 1.15F);
						broadcastPlayerWheelState(player, ANIM_FULL_360);
					} else {
						playWheelSound(player, HardcoreSounds.WHEEL_PURIFY, 0.65F, 1.05F);
						broadcastPlayerWheelState(player, ANIM_STEP_45);
					}
					dirty = true;
				} else {
					long lastFx = LAST_NULLIFY_FX_TICK.getOrDefault(uuid, -9999L);
					if (nowTick - lastFx >= 20L) {
						LAST_NULLIFY_FX_TICK.put(uuid, nowTick);
						playWheelSound(player, HardcoreSounds.WHEEL_PURIFY, 0.62F, 1.08F);
						broadcastPlayerWheelState(player, ANIM_NULLIFY_PULSE);
					}
				}

				if (entry.evolved) {
					applyFlippedBeneficialBuff(player, effId, inst.getAmplifier());
				}
			} else {
				long spinCd = (profile.adaptationMode == MODE_DEFENSE) ? 25L : 35L;
				long lastSpin = spinMap.getOrDefault(key, -9999L);
				if (nowTick - lastSpin >= spinCd) {
					spinMap.put(key, nowTick);
					advanceAdaptationTurn(server, player, profile, desc, 1);
					if (entry != null && entry.adapted) {
						player.removeStatusEffect(effectEntry);
					}
				}
			}
		}

		if (dirty) {
			HardcoreStateManager.save(server);
			HardcoreNetworking.sendSyncState(player, "", true);
		}
	}

	private static void applyFlippedBeneficialBuff(ServerPlayerEntity player, Identifier harmfulId, int amp) {
		String p = harmfulId.getPath();
		int buffAmp = Math.min(2, Math.max(0, amp));
		int dur = 160; // 8s clean buff without particle clutter (showParticles = false!)
		if (p.contains("poison") || p.contains("wither") || p.contains("bleed") || p.contains("venom") || p.contains("rot")) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, dur, buffAmp, false, false, true));
		} else if (p.contains("slow") || p.contains("freeze") || p.contains("stun") || p.contains("root")) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, dur, buffAmp, false, false, true));
		} else if (p.contains("fatigue") || p.contains("mining")) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.HASTE, dur, buffAmp, false, false, true));
		} else if (p.contains("weak")) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.STRENGTH, dur, buffAmp, false, false, true));
		} else if (p.contains("blind") || p.contains("dark")) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 260, 0, false, false, true));
		} else if (p.contains("hunger") || p.contains("nausea")) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.SATURATION, 10, 0, false, false, false));
		} else if (p.contains("levitation")) {
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOW_FALLING, dur, 0, false, false, true));
		} else {
			// Universal fallback for any custom modded curse/debuff!
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, dur, 0, false, false, true));
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 0, false, false, true));
		}
	}

	private static void tickOngoingCombatAnalysis(
			MinecraftServer server,
			ServerPlayerEntity player,
			PlayerProfile profile,
			long nowTick
	) {
		UUID uuid = player.getUuid();
		Map<String, Long> engagedMap = LAST_ENGAGED_TICK.get(uuid);
		if (engagedMap == null || engagedMap.isEmpty()) return;

		Map<String, Long> spinMap = LAST_SPIN_TICK.computeIfAbsent(uuid, k -> new HashMap<>());
		long autoInterval = (profile.adaptationMode == MODE_DEFENSE) ? 100L : 140L; // 5s in Defense, 7s in Balance

		for (PlayerProfile.AdaptationEntry entry : new ArrayList<>(profile.adaptations)) {
			if (entry.adapted || entry.turns <= 0) continue;
			long lastEngaged = engagedMap.getOrDefault(entry.key, -9999L);
			if (nowTick - lastEngaged > 480L) { // Only within 24s of active combat exposure
				continue;
			}
			long lastSpin = spinMap.getOrDefault(entry.key, -9999L);
			if (nowTick - lastSpin >= autoInterval) {
				spinMap.put(entry.key, nowTick);
				ThreatDescriptor desc = new ThreatDescriptor(entry.key, entry.category, entry.label, entry.needed, entry.tierIndex);
				advanceAdaptationTurn(server, player, profile, desc, 1);
				break; // At most one clean passive wheel turn per tick check
			}
		}
	}

	// =========================================================================
	// 7. Slot Capacity, Locking & Broadcast Helpers
	// =========================================================================

	private static PlayerProfile.AdaptationEntry findAdaptation(PlayerProfile profile, String key) {
		for (PlayerProfile.AdaptationEntry e : profile.adaptations) {
			if (key.equals(e.key)) {
				return e;
			}
		}
		return null;
	}

	private static boolean ensureAdaptationCapacity(PlayerProfile profile) {
		int max = Math.max(4, profile.adaptationMaxSlots);
		while (profile.adaptations.size() >= max) {
			// Prefer evicting non-locked, non-adapted oldest first; then non-locked oldest
			PlayerProfile.AdaptationEntry candidate = profile.adaptations.stream()
					.filter(a -> !a.locked && !a.adapted)
					.min(Comparator.comparingLong(a -> a.updatedAt))
					.orElseGet(() -> profile.adaptations.stream()
							.filter(a -> !a.locked)
							.min(Comparator.comparingLong(a -> a.updatedAt))
							.orElse(null));
			if (candidate == null) {
				return false;
			}
			profile.adaptations.remove(candidate);
		}
		return true;
	}

	public static void broadcastPlayerWheelState(ServerPlayerEntity subject, int animKind) {
		MinecraftServer server = subject.getEntityWorld().getServer();
		if (server == null) return;
		PlayerProfile profile = HardcoreStateManager.getProfile(subject);
		HardcoreNetworking.broadcastWheelState(
				server,
				subject.getId(),
				profile.wheelEquipped,
				profile.adaptationMode,
				profile.totalWheelSteps,
				animKind
		);
	}

	public static void broadcastAllEquippedWheelsTo(MinecraftServer server, ServerPlayerEntity receiver) {
		for (ServerPlayerEntity other : server.getPlayerManager().getPlayerList()) {
			PlayerProfile p = HardcoreStateManager.getProfile(other);
			HardcoreNetworking.sendWheelStateTo(
					receiver,
					other.getId(),
					p.wheelEquipped,
					p.adaptationMode,
					p.totalWheelSteps,
					ANIM_NONE
			);
		}
	}

	private static void playWheelSound(ServerPlayerEntity player, SoundEvent sound, float volume, float pitch) {
		ServerWorld world = player.getEntityWorld();
		world.playSound(
				null,
				player.getX(),
				player.getY(),
				player.getZ(),
				sound,
				SoundCategory.PLAYERS,
				volume,
				pitch
		);
	}

	public static String prettifyDamageName(Identifier id) {
		String ns = id.getNamespace();
		String base = prettifyPath(id.getPath());
		if (!"minecraft".equals(ns)) {
			return base + " (" + prettifyPath(ns) + ")";
		}
		return base;
	}

	public static String prettifyPath(String raw) {
		if (raw == null || raw.isBlank()) return "Unknown";
		String[] parts = raw.replace('/', '_').replace('.', '_').split("_");
		StringBuilder sb = new StringBuilder();
		for (String part : parts) {
			if (part.isEmpty()) continue;
			if (!sb.isEmpty()) sb.append(' ');
			sb.append(Character.toUpperCase(part.charAt(0)));
			if (part.length() > 1) {
				sb.append(part.substring(1).toLowerCase(Locale.ROOT));
			}
		}
		return sb.isEmpty() ? raw : sb.toString();
	}
}
