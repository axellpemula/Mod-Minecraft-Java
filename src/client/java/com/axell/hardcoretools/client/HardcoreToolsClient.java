package com.axell.hardcoretools.client;

import org.lwjgl.glfw.GLFW;

import com.axell.hardcoretools.HardcoreToolsMod;
import com.axell.hardcoretools.builder.HouseBuilderCatalog;
import com.axell.hardcoretools.client.gui.BlueprintScannerScreen;
import com.axell.hardcoretools.client.gui.BuilderWandScreen;
import com.axell.hardcoretools.client.gui.GuiVectorRenderer;
import com.axell.hardcoretools.client.gui.HardcoreDashboardScreen;
import com.axell.hardcoretools.client.gui.RadialWheelScreen;
import com.axell.hardcoretools.client.gui.SystemQuestScreen;
import com.axell.hardcoretools.client.gui.VoidBackpackScreen;
import com.axell.hardcoretools.client.mixin.ClientWorldPropertiesAccessor;
import com.axell.hardcoretools.client.render.BuilderPreviewWorldRenderer;
import com.axell.hardcoretools.client.render.ShadowSoldierFeatureRenderer;
import com.axell.hardcoretools.client.render.ShadowSoldierVisuals;
import com.axell.hardcoretools.client.render.WaypointWorldRenderer;
import com.axell.hardcoretools.client.render.WheelOfAdaptationFeatureRenderer;
import com.axell.hardcoretools.network.HardcoreNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.minecraft.client.MinecraftClient;
import net.minecraft.client.option.KeyBinding;
import net.minecraft.client.render.entity.PlayerEntityRenderer;
import net.minecraft.client.sound.PositionedSoundInstance;
import net.minecraft.client.util.InputUtil;
import net.minecraft.sound.SoundEvents;
import net.minecraft.text.Text;
import net.minecraft.util.Formatting;
import net.minecraft.util.Identifier;

public class HardcoreToolsClient implements ClientModInitializer {
	public static final KeyBinding.Category KEY_CATEGORY = KeyBinding.Category.create(
			Identifier.of(HardcoreToolsMod.MOD_ID, "main")
	);

	public static KeyBinding openDashboardKey;
	public static KeyBinding toggleFullbrightKey;
	public static KeyBinding radialWheelKey;
	public static KeyBinding timeStopKey;
	public static KeyBinding systemQuestKey;
	public static KeyBinding shadowAriseKey;
	public static KeyBinding hunterSkillKey;
	public static KeyBinding voidBackpackKey;

	public static KeyBinding getRadialWheelKey() {
		return radialWheelKey;
	}

	public static String getKeyLabel(KeyBinding kb, String fallback) {
		if (kb == null || kb.isUnbound()) {
			return "NONE";
		}
		String raw = kb.getBoundKeyLocalizedText().getString();
		return (raw == null || raw.isBlank()) ? fallback : raw.toUpperCase();
	}

	public static String getInventoryKeyLabel() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return (mc != null && mc.options != null) ? getKeyLabel(mc.options.inventoryKey, "E") : "E";
	}

	public static String getPerspectiveKeyLabel() {
		MinecraftClient mc = MinecraftClient.getInstance();
		return (mc != null && mc.options != null) ? getKeyLabel(mc.options.togglePerspectiveKey, "F5") : "F5";
	}

	/**
	 * Replaces keybind placeholders (and server-sent default key tags) with the player's actual bound keys.
	 */
	public static String resolveDynamicKeyTokens(String text) {
		if (text == null || text.isEmpty()) {
			return "";
		}
		String kMenu = "[" + getKeyLabel(openDashboardKey, "H") + "]";
		String kWheel = "[" + getKeyLabel(radialWheelKey, "R") + "]";
		String kFb = "[" + getKeyLabel(toggleFullbrightKey, "G") + "]";
		String kTs = "[" + getKeyLabel(timeStopKey, "V") + "]";
		String kSys = "[" + getKeyLabel(systemQuestKey, "J") + "]";
		String kArise = "[" + getKeyLabel(shadowAriseKey, "Z") + "]";
		String kSkill = "[" + getKeyLabel(hunterSkillKey, "X") + "]";
		String kBp = "[" + getKeyLabel(voidBackpackKey, "B") + "]";
		String kInv = "[" + getInventoryKeyLabel() + "]";
		String kPersp = "[" + getPerspectiveKeyLabel() + "]";

		return text
				.replace("{KEY_MENU}", kMenu)
				.replace("{KEY_WHEEL}", kWheel)
				.replace("{KEY_FULLBRIGHT}", kFb)
				.replace("{KEY_TIMESTOP}", kTs)
				.replace("{KEY_SYSTEM}", kSys)
				.replace("{KEY_ARISE}", kArise)
				.replace("{KEY_SKILL}", kSkill)
				.replace("{KEY_BACKPACK}", kBp)
				.replace("{KEY_INV}", kInv)
				.replace("{KEY_PERSP}", kPersp);
	}

	@Override
	public void onInitializeClient() {
		GuiVectorRenderer.init();

		openDashboardKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.hardcore_tools.open_menu",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_H,
				KEY_CATEGORY
		));

		toggleFullbrightKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.hardcore_tools.toggle_fullbright",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_G,
				KEY_CATEGORY
		));

		radialWheelKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.hardcore_tools.radial_wheel",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_R,
				KEY_CATEGORY
		));

		timeStopKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.hardcore_tools.time_stop",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_V,
				KEY_CATEGORY
		));

		systemQuestKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.hardcore_tools.system_quest",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_J,
				KEY_CATEGORY
		));

		shadowAriseKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.hardcore_tools.shadow_arise",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_Z,
				KEY_CATEGORY
		));

		hunterSkillKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.hardcore_tools.hunter_skill",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_X,
				KEY_CATEGORY
		));

		voidBackpackKey = KeyBindingHelper.registerKeyBinding(new KeyBinding(
				"key.hardcore_tools.void_backpack",
				InputUtil.Type.KEYSYM,
				GLFW.GLFW_KEY_B,
				KEY_CATEGORY
		));

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.SyncStateS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyJson(payload.json());
				applyClientWorldHardcore(context.client());
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.OpenScreenS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyJson(payload.json());
				applyClientWorldHardcore(context.client());
				if (!ReturnByDeathClientController.isActive()
						&& !(context.client().currentScreen instanceof HardcoreDashboardScreen)) {
					context.client().setScreen(new HardcoreDashboardScreen());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.OpenBuilderScreenS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyJson(payload.json());
				applyClientWorldHardcore(context.client());
				if (!ReturnByDeathClientController.isActive()
						&& !(context.client().currentScreen instanceof BuilderWandScreen)) {
					ClientStateSnapshot.INSTANCE.builderInspectMode = false;
					context.client().getSoundManager().play(
							PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.18F));
					context.client().setScreen(new BuilderWandScreen());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.OpenScannerScreenS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyJson(payload.json());
				applyClientWorldHardcore(context.client());
				if (!ReturnByDeathClientController.isActive()
						&& !(context.client().currentScreen instanceof BlueprintScannerScreen)) {
					context.client().getSoundManager().play(
							PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.26F));
					context.client().setScreen(new BlueprintScannerScreen());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.CustomBlueprintsSyncS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> HouseBuilderCatalog.applySyncedCustomBlueprintsJson(payload.json()));
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.VoidBackpackSyncS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyBackpackSync(
						payload.items(),
						payload.flags(),
						payload.toast(),
						payload.toastOk()
				);
				if (payload.openScreen()
						&& !ReturnByDeathClientController.isActive()
						&& !(context.client().currentScreen instanceof VoidBackpackScreen)) {
					context.client().getSoundManager().play(
							PositionedSoundInstance.ui(SoundEvents.ITEM_BUNDLE_DROP_CONTENTS, 1.08F));
					context.client().setScreen(new VoidBackpackScreen());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.RewindEventS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> ReturnByDeathClientController.handleServerPayload(payload.json()));
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.TimeStopEventS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> TimeStopClientController.handleServerPayload(payload.json()));
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.WheelSyncS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> WheelClientController.handleServerSync(
					payload.entityId(),
					payload.equipped(),
					payload.mode(),
					payload.totalSteps(),
					payload.animKind()
			));
		});

		ClientPlayNetworking.registerGlobalReceiver(HardcoreNetworking.SystemEventS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> SystemQuestClientController.handleServerEvent(payload.json()));
		});

		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, registrationHelper, context) -> {
			if (entityRenderer instanceof PlayerEntityRenderer<?> playerRenderer) {
				registrationHelper.register(new WheelOfAdaptationFeatureRenderer(playerRenderer));
			} else {
				ShadowSoldierFeatureRenderer.registerFor(registrationHelper, entityRenderer);
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			client.execute(() -> {
				ReturnByDeathClientController.reset();
				TimeStopClientController.reset();
				CombatAimClientController.reset();
				SystemQuestClientController.reset();
				ClientStateSnapshot.INSTANCE.resetOnDisconnect();
			});
		});

		HudElementRegistry.addLast(
				Identifier.of(HardcoreToolsMod.MOD_ID, "overlay"),
				(ctx, tickCounter) -> {
					WaypointWorldRenderer.renderHud(ctx);
					ReturnByDeathClientController.renderAct3HudOverlay(ctx, tickCounter);
					TimeStopClientController.renderTimeStopHud(ctx, tickCounter);
					CombatAimClientController.renderAimHud(ctx, tickCounter);
					SystemQuestClientController.renderHud(ctx, tickCounter);
					BuilderPreviewWorldRenderer.renderHud(ctx);
				}
		);

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			applyClientWorldHardcore(client);
			ReturnByDeathClientController.onClientTick(client);
			TimeStopClientController.onClientTick(client);
			SystemQuestClientController.onClientTick(client);
			ShadowSoldierVisuals.tickClientShadowParticles(client);
			if (ReturnByDeathClientController.isActive()) {
				return;
			}

			while (openDashboardKey.wasPressed()) {
				if (client.player == null) continue;
				if (client.currentScreen instanceof HardcoreDashboardScreen) {
					client.setScreen(null);
				} else if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
					ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("request_open", "{}"));
				}
			}

			while (radialWheelKey.wasPressed()) {
				if (client.player == null) continue;
				if (client.currentScreen instanceof RadialWheelScreen) {
					client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 0.95F));
					client.setScreen(null);
				} else if (client.currentScreen == null) {
					if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
						ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("refresh", "{}"));
					}
					client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 1.25F));
					client.setScreen(new RadialWheelScreen());
				}
			}

			while (toggleFullbrightKey.wasPressed()) {
				if (client.player == null) continue;
				boolean next = !ClientStateSnapshot.INSTANCE.fullbright;
				ClientStateSnapshot.INSTANCE.fullbright = next;
				client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, next ? 1.2F : 0.9F));
				client.inGameHud.setOverlayMessage(
						Text.literal("☀ Fullbright: ").formatted(Formatting.GOLD)
								.append(Text.literal(next ? "ON" : "OFF").formatted(next ? Formatting.GREEN : Formatting.RED)),
						false
				);
				if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
					JsonObject obj = new JsonObject();
					obj.addProperty("value", next);
					ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("toggle_fullbright", obj.toString()));
				}
			}

			while (timeStopKey.wasPressed()) {
				if (client.player == null || client.currentScreen != null) continue;
				if (!ClientStateSnapshot.INSTANCE.timeStopEnabled && !ClientStateSnapshot.INSTANCE.timeStopActive) {
					String menuKey = getKeyLabel(openDashboardKey, "H");
					client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 0.75F));
					client.inGameHud.setOverlayMessage(
							Text.literal("⏸ Time Stop is OFF · Enable in [" + menuKey + "] → Protection").formatted(Formatting.GRAY),
							false
					);
					continue;
				}
				if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
					ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("trigger_timestop", "{}"));
				}
			}

			while (systemQuestKey.wasPressed()) {
				if (client.player == null) continue;
				if (client.currentScreen instanceof SystemQuestScreen) {
					client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 0.92F));
					client.setScreen(null);
				} else if (!ClientStateSnapshot.INSTANCE.systemMasterEnabled) {
					String menuKey = getKeyLabel(openDashboardKey, "H");
					client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 0.72F));
					client.inGameHud.setOverlayMessage(
							Text.literal("⚙ System Quest is OFF · Enable in [" + menuKey + "] → System Quest").formatted(Formatting.GRAY),
							false
					);
				} else if (!ClientStateSnapshot.INSTANCE.systemAwakened) {
					client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 0.76F));
					client.inGameHud.setOverlayMessage(
							Text.literal("« ... » System is still dormant.").formatted(Formatting.DARK_AQUA, Formatting.ITALIC),
							false
					);
				} else if (client.currentScreen == null || client.currentScreen instanceof HardcoreDashboardScreen) {
					if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
						ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("refresh", "{}"));
					}
					client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.BLOCK_AMETHYST_BLOCK_CHIME, 1.32F));
					client.setScreen(new SystemQuestScreen());
				}
			}

			while (shadowAriseKey.wasPressed()) {
				if (client.player == null || client.currentScreen != null) continue;
				ClientStateSnapshot st = ClientStateSnapshot.INSTANCE;
				if (!st.systemMasterEnabled || !st.systemAwakened || !st.systemEnabled) continue;
				if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
					ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("system_arise_key", "{}"));
				}
			}

			while (hunterSkillKey.wasPressed()) {
				if (client.player == null || client.currentScreen != null) continue;
				ClientStateSnapshot st = ClientStateSnapshot.INSTANCE;
				if (!st.systemMasterEnabled || !st.systemAwakened || !st.systemEnabled) continue;
				if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
					ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("system_cast_skill", "{}"));
				}
			}

			while (voidBackpackKey.wasPressed()) {
				if (client.player == null) continue;
				if (client.currentScreen instanceof VoidBackpackScreen) {
					client.getSoundManager().play(PositionedSoundInstance.ui(SoundEvents.UI_BUTTON_CLICK, 0.92F));
					client.setScreen(null);
				} else if (client.currentScreen == null || client.currentScreen instanceof HardcoreDashboardScreen) {
					if (ClientPlayNetworking.canSend(HardcoreNetworking.ActionC2SPayload.ID)) {
						ClientPlayNetworking.send(new HardcoreNetworking.ActionC2SPayload("backpack_open", "{}"));
					}
				}
			}
		});
	}

	private static void applyClientWorldHardcore(MinecraftClient client) {
		if (client == null || client.world == null || !ClientStateSnapshot.INSTANCE.hasSyncedWorldHardcore) {
			return;
		}
		if (client.world.getLevelProperties() instanceof ClientWorldPropertiesAccessor accessor) {
			accessor.hardcoreTools$setHardcore(ClientStateSnapshot.INSTANCE.worldHardcore);
		}
	}
}
