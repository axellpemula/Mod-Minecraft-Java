package com.axell.hardcoretools.feature;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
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
import net.minecraft.entity.mob.Monster;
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
import net.minecraft.util.math.Box;
import net.minecraft.util.math.MathHelper;
import net.minecraft.util.math.Vec3d;
import net.minecraft.world.LightType;

/**
 * Authentic Wheel of Adaptation mechanics ported faithfully from {@code axellpemula/Wheel-of-Adaptation}
 * while supporting 100% of Vanilla + External Modded Mobs, Projectiles, Harmful Effects, and DamageTypes.
 *
 * <p>Core Authentic Rules:
 * <ul>
 *   <li>Each single wheel turn requires {@code 55 * needed} adaptation points ({@code woaTurnPoints = 55}).</li>
 *   <li>Taking a hit (min 20t = 1.0s per key) grants {@code min(40, 10 + rawDamage) * adaptRate} points
 *       and refreshes a 60-second active analysis window ({@code activeLeft = 60}).</li>
 *   <li>Every 3 seconds of active exposure grants {@code +1.0 * adaptRate} passive analysis point; after 60s
 *       without exposure, adaptation pauses cleanly without resetting.</li>
 *   <li>Ready turns obey {@code spinInterval = 40t (2.0s)}, {@code firstLock = 76t (3.8s)}, and
 *       {@code fullLock = 76t (3.8s)} with delayed mechanical spin landing & missing-HP spin heal.</li>
 *   <li>Adapted phenomena grant 100% damage + knockback + fire nullification and progress toward Tier II Evolution.</li>
 * </ul>
 */
public final class AdaptationFeature {
	public static final int MODE_DEFENSE = 0;
	public static final int MODE_BALANCE = 1;
	public static final int MODE_ATTACK = 2;

	// Wheel 3D Animation IDs (synced via WheelSyncS2CPayload -> WheelClientController)
	public static final int ANIM_NONE = 0;
	public static final int ANIM_FIRST = 1;  // mahoraga_wheel.adapt_first (3.95s struggle -> spin)
	public static final int ANIM_SPIN = 2;   // mahoraga_wheel.adapt       (2.00s full turn)
	public static final int ANIM_FAST = 3;   // mahoraga_wheel.adapt_fast  (0.85s rapid turn)
	public static final int ANIM_FULL = 4;   // mahoraga_wheel.adapt_full  (3.80s 8-stage charge & golden snap)
	public static final int ANIM_REACT = 5;  // mahoraga_wheel.adapt_fx    (1.25s nullify deflection & flash)
	public static final int ANIM_STEP = 6;   // mahoraga_wheel.step        (0.75s 45-deg notch click)

	public static final String[] TIER_NAMES = {
			"Simple", "Basic", "Moderate", "Advanced",
			"Complex", "Vast", "Absolute", "Fundamental"
	};

	// Canonical Wheel of Adaptation constants from main.js
	public static final double TURN_POINTS = 55.0;          // woaTurnPoints = 55 -> Ze(n) = 55 * n
	private static final long HIT_GAP_TICKS = 20L;          // dc = 20 (1.0s min gap between hit point grants)
	private static final int ACTIVE_WINDOW_SECONDS = 60;    // Le = 60 (60s active analysis memory before pausing)
	private static final int PASSIVE_EVERY_SECONDS = 3;     // woaPassiveEvery = 3 (+1 * rate every 3s while active)
	private static final long EFFECT_PULSE_GAP_TICKS = 100L;// ng = 100 (5.0s harmful status pulse interval)
	private static final long SPIN_INTERVAL_TICKS = 40L;    // C.spinInterval = 40 (2.0s)
	private static final long FAST_WINDOW_TICKS = 60L;      // C.fastWindow = 60 (3.0s)
	private static final long FIRST_LAND_TICKS = 76L;       // C.firstLock = 76 (3.8s)
	private static final long SPIN_LAND_TICKS = 36L;        // $e.spin settle
	private static final long FAST_LAND_TICKS = 16L;        // $e.fast settle
	private static final long FULL_CLICK_TICKS = 38L;       // C.fullClickTick = 38 (1.9s golden snap!)
	private static final long FULL_LOCK_TICKS = 76L;        // C.fullLock = 76 (3.8s full lock)
	private static final long NULLIFY_FLASH_GAP_TICKS = 20L;// C.nullifyFlashInterval = 20 (1.0s)
	private static final float SPIN_EXHAUSTION = 4.0F;      // ie.spinExhaustion = 4

	// Attack Adaptation & Wound / Counter constants from main.js (woa = {...})
	private static final int ATTACK_HITS_PER_TURN = 4;      // woa.attackHits = 4
	private static final long ATTACK_HIT_GAP_TICKS = 5L;    // woa.attackHitGap = 5
	private static final long ATTACK_TURN_GAP_TICKS = 40L;  // woa.attackTurnGap = 40
	private static final long COUNTER_WINDOW_TICKS = 60L;   // woa.counterTicks = 60 (3.0s)
	private static final float COUNTER_MULTIPLIER = 1.5F;   // woa.counterMult = 1.5x
	private static final float ATTACK_BONUS_MAX = 0.30F;    // woa.attackBonus = +30%
	private static final float HEAL_CUT_MAX = 0.75F;        // woa.healCut = 75% healing reduction
	private static final long HEAL_CUT_TICKS = 200L;        // woa.healCutTicks = 10s

	// Divine Undying constants from main.js (ye = {...})
	private static final long UNDYING_COOLDOWN_TICKS = 6000L; // 300s (5m) canon cooldown (or 180s balanced)
	private static final int UNDYING_HEAL_DELAY_TICKS = 20;   // 1.0s delayed divine surge heal
	private static final int UNDYING_GRACE_AFTER_HEAL = 20;   // +1.0s post-heal invulnerability

	private static final Set<String> FIRE_FAMILY_KEYS = Set.of(
			"env:minecraft:fire",
			"env:minecraft:in_fire",
			"env:minecraft:on_fire",
			"env:minecraft:lava",
			"env:minecraft:hot_floor",
			"env:minecraft:campfire"
	);

	private static final List<Set<String>> SYNERGY_FAMILIES = List.of(
			FIRE_FAMILY_KEYS,
			Set.of("env:minecraft:fall", "env:minecraft:fly_into_wall", "env:minecraft:stalagmite"),
			Set.of("env:minecraft:cactus", "env:minecraft:sweet_berry_bush"),
			Set.of("env:minecraft:falling_anvil", "env:minecraft:falling_block", "env:minecraft:falling_stalactite"),
			Set.of("env:minecraft:thorns", "mob:minecraft:guardian", "mob:minecraft:elder_guardian")
	);

	public record ThreatDescriptor(String key, String category, String label, int needed, int tierIndex) {
	}

	private static final class PendingState {
		int activeLeftSec = 0;
		int idleSec = 0;
		long lastHitTick = -9999L;
		long lastPulseTick = -9999L;
		double weight = 0.0;
	}

	private static final class ScheduledLanding {
		final String key;
		final boolean evolutionTurn;
		final boolean completing;
		final long landAtTick;
		final long lockUntilTick;

		ScheduledLanding(String key, boolean evolutionTurn, boolean completing, long landAtTick, long lockUntilTick) {
			this.key = key;
			this.evolutionTurn = evolutionTurn;
			this.completing = completing;
			this.landAtTick = landAtTick;
			this.lockUntilTick = lockUntilTick;
		}
	}

	private static final class PlayerRuntime {
		final Map<String, PendingState> pending = new HashMap<>();
		final Map<String, PendingState> evoPending = new HashMap<>();
		final Map<String, Long> atkLastHitTick = new HashMap<>();
		ScheduledLanding landing = null;
		long nextSpinAllowedTick = 0L;
		String lastSpunKey = null;
		long lastSpunTick = -9999L;
		long lastNullifyFlashTick = -9999L;
		long lastHealSoundTick = -9999L;
		long lastAtkTurnTick = -9999L;
		long shieldTick = -9999L;
		long lastDamagedTick = -9999L;
		long graceUntilTick = 0L;
		long pendingUndyingHealTick = -1L;
		int counterTargetEntityId = -1;
		long counterUntilTick = 0L;
		boolean snapshotDirty = false;
	}

	private record WoundEntry(float cutFraction, long untilTick) {
	}

	private static final Map<UUID, PlayerRuntime> RUNTIMES = new HashMap<>();
	private static final Map<UUID, WoundEntry> ACTIVE_WOUNDS = new HashMap<>();

	private AdaptationFeature() {
	}

	public static double pointsNeededForTurn(int neededTurns) {
		return TURN_POINTS * Math.max(1, neededTurns);
	}

	public static double adaptRateForMode(int mode) {
		return switch (mode) {
			case MODE_DEFENSE -> 0.75;
			case MODE_ATTACK -> 0.50;
			default -> 1.00;
		};
	}

	public static boolean isEntryActivelyAnalysing(UUID playerUuid, String key) {
		PlayerRuntime rt = RUNTIMES.get(playerUuid);
		if (rt == null) return false;
		if (rt.landing != null && key.equals(rt.landing.key)) return true;
		PendingState ps = rt.pending.get(key);
		return ps != null && ps.activeLeftSec > 0;
	}

	public static boolean isEntrySpinning(UUID playerUuid, String key) {
		PlayerRuntime rt = RUNTIMES.get(playerUuid);
		return rt != null && rt.landing != null && key.equals(rt.landing.key);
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
		RUNTIMES.remove(uuid);
	}

	private static PlayerRuntime runtime(ServerPlayerEntity player) {
		return RUNTIMES.computeIfAbsent(player.getUuid(), u -> new PlayerRuntime());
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
			profile.adaptationMode = (profile.adaptationMode + 1) % 3;
			HardcoreStateManager.save(server);
			playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.75F, 1.08F);
			broadcastPlayerWheelState(player, ANIM_STEP);
			HardcoreNetworking.sendLightSyncState(player, "", true);
			return true;
		}
		if (!player.isCreative()) {
			held.decrement(1);
		}
		profile.wheelEquipped = true;
		profile.totalWheelSteps += 1;
		HardcoreStateManager.save(server);
		playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.85F, 1.0F);
		broadcastPlayerWheelState(player, ANIM_SPIN);
		HardcoreNetworking.sendLightSyncState(player, "", true);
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
				onWheelUnequipped(player);
				HardcoreStateManager.save(server);
				handler.syncState();
				broadcastPlayerWheelState(player, ANIM_NONE);
				HardcoreNetworking.sendLightSyncState(player, "", true);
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
				profile.totalWheelSteps += 1;
				HardcoreStateManager.save(server);
				handler.syncState();
				playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.85F, 1.0F);
				broadcastPlayerWheelState(player, ANIM_SPIN);
				HardcoreNetworking.sendLightSyncState(player, "", true);
			}
		} else {
			if (cursor.isEmpty()) {
				handler.setCursorStack(new ItemStack(HardcoreItems.WHEEL_OF_ADAPTATION));
				profile.wheelEquipped = false;
				onWheelUnequipped(player);
				HardcoreStateManager.save(server);
				handler.syncState();
				broadcastPlayerWheelState(player, ANIM_NONE);
				HardcoreNetworking.sendLightSyncState(player, "", true);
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
		profile.totalWheelSteps += 1;
		HardcoreStateManager.save(server);
		handler.syncState();
		playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.85F, 1.0F);
		broadcastPlayerWheelState(player, ANIM_SPIN);
		HardcoreNetworking.sendLightSyncState(player, "", true);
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
			onWheelUnequipped(player);
			HardcoreStateManager.save(server);
			broadcastPlayerWheelState(player, ANIM_NONE);
			return "Wheel unequipped to Inventory.";
		} else {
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
			profile.totalWheelSteps += 1;
			HardcoreStateManager.save(server);
			playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.85F, 1.0F);
			broadcastPlayerWheelState(player, ANIM_SPIN);
			return "Wheel equipped in Head Sub-Slot!";
		}
	}

	private static void onWheelUnequipped(ServerPlayerEntity player) {
		PlayerRuntime rt = RUNTIMES.get(player.getUuid());
		if (rt != null) {
			rt.landing = null;
			rt.graceUntilTick = 0L;
			rt.pendingUndyingHealTick = -1L;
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
		onWheelUnequipped(player);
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
		if (source == null || source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			return null;
		}

		// A. Projectile Threat (Arrows, Tridents, Fireballs, Modded Bullets/Spells)
		Entity direct = source.getSource();
		if (direct instanceof ProjectileEntity proj) {
			Identifier projId = Registries.ENTITY_TYPE.getId(proj.getType());
			String key = "proj:" + projId.toString();
			String label = proj.getType().getName().getString();
			if (label == null || label.isBlank()) {
				label = prettifyPath(projId.getPath());
			}
			double speed = proj.getVelocity().length();
			double power = incomingAmount * 4.0 + speed * 4.5;
			if (source.getAttacker() instanceof LivingEntity shooter) {
				power += Math.min(110.0, shooter.getMaxHealth() * 0.20);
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
			int tierIdx = computeMobTierIndex(attacker, incomingAmount);
			return new ThreatDescriptor(key, "mob", label, tierIdx + 1, tierIdx);
		}

		// C. Environmental / Elemental / Magic / Modded DamageType Threat
		Identifier dmgId = source.getTypeRegistryEntry()
				.getKey()
				.map(k -> k.getValue())
				.orElseGet(() -> Identifier.ofVanilla("generic"));
		String ns = dmgId.getNamespace();
		String path = dmgId.getPath();

		// Canon grouping matching main.js: unify in_fire / on_fire / campfire into env:minecraft:fire ("Fire")
		// so standing in flames and afterburn ticks feed one unified Fire adaptation cleanly!
		if ("minecraft".equals(ns) && (path.equals("in_fire") || path.equals("on_fire") || path.equals("campfire"))) {
			return new ThreatDescriptor("env:minecraft:fire", "env", "Fire", 3, 2);
		}
		if ("minecraft".equals(ns) && (path.equals("explosion") || path.equals("player_explosion")
				|| path.equals("bad_respawn_point") || path.equals("fireworks"))) {
			return new ThreatDescriptor("env:minecraft:explosion", "env", "Explosion", 4, 3);
		}

		String key = "env:" + dmgId.toString();
		String label = prettifyDamageName(dmgId);

		int tierIdx;
		if (path.contains("sonic_boom")) {
			tierIdx = 6; // 7 spins (Absolute)
		} else if (path.contains("explosion") || path.contains("lightning") || path.contains("dragon_breath")) {
			tierIdx = 3; // 4 spins (Advanced)
		} else if (path.contains("magic") || path.contains("wither") || path.contains("thorns") || path.contains("laser")) {
			tierIdx = 3; // 4 spins (Advanced)
		} else if (path.contains("lava") || path.contains("fire") || path.contains("hot_floor")
				|| path.contains("drown") || path.contains("freeze") || path.contains("in_wall") || path.contains("cramming")) {
			tierIdx = 2; // 3 spins (Moderate)
		} else if (path.contains("fall") || path.contains("cactus") || path.contains("berry")
				|| path.contains("stalagmite") || path.contains("fly_into_wall")) {
			tierIdx = 1; // 2 spins (Basic)
		} else {
			tierIdx = MathHelper.clamp(1 + Math.round(incomingAmount / 4.5F), 0, 6);
		}
		return new ThreatDescriptor(key, "env", label, tierIdx + 1, tierIdx);
	}

	public static int computeMobTierIndex(LivingEntity entity, float sampleDamage) {
		if (entity instanceof ServerPlayerEntity) {
			return 3; // 4 spins for Players (matches woa.attackPlayerTurns = 4)
		}
		double maxHp = Math.max(1.0, entity.getMaxHealth());
		EntityAttributeInstance atkAttr = entity.getAttributeInstance(EntityAttributes.ATTACK_DAMAGE);
		double baseAtk = (atkAttr != null) ? atkAttr.getValue() : Math.max(2.0, sampleDamage);
		double effectiveAtk = Math.max(baseAtk, sampleDamage);
		double armor = Math.max(0.0, entity.getArmor());
		double powerScore = maxHp * 0.45 + effectiveAtk * 4.5 + armor * 1.25;
		return powerToTierIndex(powerScore, 0, 7);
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
	// 3. Fire Immunity, Knockback Suppression & True HEAD Damage Interception
	// =========================================================================

	/**
	 * Returns true when the player is wearing the Wheel and has completed Fire or Lava adaptation
	 * (or Immortal mode is active). Used to block fire ticks, lava ignition, and body/HUD flames!
	 */
	public static boolean isPlayerFireAdapted(ServerPlayerEntity player) {
		if (player == null) return false;
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;
		return isPlayerFireAdapted(HardcoreStateManager.getProfile(player));
	}

	public static boolean isPlayerFireAdapted(PlayerProfile profile) {
		if (profile == null) return false;
		if (profile.immortal) return true;
		if (!profile.wheelEquipped) return false;
		for (PlayerProfile.AdaptationEntry e : profile.adaptations) {
			if (e.adapted && FIRE_FAMILY_KEYS.contains(e.key)) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Returns true when knockback on {@code player} must be 100% suppressed:
	 * - Immortal / Return-by-Death rewind
	 * - Wheel equipped in Defense Stance ({@code Ao.defense.knockback == 0})
	 * - Same server tick as an adapted hit nullification ({@code shieldTick == nowTick})
	 */
	public static boolean shouldSuppressKnockback(ServerPlayerEntity player) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (profile.immortal || ReturnByDeathFeature.isProtectedOrRewinding(player)) {
			return true;
		}
		if (!profile.wheelEquipped) {
			return false;
		}
		if (profile.adaptationMode == MODE_DEFENSE) {
			return true;
		}
		PlayerRuntime rt = RUNTIMES.get(player.getUuid());
		if (rt != null) {
			long now = server.getTicks();
			if (rt.shieldTick == now || now < rt.graceUntilTick) {
				return true;
			}
		}
		LivingEntity lastAttacker = player.getAttacker();
		if (lastAttacker != null && player.age - player.getLastAttackedTime() <= 1) {
			Identifier mobId = Registries.ENTITY_TYPE.getId(lastAttacker.getType());
			PlayerProfile.AdaptationEntry entry = findAdaptation(profile, "mob:" + mobId);
			if (entry != null && entry.adapted) {
				return true;
			}
		}
		return false;
	}

	/**
	 * Returns true if {@code player} should take ZERO blast velocity / knockback from an explosion!
	 */
	public static boolean shouldSuppressExplosionKnockback(ServerPlayerEntity player, DamageSource explosionSource) {
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return false;
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (profile.immortal || ReturnByDeathFeature.isProtectedOrRewinding(player)) {
			return true;
		}
		if (!profile.wheelEquipped) {
			return false;
		}
		if (profile.adaptationMode == MODE_DEFENSE) {
			return true;
		}
		PlayerProfile.AdaptationEntry envExp = findAdaptation(profile, "env:minecraft:explosion");
		if (envExp != null && envExp.adapted) {
			return true;
		}
		if (explosionSource != null) {
			ThreatDescriptor desc = classifyThreat(explosionSource, 12.0F);
			if (desc != null) {
				PlayerProfile.AdaptationEntry specific = findAdaptation(profile, desc.key());
				if (specific != null && specific.adapted) {
					return true;
				}
			}
		}
		return false;
	}

	/**
	 * Called at the very HEAD of {@code LivingEntity#damage} BEFORE {@code @ModifyVariable} runs!
	 * Returning {@code true} cancels {@code damage()} outright at line 1 so adapted hits deal
	 * ZERO damage, ZERO knockback, ZERO hurt tilt/flash, and ZERO fire ignition while firing
	 * the authentic {@code wheel_nullify} reaction & Tier II Evolution counters!
	 */
	public static boolean tryInterceptAdaptedDamage(
			ServerPlayerEntity player,
			ServerWorld world,
			DamageSource source,
			float rawAmount
	) {
		if (rawAmount <= 0.0F || source == null || player.isSpectator()) {
			return false;
		}
		MinecraftServer server = world.getServer();
		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.wheelEquipped) {
			return false;
		}

		long nowTick = server.getTicks();
		PlayerRuntime rt = runtime(player);

		// 1. Post-Undying grace shield
		if (nowTick < rt.graceUntilTick && !source.isIn(DamageTypeTags.BYPASSES_INVULNERABILITY)) {
			rt.shieldTick = nowTick;
			return true;
		}

		// 2. Fire-adapted players automatically burn melee attackers (woaBurnAttacker in main.js line 6408)
		if (source.getAttacker() instanceof LivingEntity meleeAttacker
				&& meleeAttacker != player
				&& !(source.getSource() instanceof ProjectileEntity)
				&& isPlayerFireAdapted(profile)) {
			boolean anyFireEvolved = false;
			for (PlayerProfile.AdaptationEntry a : profile.adaptations) {
				if (a.evolved && FIRE_FAMILY_KEYS.contains(a.key)) {
					anyFireEvolved = true;
					break;
				}
			}
			meleeAttacker.setOnFireFor(anyFireEvolved ? 8.0F : 4.0F);
		}

		// 3. Classify incoming threat (plus direct fire-family check for any IS_FIRE source)
		ThreatDescriptor desc = classifyThreat(source, rawAmount);
		PlayerProfile.AdaptationEntry entry = (desc != null) ? findAdaptation(profile, desc.key()) : null;
		if ((entry == null || !entry.adapted) && source.isIn(DamageTypeTags.IS_FIRE)) {
			entry = findAdaptedFireEntry(profile);
		}

		if (entry == null || !entry.adapted) {
			return false;
		}

		// 4. 100% NULLIFIED! Mark shieldTick so takeKnockback cannot fire on this tick either!
		rt.shieldTick = nowTick;
		entry.updatedAt = System.currentTimeMillis();

		if (source.isIn(DamageTypeTags.IS_FIRE) || FIRE_FAMILY_KEYS.contains(entry.key)) {
			player.extinguish();
			player.setFireTicks(0);
		}
		if (source.isIn(DamageTypeTags.IS_FALL) || "env:minecraft:fall".equals(entry.key)) {
			player.fallDistance = 0.0;
		}

		// Open 3.0s Counter Strike window (1.5x outgoing hit against this attacker!)
		if (source.getAttacker() instanceof LivingEntity attacker && attacker != player) {
			rt.counterTargetEntityId = attacker.getId();
			rt.counterUntilTick = nowTick + COUNTER_WINDOW_TICKS;
		}

		// Feed Tier II Evolution points (authentic point accumulation, not instant!)
		if (!entry.evolved && profile.adaptationMode != MODE_ATTACK) {
			feedEvolutionHitPoints(rt, profile, entry, rawAmount, nowTick);
		}

		// Rate-limited Nullify sound + golden deflection jolt on the 3D Wheel (unless currently mid-spin)
		boolean wheelBusySpinning = (rt.landing != null && nowTick < rt.landing.lockUntilTick);
		if (nowTick - rt.lastNullifyFlashTick >= NULLIFY_FLASH_GAP_TICKS) {
			rt.lastNullifyFlashTick = nowTick;
			playWheelSound(player, HardcoreSounds.WHEEL_NULLIFY, 0.72F, 1.0F);
			if (!wheelBusySpinning) {
				broadcastPlayerWheelState(player, ANIM_REACT);
			}
		}

		// Execute Tier II Evolved Counter / Reflect / Quake / Absorb!
		if (entry.evolved) {
			triggerEvolvedCounter(player, world, source, entry, rawAmount, nowTick, rt);
		}
		return true;
	}

	/**
	 * Backup check for ALLOW_DAMAGE in case another mod fires ALLOW_DAMAGE directly.
	 */
	public static boolean shouldNullifyIncomingHit(ServerPlayerEntity player, DamageSource source, float amount) {
		return tryInterceptAdaptedDamage(player, player.getEntityWorld(), source, amount);
	}

	// =========================================================================
	// 4. Unadapted Hit Mitigation & Authentic Point Accumulation (lc / oi)
	// =========================================================================

	/**
	 * Called from {@code WeaponDamageMixin} ONLY when the hit was NOT already adapted/nullified.
	 * Applies progressive turn mitigation {@code amount * (1 - s / n)} + Stance modifiers,
	 * and accumulates adaptation points {@code min(40, 10 + rawDamage) * adaptRate} toward the next wheel spin!
	 */
	public static float modifyIncomingDamageAndSpin(ServerPlayerEntity player, DamageSource source, float rawAmount) {
		if (rawAmount <= 0.0F || player.isSpectator()) return rawAmount;
		MinecraftServer server = player.getEntityWorld().getServer();
		if (server == null) return rawAmount;

		PlayerProfile profile = HardcoreStateManager.getProfile(player);
		if (!profile.wheelEquipped || profile.immortal || ReturnByDeathFeature.isProtectedOrRewinding(player)) {
			return rawAmount;
		}

		ThreatDescriptor desc = classifyThreat(source, rawAmount);
		if (desc == null) return rawAmount;

		PlayerRuntime rt = runtime(player);
		long nowTick = server.getTicks();
		rt.lastDamagedTick = nowTick;

		PlayerProfile.AdaptationEntry entry = ensureOrFindEntry(profile, desc);
		if (entry != null && entry.adapted) {
			return 0.0F;
		}

		// 1. Authentic partial damage reduction from completed turns: damage * (1 - turns / needed)
		float reduced = rawAmount;
		if (entry != null && entry.turns > 0) {
			float ratio = MathHelper.clamp((float) entry.turns / (float) Math.max(1, entry.needed), 0.0F, 0.95F);
			reduced = rawAmount * (1.0F - ratio);
		}

		// 2. Defense Stance Fortress Resistance (-40% incoming damage, matching Ao.defense resistance)
		if (profile.adaptationMode == MODE_DEFENSE) {
			reduced *= 0.60F;
		}
		reduced = Math.max(0.05F, reduced);

		// 3. Accumulate Adaptation Points (lc in main.js lines 2739-2747):
		//    min 20 ticks (1.0s) between hit point grants on the same phenomenon,
		//    gain = min(40, 10 + rawDamage) * adaptRate, refreshes activeLeftSec = 60s!
		if (entry != null) {
			PendingState ps = rt.pending.computeIfAbsent(entry.key, k -> new PendingState());
			ps.activeLeftSec = ACTIVE_WINDOW_SECONDS;
			ps.weight = Math.max(ps.weight, rawAmount);
			if (nowTick - ps.lastHitTick >= HIT_GAP_TICKS) {
				ps.lastHitTick = nowTick;
				double rate = adaptRateForMode(profile.adaptationMode);
				double gain = round2(Math.min(40.0, 10.0 + Math.max(0.0, rawAmount)) * rate);
				entry.points = round2(entry.points + gain);
				entry.updatedAt = System.currentTimeMillis();
				rt.snapshotDirty = true;
			}
		}

		return reduced;
	}

	private static void feedEvolutionHitPoints(
			PlayerRuntime rt,
			PlayerProfile profile,
			PlayerProfile.AdaptationEntry entry,
			float rawAmount,
			long nowTick
	) {
		PendingState ps = rt.evoPending.computeIfAbsent(entry.key, k -> new PendingState());
		ps.activeLeftSec = ACTIVE_WINDOW_SECONDS;
		ps.weight = Math.max(ps.weight, rawAmount);
		if (nowTick - ps.lastHitTick >= HIT_GAP_TICKS) {
			ps.lastHitTick = nowTick;
			double rate = adaptRateForMode(profile.adaptationMode);
			double gain = round2(Math.min(40.0, 10.0 + Math.max(0.0, rawAmount)) * rate);
			entry.evoPoints = round2(entry.evoPoints + gain);
			rt.snapshotDirty = true;
		}
	}

	// =========================================================================
	// 5. Server Tick: Landings, Ready Spin Trigger, Passive Analysis, Rewards & Stances
	// =========================================================================

	private static void onServerTick(MinecraftServer server) {
		long nowTick = server.getTicks();

		// Clean expired Heal-Cut wounds periodically
		if (nowTick % 100L == 0L && !ACTIVE_WOUNDS.isEmpty()) {
			ACTIVE_WOUNDS.entrySet().removeIf(e -> e.getValue().untilTick < nowTick);
		}

		for (ServerPlayerEntity player : server.getPlayerManager().getPlayerList()) {
			if (!player.isAlive() || player.isSpectator()) continue;
			PlayerProfile profile = HardcoreStateManager.getProfile(player);
			if (!profile.wheelEquipped) continue;

			PlayerRuntime rt = runtime(player);

			// A. Immediately keep fire extinguished if Fire/Lava Adapted!
			if (player.getFireTicks() > 0 && isPlayerFireAdapted(profile)) {
				player.extinguish();
				player.setFireTicks(0);
			}

			// B. Delayed Divine Undying surge heal (1.0s after lethal hit save, matching ye.healDelay = 20)
			if (rt.pendingUndyingHealTick > 0L && nowTick >= rt.pendingUndyingHealTick) {
				rt.pendingUndyingHealTick = -1L;
				float healTarget = Math.max(player.getHealth(), player.getMaxHealth() * 0.55F);
				player.setHealth(Math.min(player.getMaxHealth(), healTarget));
				playWheelSound(player, HardcoreSounds.WHEEL_HEAL, 0.78F, 1.0F);
			}

			// C. Process scheduled Wheel Spin landing when its mechanical rotation finishes!
			if (rt.landing != null && nowTick >= rt.landing.landAtTick) {
				ScheduledLanding landed = rt.landing;
				rt.landing = null;
				completeSpinLanding(server, player, profile, rt, landed, nowTick);
			}

			// D. Check if any phenomenon has accumulated enough points (p >= 55 * n) to trigger a Wheel Spin!
			if (rt.landing == null && nowTick >= rt.nextSpinAllowedTick && !profile.adaptations.isEmpty()) {
				tryStartReadyWheelSpin(server, player, profile, rt, nowTick);
			}

			// E. Once-per-second (every 20 ticks): Passive Exposure Analysis (pc), Harmful Effect Adaptation (s_),
			//    Stance Passives (Defense Absorption / Attack Speed / Regen), and Canon Rewards (FireRes / WaterBreathing / NightVision)
			if (nowTick % 20L == 0L) {
				tickPassiveAnalysisPerSecond(profile, rt);
				tickStatusEffectAdaptation(player, profile, rt, nowTick);
				tickStancePassivesAndRewards(player, profile, rt, nowTick);

				if (rt.snapshotDirty) {
					rt.snapshotDirty = false;
					HardcoreStateManager.save(server);
					HardcoreNetworking.sendLightSyncState(player, "", true);
				}
			}
		}
	}

	private static void tickPassiveAnalysisPerSecond(PlayerProfile profile, PlayerRuntime rt) {
		double rate = adaptRateForMode(profile.adaptationMode);

		for (PlayerProfile.AdaptationEntry entry : profile.adaptations) {
			if (!entry.adapted) {
				PendingState ps = rt.pending.get(entry.key);
				if (ps != null && ps.activeLeftSec > 0) {
					ps.activeLeftSec--;
					ps.idleSec++;
					if (ps.idleSec >= PASSIVE_EVERY_SECONDS) {
						ps.idleSec = 0;
						entry.points = round2(entry.points + 1.0 * rate);
						rt.snapshotDirty = true;
					}
					if (ps.activeLeftSec == 0) {
						rt.snapshotDirty = true; // Update PAUSED badge in Dashboard
					}
				}
			} else if (!entry.evolved && profile.adaptationMode != MODE_ATTACK) {
				PendingState eps = rt.evoPending.get(entry.key);
				if (eps != null && eps.activeLeftSec > 0) {
					eps.activeLeftSec--;
					eps.idleSec++;
					if (eps.idleSec >= PASSIVE_EVERY_SECONDS) {
						eps.idleSec = 0;
						entry.evoPoints = round2(entry.evoPoints + 1.0 * rate);
						rt.snapshotDirty = true;
					}
				}
			}
		}
	}

	private static void tryStartReadyWheelSpin(
			MinecraftServer server,
			ServerPlayerEntity player,
			PlayerProfile profile,
			PlayerRuntime rt,
			long nowTick
	) {
		// Find highest-priority ready phenomenon (Tier I Adaptation prioritized first, then Tier II Evolution)
		PlayerProfile.AdaptationEntry bestAdapt = null;
		double bestWeight = -1.0;

		for (PlayerProfile.AdaptationEntry entry : profile.adaptations) {
			if (entry.adapted) continue;
			double needPts = pointsNeededForTurn(entry.needed);
			if (entry.points >= needPts) {
				double w = rt.pending.containsKey(entry.key) ? rt.pending.get(entry.key).weight : 1.0;
				if (w > bestWeight) {
					bestWeight = w;
					bestAdapt = entry;
				}
			}
		}

		boolean isEvolutionTurn = false;
		if (bestAdapt == null && profile.adaptationMode != MODE_ATTACK) {
			for (PlayerProfile.AdaptationEntry entry : profile.adaptations) {
				if (!entry.adapted || entry.evolved) continue;
				double needEvoPts = pointsNeededForTurn(entry.evoNeeded);
				if (entry.evoPoints >= needEvoPts) {
					double w = rt.evoPending.containsKey(entry.key) ? rt.evoPending.get(entry.key).weight : 1.0;
					if (w > bestWeight) {
						bestWeight = w;
						bestAdapt = entry;
						isEvolutionTurn = true;
					}
				}
			}
		}

		if (bestAdapt == null) {
			return;
		}

		// Authentic hunger check (Wh(e) in main.js line 6777): starving Survival/Hardcore players cannot spin!
		if (!player.isCreative() && player.getHungerManager().getFoodLevel() <= 0) {
			return;
		}

		if (isEvolutionTurn) {
			double needPts = pointsNeededForTurn(bestAdapt.evoNeeded);
			bestAdapt.evoPoints = round2(Math.max(0.0, bestAdapt.evoPoints - needPts));
			boolean completingEvo = (bestAdapt.evoTurns + 1 >= bestAdapt.evoNeeded);
			scheduleWheelSpin(server, player, profile, rt, bestAdapt, true, completingEvo, nowTick);
		} else {
			double needPts = pointsNeededForTurn(bestAdapt.needed);
			bestAdapt.points = round2(Math.max(0.0, bestAdapt.points - needPts));
			boolean completingAdapt = (bestAdapt.turns + 1 >= bestAdapt.needed);
			scheduleWheelSpin(server, player, profile, rt, bestAdapt, false, completingAdapt, nowTick);
		}
	}

	private static void scheduleWheelSpin(
			MinecraftServer server,
			ServerPlayerEntity player,
			PlayerProfile profile,
			PlayerRuntime rt,
			PlayerProfile.AdaptationEntry entry,
			boolean evolutionTurn,
			boolean completing,
			long nowTick
	) {
		if (!player.isCreative()) {
			player.addExhaustion(SPIN_EXHAUSTION);
		}

		int animKind;
		long landTicks;
		long lockTicks;
		SoundEvent sound;
		float pitch = 1.0F;

		if (!profile.wheelSeenFirstSpin && !completing) {
			// Very first adaptation spin ever: iconic 3.95s jammed creak -> break-free spin!
			profile.wheelSeenFirstSpin = true;
			animKind = ANIM_FIRST;
			landTicks = FIRST_LAND_TICKS;
			lockTicks = FIRST_LAND_TICKS;
			sound = HardcoreSounds.WHEEL_FIRST;
		} else if (completing) {
			// Final completing turn: 3.80s 8-stage glowing buildup + 1.90s golden snap!
			profile.wheelSeenFirstSpin = true;
			animKind = ANIM_FULL;
			landTicks = FULL_CLICK_TICKS;
			lockTicks = FULL_LOCK_TICKS;
			sound = HardcoreSounds.WHEEL_ADAPTED;
			pitch = evolutionTurn ? 1.12F : 1.0F;
		} else if (entry.key.equals(rt.lastSpunKey) && (nowTick - rt.lastSpunTick) <= FAST_WINDOW_TICKS) {
			// Consecutive rapid spin within 3.0s window!
			animKind = ANIM_FAST;
			landTicks = FAST_LAND_TICKS;
			lockTicks = SPIN_INTERVAL_TICKS;
			sound = HardcoreSounds.WHEEL_FAST;
		} else {
			// Standard heavy 360-deg adaptation turn (2.0s)
			animKind = ANIM_SPIN;
			landTicks = SPIN_LAND_TICKS;
			lockTicks = SPIN_INTERVAL_TICKS;
			sound = HardcoreSounds.WHEEL_SPIN;
		}

		rt.lastSpunKey = entry.key;
		rt.lastSpunTick = nowTick;
		rt.nextSpinAllowedTick = nowTick + lockTicks;
		rt.landing = new ScheduledLanding(entry.key, evolutionTurn, completing, nowTick + landTicks, nowTick + lockTicks);

		profile.totalWheelSteps += (completing ? 8 : 1);
		playWheelSound(player, sound, 0.88F, pitch);
		broadcastPlayerWheelState(player, animKind);
		rt.snapshotDirty = false;
		HardcoreStateManager.save(server);
		HardcoreNetworking.sendLightSyncState(player, "", true);
	}

	private static void completeSpinLanding(
			MinecraftServer server,
			ServerPlayerEntity player,
			PlayerProfile profile,
			PlayerRuntime rt,
			ScheduledLanding landed,
			long nowTick
	) {
		PlayerProfile.AdaptationEntry entry = findAdaptation(profile, landed.key);
		if (entry == null) {
			return;
		}

		boolean completedNow = false;
		if (landed.evolutionTurn) {
			entry.evoTurns = Math.min(entry.evoNeeded, entry.evoTurns + 1);
			entry.updatedAt = System.currentTimeMillis();
			if (entry.evoTurns >= entry.evoNeeded && !entry.evolved) {
				entry.evolved = true;
				entry.evoPoints = 0.0;
				rt.evoPending.remove(entry.key);
				completedNow = true;
			}
		} else {
			entry.turns = Math.min(entry.needed, entry.turns + 1);
			entry.updatedAt = System.currentTimeMillis();
			if (entry.turns >= entry.needed && !entry.adapted) {
				entry.adapted = true;
				entry.points = 0.0;
				rt.pending.remove(entry.key);
				completedNow = true;
				onPhenomenonAdapted(player, profile, entry);
			}
		}

		// Authentic Spin Heal on Missing HP (spinHeal in main.js lines 3989, 4011, 4030!)
		applySpinMissingHpHeal(player, profile, rt, completedNow, nowTick);

		rt.snapshotDirty = false;
		HardcoreStateManager.save(server);
		HardcoreNetworking.sendLightSyncState(player, "", true);
	}

	private static void onPhenomenonAdapted(
			ServerPlayerEntity player,
			PlayerProfile profile,
			PlayerProfile.AdaptationEntry completed
	) {
		// 1. Extinguish fire immediately when any Fire / Lava / Magma phenomenon completes (qu in main.js line 5642)
		if (FIRE_FAMILY_KEYS.contains(completed.key)) {
			player.extinguish();
			player.setFireTicks(0);
		}

		// 2. Purge matching harmful status effect immediately if it was an effect adaptation
		if ("effect".equals(completed.category) && completed.key.startsWith("effect:")) {
			Identifier effId = Identifier.tryParse(completed.key.substring("effect:".length()));
			if (effId != null) {
				Registries.STATUS_EFFECT.getEntry(effId).ifPresent(player::removeStatusEffect);
			}
		}

		// 3. Canon Full Implication ($c in main.js line 3006): Adapting to Lava automatically completes Fire!
		if ("env:minecraft:lava".equals(completed.key)) {
			ThreatDescriptor fireDesc = new ThreatDescriptor("env:minecraft:fire", "env", "Fire", 3, 2);
			PlayerProfile.AdaptationEntry fireEntry = ensureOrFindEntry(profile, fireDesc);
			if (fireEntry != null && !fireEntry.adapted) {
				fireEntry.turns = fireEntry.needed;
				fireEntry.points = 0.0;
				fireEntry.adapted = true;
				fireEntry.updatedAt = System.currentTimeMillis();
			}
		}

		// 4. Canon Synergy Families (Fh in main.js line 5698): grant floor(n / 2) partial head-start to related threats!
		for (Set<String> family : SYNERGY_FAMILIES) {
			if (!family.contains(completed.key)) continue;
			for (String siblingKey : family) {
				if (siblingKey.equals(completed.key)) continue;
				PlayerProfile.AdaptationEntry sib = findAdaptation(profile, siblingKey);
				if (sib != null && !sib.adapted) {
					int headStart = sib.needed / 2;
					if (headStart > sib.turns) {
						sib.turns = headStart;
						sib.updatedAt = System.currentTimeMillis();
					}
				}
			}
		}
	}

	private static void applySpinMissingHpHeal(
			ServerPlayerEntity player,
			PlayerProfile profile,
			PlayerRuntime rt,
			boolean completedFull,
			long nowTick
	) {
		float missing = player.getMaxHealth() - player.getHealth();
		if (missing <= 0.1F) return;

		int lvl = Math.max(0, player.experienceLevel);
		float ratio;
		if (completedFull) {
			ratio = (profile.adaptationMode == MODE_ATTACK) ? 0.25F : 0.50F;
		} else {
			ratio = switch (profile.adaptationMode) {
				case MODE_DEFENSE -> Math.min(0.50F, 0.25F + 0.025F * lvl);
				case MODE_ATTACK -> Math.min(0.30F, 0.125F + 0.0125F * lvl);
				default -> Math.min(0.40F, 0.20F + 0.020F * lvl);
			};
		}
		float healAmt = missing * ratio;
		if (healAmt >= 0.25F) {
			player.heal(healAmt);
			if (nowTick - rt.lastHealSoundTick >= 30L) {
				rt.lastHealSoundTick = nowTick;
				playWheelSound(player, HardcoreSounds.WHEEL_HEAL, 0.55F, 1.04F);
			}
		}
	}

	private static void tickStatusEffectAdaptation(
			ServerPlayerEntity player,
			PlayerProfile profile,
			PlayerRuntime rt,
			long nowTick
	) {
		List<StatusEffectInstance> activeHarmful = new ArrayList<>();
		for (StatusEffectInstance inst : player.getStatusEffects()) {
			if (inst.getEffectType().value().getCategory() == StatusEffectCategory.HARMFUL) {
				activeHarmful.add(inst);
			}
		}
		if (activeHarmful.isEmpty()) return;

		double rate = adaptRateForMode(profile.adaptationMode);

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

			PlayerProfile.AdaptationEntry entry = ensureOrFindEntry(profile, desc);
			if (entry == null) continue;

			if (entry.adapted) {
				// Instantly purify adapted harmful effect!
				player.removeStatusEffect(effectEntry);
				entry.updatedAt = System.currentTimeMillis();

				if (!entry.evolved && profile.adaptationMode != MODE_ATTACK) {
					feedEvolutionHitPoints(rt, profile, entry, 6.0F + inst.getAmplifier() * 4.0F, nowTick);
				}
				if (nowTick - rt.lastNullifyFlashTick >= NULLIFY_FLASH_GAP_TICKS) {
					rt.lastNullifyFlashTick = nowTick;
					playWheelSound(player, HardcoreSounds.WHEEL_PURIFY, 0.65F, 1.06F);
					if (rt.landing == null) {
						broadcastPlayerWheelState(player, ANIM_REACT);
					}
				}
				if (entry.evolved) {
					applyFlippedBeneficialBuff(player, effId, inst.getAmplifier());
				}
			} else {
				// Authentic pulse progression (s_ in main.js lines 6626-6629: pulse every 100 ticks = 5.0s)
				PendingState ps = rt.pending.computeIfAbsent(key, k -> new PendingState());
				ps.activeLeftSec = ACTIVE_WINDOW_SECONDS;
				ps.weight = Math.max(ps.weight, 4.0 + inst.getAmplifier() * 2.0);
				if (nowTick - ps.lastPulseTick >= EFFECT_PULSE_GAP_TICKS) {
					ps.lastPulseTick = nowTick;
					double gain = round2((12.0 + inst.getAmplifier() * 4.0) * rate);
					entry.points = round2(entry.points + gain);
					entry.updatedAt = System.currentTimeMillis();
					rt.snapshotDirty = true;
				}
			}
		}
	}

	private static void tickStancePassivesAndRewards(
			ServerPlayerEntity player,
			PlayerProfile profile,
			PlayerRuntime rt,
			long nowTick
	) {
		// 1. Stance Passives (Ao in main.js lines 3978-4038, particle-free!)
		if (profile.adaptationMode == MODE_DEFENSE) {
			// Refresh up to 6.0F Absorption (3 golden hearts) when unhit for >= 3s (regenPause = 60t)
			if (nowTick - rt.lastDamagedTick >= 60L && player.getAbsorptionAmount() < 6.0F) {
				player.setAbsorptionAmount(6.0F);
			}
		} else if (profile.adaptationMode == MODE_ATTACK) {
			// Clean Speed I in Attack Stance (showParticles = false, showIcon = false -> minimalist HUD!)
			StatusEffectInstance curSpeed = player.getStatusEffect(StatusEffects.SPEED);
			if (curSpeed == null || curSpeed.getDuration() <= 30) {
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.SPEED, 65, 0, true, false, false));
			}
		}

		// Out-of-damage passive Wheel Regeneration based on XP Level (Ao.*.regen in main.js)
		long regenPause = (profile.adaptationMode == MODE_ATTACK) ? 100L : 60L;
		if (nowTick - rt.lastDamagedTick >= regenPause && player.getHealth() < player.getMaxHealth()) {
			int lvl = player.experienceLevel;
			if (lvl >= 20 || (lvl >= 10 && (nowTick % 40L == 0L)) || (lvl >= 5 && (nowTick % 80L == 0L))) {
				float regenAmt = (profile.adaptationMode == MODE_DEFENSE && lvl >= 20) ? 1.5F : 1.0F;
				player.heal(regenAmt);
			}
		}

		// 2. Canon Adaptation Rewards (hf in main.js lines 6786-6895 — 100% particle-free & icon-clean!):
		//    - Fire/Lava Adapted -> seamless Fire Resistance
		if (isPlayerFireAdapted(player)) {
			player.extinguish();
			player.setFireTicks(0);
			StatusEffectInstance fr = player.getStatusEffect(StatusEffects.FIRE_RESISTANCE);
			if (fr == null || fr.getDuration() <= 40) {
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.FIRE_RESISTANCE, 80, 0, true, false, false));
			}
		}

		//    - Drowning Adapted -> seamless Water Breathing while submerged
		if (isKeyAdapted(profile, "env:minecraft:drown") && player.isSubmergedInWater()) {
			if (player.getAir() < player.getMaxAir()) {
				player.setAir(player.getMaxAir());
			}
			StatusEffectInstance wb = player.getStatusEffect(StatusEffects.WATER_BREATHING);
			if (wb == null || wb.getDuration() <= 40) {
				player.addStatusEffect(new StatusEffectInstance(StatusEffects.WATER_BREATHING, 80, 0, true, false, false));
			}
		}

		//    - Blindness / Darkness Adapted -> seamless Night Vision in dark areas (light <= 7)
		if (isKeyAdapted(profile, "effect:minecraft:blindness") || isKeyAdapted(profile, "effect:minecraft:darkness")) {
			ServerWorld sw = player.getEntityWorld();
			int light = Math.max(
					sw.getLightLevel(LightType.BLOCK, player.getBlockPos()),
					sw.getLightLevel(LightType.SKY, player.getBlockPos())
			);
			if (light <= 7) {
				StatusEffectInstance nv = player.getStatusEffect(StatusEffects.NIGHT_VISION);
				if (nv == null || nv.getDuration() <= 260) {
					player.addStatusEffect(new StatusEffectInstance(StatusEffects.NIGHT_VISION, 340, 0, true, false, false));
				}
			}
		}

		//    - Starve / Hunger Adapted -> minimum 6 hunger (3 shanks) so player can always sprint & spin!
		if (isKeyAdapted(profile, "env:minecraft:starve") || isKeyAdapted(profile, "effect:minecraft:hunger")) {
			if (player.getHungerManager().getFoodLevel() < 6) {
				player.getHungerManager().setFoodLevel(6);
			}
		}
	}

	// =========================================================================
	// 6. Tier II Evolved Counters (Parry, Projectile Reflect, Quake, Buff Flip)
	// =========================================================================

	private static void triggerEvolvedCounter(
			ServerPlayerEntity player,
			ServerWorld world,
			DamageSource source,
			PlayerProfile.AdaptationEntry entry,
			float blockedAmount,
			long nowTick,
			PlayerRuntime rt
	) {
		// A. Projectile Reflect (woaReflect)
		if ("proj".equals(entry.category) && source.getSource() instanceof ProjectileEntity proj) {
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
			double speed = Math.max(1.5, vel.length() * 1.6);
			proj.setOwner(player);
			proj.setVelocity(reflectDir.multiply(speed));
			proj.velocityDirty = true;
			return;
		}

		// B. Melee Parry + Slowness/Weakness Stagger (woaParry)
		if ("mob".equals(entry.category) && source.getAttacker() instanceof LivingEntity attacker
				&& attacker != player && attacker.isAlive()) {
			Vec3d push = attacker.getEntityPos().subtract(player.getEntityPos());
			double horiz = Math.hypot(push.x, push.z);
			if (horiz > 1.0E-4) {
				attacker.takeKnockback(1.05, -push.x / horiz, -push.z / horiz);
			}
			attacker.addStatusEffect(new StatusEffectInstance(StatusEffects.SLOWNESS, 60, 1, false, false, true));
			attacker.addStatusEffect(new StatusEffectInstance(StatusEffects.WEAKNESS, 60, 0, false, false, true));
			float counterDmg = Math.min(18.0F, Math.max(3.5F, blockedAmount * 0.45F));
			attacker.damage(world, world.getDamageSources().thorns(player), counterDmg);
			return;
		}

		// C. Impact / Fall / Explosion Quake Shockwave (woaQuake in main.js lines 6428-6432)
		if ("env".equals(entry.category) && blockedAmount >= 4.0F
				&& (entry.key.contains("fall") || entry.key.contains("explosion") || entry.key.contains("anvil"))) {
			float quakeDmg = Math.min(12.0F, blockedAmount * 0.50F);
			Box box = player.getBoundingBox().expand(4.2, 2.5, 4.2);
			for (LivingEntity nearby : world.getEntitiesByClass(LivingEntity.class, box, e -> e != player && e.isAlive() && e instanceof Monster)) {
				Vec3d away = nearby.getEntityPos().subtract(player.getEntityPos());
				double h = Math.hypot(away.x, away.z);
				if (h > 1.0E-4) {
					nearby.takeKnockback(1.35, -away.x / h, -away.z / h);
				}
				nearby.damage(world, world.getDamageSources().playerAttack(player), quakeDmg);
			}
		}

		// D. Elemental Absorb Heal
		if ("env".equals(entry.category) && nowTick - rt.lastHealSoundTick >= 40L && player.getHealth() < player.getMaxHealth()) {
			rt.lastHealSoundTick = nowTick;
			float healAmt = Math.min(3.5F, Math.max(1.0F, blockedAmount * 0.25F));
			player.heal(healAmt);
			playWheelSound(player, HardcoreSounds.WHEEL_HEAL, 0.55F, 1.05F);
		}
	}

	private static void applyFlippedBeneficialBuff(ServerPlayerEntity player, Identifier harmfulId, int amp) {
		String p = harmfulId.getPath();
		int buffAmp = Math.min(2, Math.max(0, amp));
		int dur = 160;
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
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.RESISTANCE, dur, 0, false, false, true));
			player.addStatusEffect(new StatusEffectInstance(StatusEffects.REGENERATION, 100, 0, false, false, true));
		}
	}

	// =========================================================================
	// 7. Divine Undying Emergency Recovery (e_ in main.js lines 5841-5862)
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

		PlayerRuntime rt = runtime(player);
		profile.wheelUndyingReadyTick = nowTick + UNDYING_COOLDOWN_TICKS;
		rt.graceUntilTick = nowTick + UNDYING_HEAL_DELAY_TICKS + UNDYING_GRACE_AFTER_HEAL;
		rt.pendingUndyingHealTick = nowTick + UNDYING_HEAL_DELAY_TICKS;
		rt.shieldTick = nowTick;

		player.setHealth(2.0F); // Survive at 1 heart immediately, then surge to 55% HP 1.0s later (matching main.js!)
		player.extinguish();
		player.setFireTicks(0);
		player.fallDistance = 0.0;
		ProtectionHandler.clearHarmfulEffects(player);
		player.addStatusEffect(new StatusEffectInstance(StatusEffects.ABSORPTION, 160, 1, false, false, true));

		ThreatDescriptor desc = classifyThreat(source, fatalAmount);
		if (desc != null) {
			PlayerProfile.AdaptationEntry entry = ensureOrFindEntry(profile, desc);
			if (entry != null && !entry.adapted) {
				entry.points = round2(entry.points + pointsNeededForTurn(entry.needed));
			}
		}

		profile.totalWheelSteps += 1;
		HardcoreStateManager.save(server);

		playWheelSound(player, HardcoreSounds.WHEEL_UNDYING, 0.90F, 1.0F);
		playWheelSound(player, HardcoreSounds.WHEEL_SPIN, 0.85F, 1.0F);
		broadcastPlayerWheelState(player, ANIM_FAST);
		HardcoreNetworking.sendLightSyncState(player, "", true);
		return true;
	}

	// =========================================================================
	// 8. Authentic Offensive Attack Adaptation, Pierce, Counter & Heal-Cut Wound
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
		if (!profile.wheelEquipped) {
			return baseAmount;
		}

		// 1. Stance Base Melee Multiplier (Ao.attack.melee = 1.3x, Ao.balance.melee = 1.0x, Ao.defense.melee = 0.75x)
		float stanceMult = switch (profile.adaptationMode) {
			case MODE_ATTACK -> 1.30F;
			case MODE_DEFENSE -> 0.75F;
			default -> 1.00F;
		};
		float amount = baseAmount * stanceMult;

		PlayerRuntime rt = runtime(attacker);
		long nowTick = server.getTicks();

		// 2. Counter Strike Multiplier (1.5x when retaliating within 3s of nullifying this target's attack!)
		float counterMult = 1.0F;
		if (rt.counterTargetEntityId == target.getId() && nowTick <= rt.counterUntilTick) {
			rt.counterTargetEntityId = -1;
			counterMult = COUNTER_MULTIPLIER;
		}

		// 3. Authentic Attack Adaptation (woaAttackHit in main.js lines 6265-6278: 4 hits = +1 Attack Spin!)
		Identifier targetId = Registries.ENTITY_TYPE.getId(target.getType());
		String key = "mob:" + targetId.toString();
		String label = target.getType().getName().getString();
		if (label == null || label.isBlank()) {
			label = prettifyPath(targetId.getPath());
		}
		int neededTurns = computeMobTierIndex(target, baseAmount) + 1;

		PlayerProfile.AttackAdaptEntry atkEntry = findAttackEntry(profile, key);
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
				atkEntry.needed = neededTurns;
				atkEntry.turns = 0;
				atkEntry.subHits = 0;
				atkEntry.hits = 0;
				profile.attackAdaptations.add(atkEntry);
			}
		} else if (atkEntry.needed < neededTurns && atkEntry.turns < atkEntry.needed) {
			atkEntry.needed = neededTurns;
		}

		if (atkEntry == null) {
			return amount * counterMult;
		}

		// Advance subHits (min 5 ticks gap) -> every 4 hits (min 40 ticks turn gap) = +1 Attack Spin!
		long lastHit = rt.atkLastHitTick.getOrDefault(key, -9999L);
		if (atkEntry.turns < atkEntry.needed && (nowTick - lastHit) >= ATTACK_HIT_GAP_TICKS) {
			rt.atkLastHitTick.put(key, nowTick);
			int hitStep = (profile.adaptationMode == MODE_ATTACK) ? 2 : 1; // Attack stance analyses enemy guard faster!
			atkEntry.subHits += hitStep;
			atkEntry.updatedAt = System.currentTimeMillis();
			rt.snapshotDirty = true;

			if (atkEntry.subHits >= ATTACK_HITS_PER_TURN && (nowTick - rt.lastAtkTurnTick) >= ATTACK_TURN_GAP_TICKS) {
				atkEntry.subHits = 0;
				atkEntry.turns = Math.min(atkEntry.needed, atkEntry.turns + 1);
				atkEntry.hits = Math.round(((float) atkEntry.turns / Math.max(1, atkEntry.needed)) * 8.0F);
				rt.lastAtkTurnTick = nowTick;
				boolean fullNow = (atkEntry.turns >= atkEntry.needed);
				profile.totalWheelSteps += (fullNow ? 8 : 1);
				HardcoreStateManager.save(server);

				if (rt.landing == null) {
					if (fullNow) {
						playWheelSound(attacker, HardcoreSounds.WHEEL_ADAPTED, 0.82F, 1.10F);
						broadcastPlayerWheelState(attacker, ANIM_FULL);
					} else {
						playWheelSound(attacker, HardcoreSounds.WHEEL_SPIN, 0.65F, 1.10F);
						broadcastPlayerWheelState(attacker, ANIM_STEP);
					}
				}
				HardcoreNetworking.sendLightSyncState(attacker, "", true);
			}
		}

		float progress = MathHelper.clamp((float) atkEntry.turns / (float) Math.max(1, atkEntry.needed), 0.0F, 1.0F);
		if (progress <= 0.0F) {
			return amount * counterMult;
		}

		// Apply Heal-Cut Wound on target (cuts enemy healing/regeneration by up to 75% for 10s!)
		float cut = Math.min(HEAL_CUT_MAX, HEAL_CUT_MAX * progress);
		if (cut > 0.02F) {
			ACTIVE_WOUNDS.put(target.getUuid(), new WoundEntry(cut, nowTick + HEAL_CUT_TICKS));
		}

		// Adaptive bonus (+30% at full adaptation) + Armor & Resistance Pierce (woaPierce in main.js lines 6298-6308)
		float boosted = amount * (1.0F + ATTACK_BONUS_MAX * progress);
		if (progress >= 0.25F) {
			float armor = Math.min(30.0F, Math.max(0.0F, target.getArmor()));
			float armorBlock = Math.min(0.80F, armor * 0.032F);
			StatusEffectInstance res = target.getStatusEffect(StatusEffects.RESISTANCE);
			float resBlock = (res != null && res.getAmplifier() < 4)
					? Math.min(0.80F, (res.getAmplifier() + 1) * 0.20F) : 0.0F;
			float remainingFactor = Math.max(0.20F, (1.0F - armorBlock * 0.80F) * (1.0F - resBlock));
			float fullPierced = boosted / remainingFactor;
			boosted = MathHelper.lerp(progress, boosted, Math.min(boosted * 3.5F, fullPierced));
		}

		return boosted * counterMult;
	}

	/**
	 * Applies Heal-Cut Wound reduction on enemies struck by Attack-Adapted players ({@code woaHealCut}).
	 */
	public static float modifyEntityHealing(LivingEntity entity, float healAmount) {
		if (healAmount <= 0.0F || ACTIVE_WOUNDS.isEmpty()) {
			return healAmount;
		}
		if (!(entity.getEntityWorld() instanceof ServerWorld sw)) {
			return healAmount;
		}
		WoundEntry wound = ACTIVE_WOUNDS.get(entity.getUuid());
		if (wound == null) {
			return healAmount;
		}
		if (sw.getServer().getTicks() > wound.untilTick()) {
			ACTIVE_WOUNDS.remove(entity.getUuid());
			return healAmount;
		}
		return Math.max(0.0F, healAmount * (1.0F - wound.cutFraction()));
	}

	// =========================================================================
	// 9. Slot Capacity, Locking & Broadcast Helpers
	// =========================================================================

	private static PlayerProfile.AdaptationEntry ensureOrFindEntry(PlayerProfile profile, ThreatDescriptor desc) {
		PlayerProfile.AdaptationEntry entry = findAdaptation(profile, desc.key());
		if (entry != null) {
			if ((entry.label == null || entry.label.isBlank()) && desc.label() != null) {
				entry.label = desc.label();
			}
			return entry;
		}
		if (!ensureAdaptationCapacity(profile)) {
			return null;
		}
		entry = new PlayerProfile.AdaptationEntry();
		entry.key = desc.key();
		entry.category = desc.category();
		entry.label = desc.label();
		entry.needed = desc.needed();
		entry.tierIndex = desc.tierIndex();
		entry.evoNeeded = Math.max(2, desc.needed());
		entry.turns = 0;
		entry.points = 0.0;
		entry.evoTurns = 0;
		entry.evoPoints = 0.0;
		entry.adapted = false;
		entry.evolved = false;
		entry.locked = false;
		entry.updatedAt = System.currentTimeMillis();
		profile.adaptations.add(entry);
		return entry;
	}

	private static PlayerProfile.AdaptationEntry findAdaptation(PlayerProfile profile, String key) {
		for (PlayerProfile.AdaptationEntry e : profile.adaptations) {
			if (key.equals(e.key)) {
				return e;
			}
		}
		return null;
	}

	private static PlayerProfile.AdaptationEntry findAdaptedFireEntry(PlayerProfile profile) {
		for (PlayerProfile.AdaptationEntry e : profile.adaptations) {
			if (e.adapted && FIRE_FAMILY_KEYS.contains(e.key)) {
				return e;
			}
		}
		return null;
	}

	private static boolean isKeyAdapted(PlayerProfile profile, String key) {
		PlayerProfile.AdaptationEntry e = findAdaptation(profile, key);
		return e != null && e.adapted;
	}

	private static PlayerProfile.AttackAdaptEntry findAttackEntry(PlayerProfile profile, String key) {
		for (PlayerProfile.AttackAdaptEntry e : profile.attackAdaptations) {
			if (key.equals(e.key)) {
				return e;
			}
		}
		return null;
	}

	private static boolean ensureAdaptationCapacity(PlayerProfile profile) {
		int max = Math.max(4, profile.adaptationMaxSlots);
		while (profile.adaptations.size() >= max) {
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

	private static double round2(double v) {
		return Math.round(v * 100.0) / 100.0;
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
