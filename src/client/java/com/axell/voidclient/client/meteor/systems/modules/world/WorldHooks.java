/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/BrewingStandScreenMixin.java
 * Shared bodies of the World module mixin hooks (mixins can't call each other, so the logic lives outside the mixin package).
 */

package com.axell.voidclient.client.meteor.systems.modules.world;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import com.axell.voidclient.client.meteor.settings.Setting;
import com.axell.voidclient.client.meteor.utils.render.color.Color;
import com.axell.voidclient.client.meteor.utils.render.color.SettingColor;
import net.minecraft.ChatFormatting;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.level.material.FluidState;
import org.joml.Vector4f;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.gui.screens.inventory.AbstractFurnaceScreen;
import net.minecraft.client.gui.screens.inventory.BrewingStandScreen;
import net.minecraft.world.inventory.AbstractFurnaceMenu;
import net.minecraft.world.inventory.BrewingStandMenu;

public final class WorldHooks {
	private WorldHooks() {
	}

	/** Meteor overrides containerTick in BrewingStandScreen / AbstractFurnaceScreen; Void hooks AbstractContainerScreen#tick. */
	public static void containerTick(AbstractContainerScreen<?> screen) {
		if (screen instanceof BrewingStandScreen && screen.getMenu() instanceof BrewingStandMenu menu) {
			AutoBrewer autoBrewer = ModuleHooks.get(AutoBrewer.class);
			if (autoBrewer != null && autoBrewer.isActive()) autoBrewer.tick(menu);
		} else if (screen instanceof AbstractFurnaceScreen<?> && screen.getMenu() instanceof AbstractFurnaceMenu menu) {
			AutoSmelter autoSmelter = ModuleHooks.get(AutoSmelter.class);
			if (autoSmelter != null && autoSmelter.isActive()) autoSmelter.tick(menu);
		}
	}

	public static void containerClose(AbstractContainerScreen<?> screen) {
		if (!(screen instanceof BrewingStandScreen)) return;
		AutoBrewer autoBrewer = ModuleHooks.get(AutoBrewer.class);
		if (autoBrewer != null && autoBrewer.isActive()) autoBrewer.onBrewingStandClose();
	}

	public static boolean ignoreBorder() {
		Collisions collisions = ModuleHooks.get(Collisions.class);
		return collisions != null && collisions.ignoreBorder();
	}

	public static boolean noGhostPlacing() {
		NoGhostBlocks noGhostBlocks = ModuleHooks.get(NoGhostBlocks.class);
		return noGhostBlocks != null && noGhostBlocks.isActive() && noGhostBlocks.placing.get();
	}

	// Ambience (Meteor: BiomeColorsMixin, BlockColorsMixin, FogRendererMixin, LevelRendererMixin, SkyRendererMixin, LightningBoltRendererMixin, FluidRendererMixin)

	/** The active Ambience module, or null. */
	public static Ambience ambience() {
		Ambience ambience = ModuleHooks.get(Ambience.class);
		return ambience != null && ambience.isActive() ? ambience : null;
	}

	/** Custom color for the setting pair, or {@code original} when Ambience / the toggle is off. */
	public static int ambienceColor(int original, java.util.function.Function<Ambience, Setting<Boolean>> toggle, java.util.function.Function<Ambience, Setting<SettingColor>> color) {
		Ambience ambience = ambience();
		return ambience != null && toggle.apply(ambience).get() ? color.apply(ambience).get().getPacked() : original;
	}

	public static int foliageColor(int original) {
		return ambienceColor(original, a -> a.customFoliageColor, a -> a.foliageColor);
	}

	public static int cloudColor(int original) {
		return ambienceColor(original, a -> a.customCloudColor, a -> a.cloudColor);
	}

	public static Vector4f fogColor(Vector4f original) {
		Ambience ambience = ambience();
		return ambience != null && ambience.customFogColor.get() ? ambience.fogColor.get().getVec4f() : original;
	}

	/** Custom sky color, or null. */
	public static SettingColor skyColor() {
		Ambience ambience = ambience();
		return ambience != null && ambience.customSkyColor.get() ? ambience.skyColor() : null;
	}

	public static boolean endSky() {
		Ambience ambience = ambience();
		return ambience != null && ambience.endSky.get();
	}

	/** Custom lightning color, or null. */
	public static Color lightningColor() {
		Ambience ambience = ambience();
		return ambience != null && ambience.changeLightningColor.get() ? ambience.lightningColor.get() : null;
	}

	/** Custom lava color for this fluid, or null. */
	public static Color lavaColor(FluidState fluidState) {
		Ambience ambience = ambience();
		return ambience != null && ambience.customLavaColor.get() && fluidState.is(FluidTags.LAVA) ? ambience.lavaColor.get() : null;
	}

	// Highway Builder (Meteor: CameraMixin, EntityMixin, MinecraftMixin, ConnectionMixin)

	/** The active Highway Builder module, or null. */
	public static HighwayBuilder highwayBuilder() {
		HighwayBuilder b = ModuleHooks.get(HighwayBuilder.class);
		return b != null && b.isActive() ? b : null;
	}

	/** Vanilla must not stop using the item while Highway Builder draws its bow. */
	public static boolean allowStopUsing() {
		HighwayBuilder b = highwayBuilder();
		return b == null || !b.drawingBow;
	}

	/** Appends the Highway Builder statistics to the disconnect reason. */
	public static void appendStats(Component reason) {
		HighwayBuilder b = highwayBuilder();
		if (b == null || !(reason instanceof MutableComponent mutable)) return;

		MutableComponent text = Component.literal("%n%n%s[%sHighway Builder%s] Statistics:%n".formatted(ChatFormatting.GRAY, ChatFormatting.BLUE, ChatFormatting.GRAY));
		text.append(b.getStatsText());
		mutable.append(text);
	}
}
