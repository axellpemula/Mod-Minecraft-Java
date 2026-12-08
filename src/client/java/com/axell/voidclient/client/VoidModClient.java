package com.axell.voidclient.client;

import org.lwjgl.glfw.GLFW;

import com.axell.voidclient.VoidMod;
import com.axell.voidclient.builder.HouseBuilderCatalog;
import com.axell.voidclient.client.autopilot.AutoPilotController;
import com.axell.voidclient.client.autopilot.BotCursor;
import com.axell.voidclient.client.compat.ClientCompat;
import com.axell.voidclient.client.gui.BlueprintScannerScreen;
import com.axell.voidclient.client.gui.BuilderWandScreen;
import com.axell.voidclient.client.gui.GuiVectorRenderer;
import com.axell.voidclient.client.gui.RadialWheelScreen;
import com.axell.voidclient.client.gui.SystemQuestScreen;
import com.axell.voidclient.client.gui.VoidBackpackScreen;
import com.axell.voidclient.client.gui.dashboard.VoidDashboardScreen;
import com.axell.voidclient.client.mixin.ClientWorldPropertiesAccessor;
import com.axell.voidclient.client.render.BuilderPreviewWorldRenderer;
import com.axell.voidclient.client.render.ShadowSoldierFeatureRenderer;
import com.axell.voidclient.client.render.ShadowSoldierVisuals;
import com.axell.voidclient.client.render.WaypointWorldRenderer;
import com.axell.voidclient.client.meteor.VoidCore;
import com.axell.voidclient.client.render.WheelOfAdaptationFeatureRenderer;
import com.axell.voidclient.network.VoidNetworking;
import com.google.gson.JsonObject;

import net.fabricmc.api.ClientModInitializer;
import net.fabricmc.fabric.api.client.event.lifecycle.v1.ClientTickEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayConnectionEvents;
import net.fabricmc.fabric.api.client.networking.v1.ClientPlayNetworking;
import net.fabricmc.fabric.api.client.rendering.v1.LivingEntityFeatureRendererRegistrationCallback;
import net.fabricmc.fabric.api.client.rendering.v1.hud.HudElementRegistry;
import net.fabricmc.fabric.api.client.screen.v1.ScreenEvents;
import net.minecraft.ChatFormatting;
import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.entity.player.AvatarRenderer;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;

public class VoidModClient implements ClientModInitializer {
	public static KeyMapping openDashboardKey;
	public static KeyMapping toggleFullbrightKey;
	public static KeyMapping radialWheelKey;
	public static KeyMapping timeStopKey;
	public static KeyMapping systemQuestKey;
	public static KeyMapping shadowAriseKey;
	public static KeyMapping hunterSkillKey;
	public static KeyMapping voidBackpackKey;

	public static KeyMapping getRadialWheelKey() {
		return radialWheelKey;
	}

	public static String getKeyLabel(KeyMapping kb, String fallback) {
		if (kb == null || kb.isUnbound()) {
			return "NONE";
		}
		String raw = kb.getTranslatedKeyMessage().getString();
		return (raw == null || raw.isBlank()) ? fallback : raw.toUpperCase();
	}

	public static String getInventoryKeyLabel() {
		Minecraft mc = Minecraft.getInstance();
		return (mc != null && mc.options != null) ? getKeyLabel(mc.options.keyInventory, "E") : "E";
	}

	public static String getPerspectiveKeyLabel() {
		Minecraft mc = Minecraft.getInstance();
		return (mc != null && mc.options != null) ? getKeyLabel(mc.options.keyTogglePerspective, "F5") : "F5";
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
		com.axell.voidclient.client.compat.MixinAudit.install(); // CI only (-Dvoid.mixinAudit=true)
		GuiVectorRenderer.init();
		// module system (Combat/Player/Movement/Render/World/Misc), ported from Meteor Client
		VoidCore.init();

		openDashboardKey = ClientCompat.registerKey("key.void_client.open_menu", GLFW.GLFW_KEY_H);

		toggleFullbrightKey = ClientCompat.registerKey("key.void_client.toggle_fullbright", GLFW.GLFW_KEY_G);

		radialWheelKey = ClientCompat.registerKey("key.void_client.radial_wheel", GLFW.GLFW_KEY_R);

		timeStopKey = ClientCompat.registerKey("key.void_client.time_stop", GLFW.GLFW_KEY_V);

		systemQuestKey = ClientCompat.registerKey("key.void_client.system_quest", GLFW.GLFW_KEY_J);

		shadowAriseKey = ClientCompat.registerKey("key.void_client.shadow_arise", GLFW.GLFW_KEY_Z);

		hunterSkillKey = ClientCompat.registerKey("key.void_client.hunter_skill", GLFW.GLFW_KEY_X);

		voidBackpackKey = ClientCompat.registerKey("key.void_client.void_backpack", GLFW.GLFW_KEY_B);

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.SyncStateS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyJson(payload.json());
				applyClientWorldHardcore(context.client());
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.OpenScreenS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyJson(payload.json());
				applyClientWorldHardcore(context.client());
				if (!ReturnByDeathClientController.isActive()
						&& !(context.client().screen instanceof VoidDashboardScreen)) {
					context.client().setScreen(new VoidDashboardScreen());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.OpenBuilderScreenS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyJson(payload.json());
				applyClientWorldHardcore(context.client());
				if (!ReturnByDeathClientController.isActive()
						&& !(context.client().screen instanceof BuilderWandScreen)) {
					ClientStateSnapshot.INSTANCE.builderInspectMode = false;
					context.client().getSoundManager().play(
							SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.18F));
					context.client().setScreen(new BuilderWandScreen());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.OpenScannerScreenS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyJson(payload.json());
				applyClientWorldHardcore(context.client());
				if (!ReturnByDeathClientController.isActive()
						&& !(context.client().screen instanceof BlueprintScannerScreen)) {
					context.client().getSoundManager().play(
							SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.26F));
					context.client().setScreen(new BlueprintScannerScreen());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.CustomBlueprintsSyncS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> HouseBuilderCatalog.applySyncedCustomBlueprintsJson(payload.json()));
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.VoidBackpackSyncS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> {
				ClientStateSnapshot.INSTANCE.applyBackpackSync(
						payload.items(),
						payload.flags(),
						payload.toast(),
						payload.toastOk()
				);
				if (payload.openScreen()
						&& !ReturnByDeathClientController.isActive()
						&& !(context.client().screen instanceof VoidBackpackScreen)) {
					context.client().getSoundManager().play(
							SimpleSoundInstance.forUI(SoundEvents.BUNDLE_DROP_CONTENTS, 1.08F));
					context.client().setScreen(new VoidBackpackScreen());
				}
			});
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.RewindEventS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> ReturnByDeathClientController.handleServerPayload(payload.json()));
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.TimeStopEventS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> TimeStopClientController.handleServerPayload(payload.json()));
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.WheelSyncS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> WheelClientController.handleServerSync(
					payload.entityId(),
					payload.equipped(),
					payload.mode(),
					payload.totalSteps(),
					payload.animKind()
			));
		});

		ClientPlayNetworking.registerGlobalReceiver(VoidNetworking.SystemEventS2CPayload.ID, (payload, context) -> {
			context.client().execute(() -> SystemQuestClientController.handleServerEvent(payload.json()));
		});

		LivingEntityFeatureRendererRegistrationCallback.EVENT.register((entityType, entityRenderer, registrationHelper, context) -> {
			if (entityRenderer instanceof AvatarRenderer<?> playerRenderer) {
				registrationHelper.register(new WheelOfAdaptationFeatureRenderer(playerRenderer));
			} else {
				ShadowSoldierFeatureRenderer.registerFor(registrationHelper, entityRenderer);
			}
		});

		ClientPlayConnectionEvents.DISCONNECT.register((handler, client) -> {
			client.execute(() -> {
				ReturnByDeathClientController.reset();
				TimeStopClientController.reset();
				AutoPilotController.reset();
				CombatAimClientController.reset();
				SystemQuestClientController.reset();
				ClientStateSnapshot.INSTANCE.resetOnDisconnect();
			});
		});

		HudElementRegistry.addLast(
				Identifier.fromNamespaceAndPath(VoidMod.MOD_ID, "overlay"),
				(ctx, tickCounter) -> {
					WaypointWorldRenderer.renderHud(ctx);
					ReturnByDeathClientController.renderAct3HudOverlay(ctx, tickCounter);
					TimeStopClientController.renderTimeStopHud(ctx, tickCounter);
					CombatAimClientController.renderAimHud(ctx, tickCounter);
					SystemQuestClientController.renderHud(ctx, tickCounter);
					BuilderPreviewWorldRenderer.renderHud(ctx);
					AutoPilotController.renderHud(ctx);
				}
		);

		// Meteor account manager: "Accounts" button on the multiplayer screen
		com.axell.voidclient.client.gui.MultiplayerAccountsButton.register();

		// Auto Pilot's visible mouse cursor inside the menus it opens
		ScreenEvents.AFTER_INIT.register((client, screen, scaledWidth, scaledHeight) ->
				ScreenEvents.afterRender(screen).register((scr, ctx, mouseX, mouseY, tickDelta) -> BotCursor.render(scr, ctx)));

		ClientTickEvents.END_CLIENT_TICK.register(client -> {
			applyClientWorldHardcore(client);
			ReturnByDeathClientController.onClientTick(client);
			TimeStopClientController.onClientTick(client);
			AutoPilotController.onClientTick(client);
			SystemQuestClientController.onClientTick(client);
			ShadowSoldierVisuals.tickClientShadowParticles(client);
			if (ReturnByDeathClientController.isActive()) {
				return;
			}

			while (openDashboardKey.consumeClick()) {
				if (client.player == null) continue;
				if (client.screen instanceof VoidDashboardScreen) {
					client.setScreen(null);
				} else if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
					ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("request_open", "{}"));
				}
			}

			while (radialWheelKey.consumeClick()) {
				if (client.player == null) continue;
				if (client.screen instanceof RadialWheelScreen) {
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.95F));
					client.setScreen(null);
				} else if (client.screen == null) {
					if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
						ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("refresh", "{}"));
					}
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.25F));
					client.setScreen(new RadialWheelScreen());
				}
			}

			while (toggleFullbrightKey.consumeClick()) {
				if (client.player == null) continue;
				boolean next = !ClientStateSnapshot.INSTANCE.fullbright;
				ClientStateSnapshot.INSTANCE.fullbright = next;
				client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, next ? 1.2F : 0.9F));
				client.gui.setOverlayMessage(
						Component.literal("☀ Fullbright: ").withStyle(ChatFormatting.GOLD)
								.append(Component.literal(next ? "ON" : "OFF").withStyle(next ? ChatFormatting.GREEN : ChatFormatting.RED)),
						false
				);
				if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
					JsonObject obj = new JsonObject();
					obj.addProperty("value", next);
					ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("toggle_fullbright", obj.toString()));
				}
			}

			while (timeStopKey.consumeClick()) {
				if (client.player == null || client.screen != null) continue;
				if (!ClientStateSnapshot.INSTANCE.timeStopEnabled && !ClientStateSnapshot.INSTANCE.timeStopActive) {
					String menuKey = getKeyLabel(openDashboardKey, "H");
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.75F));
					client.gui.setOverlayMessage(
							Component.literal("⏸ Time Stop is OFF · Enable in [" + menuKey + "] → Protection").withStyle(ChatFormatting.GRAY),
							false
					);
					continue;
				}
				if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
					ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("trigger_timestop", "{}"));
				}
			}

			while (systemQuestKey.consumeClick()) {
				if (client.player == null) continue;
				if (client.screen instanceof SystemQuestScreen) {
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.92F));
					client.setScreen(null);
				} else if (!ClientStateSnapshot.INSTANCE.systemMasterEnabled) {
					String menuKey = getKeyLabel(openDashboardKey, "H");
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.72F));
					client.gui.setOverlayMessage(
							Component.literal("⚙ System Quest is OFF · Enable in [" + menuKey + "] → System Quest").withStyle(ChatFormatting.GRAY),
							false
					);
				} else if (!ClientStateSnapshot.INSTANCE.systemAwakened) {
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.76F));
					client.gui.setOverlayMessage(
							Component.literal("« ... » System is still dormant.").withStyle(ChatFormatting.DARK_AQUA, ChatFormatting.ITALIC),
							false
					);
				} else if (client.screen == null || client.screen instanceof VoidDashboardScreen) {
					if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
						ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("refresh", "{}"));
					}
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_CHIME, 1.32F));
					client.setScreen(new SystemQuestScreen());
				}
			}

			while (shadowAriseKey.consumeClick()) {
				if (client.player == null || client.screen != null) continue;
				ClientStateSnapshot st = ClientStateSnapshot.INSTANCE;
				if (!st.systemMasterEnabled || !st.systemAwakened || !st.systemEnabled) continue;
				if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
					ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("system_arise_key", "{}"));
				}
			}

			while (hunterSkillKey.consumeClick()) {
				if (client.player == null || client.screen != null) continue;
				ClientStateSnapshot st = ClientStateSnapshot.INSTANCE;
				if (!st.systemMasterEnabled || !st.systemAwakened || !st.systemEnabled) continue;
				if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
					ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("system_cast_skill", "{}"));
				}
			}

			while (voidBackpackKey.consumeClick()) {
				if (client.player == null) continue;
				if (client.screen instanceof VoidBackpackScreen) {
					client.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 0.92F));
					client.setScreen(null);
				} else if (client.screen == null || client.screen instanceof VoidDashboardScreen) {
					if (ClientPlayNetworking.canSend(VoidNetworking.ActionC2SPayload.ID)) {
						ClientPlayNetworking.send(new VoidNetworking.ActionC2SPayload("backpack_open", "{}"));
					}
				}
			}
		});
	}

	private static void applyClientWorldHardcore(Minecraft client) {
		if (client == null || client.level == null || !ClientStateSnapshot.INSTANCE.hasSyncedWorldHardcore) {
			return;
		}
		if (client.level.getLevelData() instanceof ClientWorldPropertiesAccessor accessor) {
			accessor.void$setHardcore(ClientStateSnapshot.INSTANCE.worldHardcore);
		}
	}
}
