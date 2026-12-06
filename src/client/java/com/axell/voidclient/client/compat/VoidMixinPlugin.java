/*
 * Void Client - Copyright (C) 2026 xVoid Axell. GPL-3.0-or-later.
 */

package com.axell.voidclient.client.compat;

import org.objectweb.asm.tree.ClassNode;
import org.spongepowered.asm.mixin.extensibility.IMixinConfigPlugin;
import org.spongepowered.asm.mixin.extensibility.IMixinInfo;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;

/**
 * Client mixin plugin (lives outside the mixin package: Mixin refuses to load classes from it).
 * <ul>
 *   <li>Mixins in {@code .sodium} only apply when Sodium is installed, mixins in {@code .indigo} only with Fabric Indigo
 *   (the same gating Meteor uses for its optional renderer mixins).</li>
 *   <li>Mixins in {@code .baritone} only apply when Baritone is installed.</li>
 *   <li>The Sodium / Indigo renderer internals differ per Minecraft version, so those mixins are not listed in the JSON
 *   config but added here per version (the other versions compile them as empty files).</li>
 * </ul>
 */
public class VoidMixinPlugin implements IMixinConfigPlugin {
	private static final String SODIUM_PACKAGE = "com.axell.voidclient.client.mixin.sodium.";
	private static final String INDIGO_PACKAGE = "com.axell.voidclient.client.mixin.indigo.";
	private static final String BARITONE_PACKAGE = "com.axell.voidclient.client.mixin.baritone.";

	@Override
	public void onLoad(String mixinPackage) {
	}

	@Override
	public String getRefMapperConfig() {
		return null;
	}

	@Override
	public boolean shouldApplyMixin(String targetClassName, String mixinClassName) {
		if (mixinClassName.startsWith(SODIUM_PACKAGE)) return OptionalMods.SODIUM;
		if (mixinClassName.startsWith(INDIGO_PACKAGE)) return OptionalMods.INDIGO;
		if (mixinClassName.startsWith(BARITONE_PACKAGE)) return OptionalMods.BARITONE;
		return true;
	}

	@Override
	public void acceptTargets(Set<String> myTargets, Set<String> otherTargets) {
	}

	@Override
	public List<String> getMixins() {
		List<String> mixins = new ArrayList<>();

		// Vanilla classes that only exist on some versions
		//? if <26.1 {
		mixins.add("ModuleItemBlockRenderTypesMixin");
		//?}
		//? if >=1.21.11 {
		mixins.add("ModuleBetterChatGraphicsAccessMixin");
		mixins.add("ModuleBetterChatBackgroundGraphicsAccessMixin");
		mixins.add("ModuleFoodDataMixin");
		mixins.add("ModuleHitboxesAttackRangeMixin");
		mixins.add("ModuleHitboxesDebugRendererMixin");
		mixins.add("ModuleHitboxesProjectileUtilMixin");
		//?} else {
		/*mixins.add("ModuleHitboxesEntityRendererMixin");
		*///?}
		//? if >=26.1 {
		/*mixins.add("ModuleEntityFluidInteractionMixin");
		*///?}

		// Sodium (Xray / WallHack / NoRender fog); not even listed without Sodium, Mixin would log the missing targets
		if (OptionalMods.SODIUM) addSodium(mixins);
		if (OptionalMods.INDIGO) addIndigo(mixins);
		// Baritone (optional soft dependency): Baritone's own classes, Mixin must not see them without Baritone
		if (OptionalMods.BARITONE) mixins.add("baritone.BaritoneComeCommandMixin");
		return mixins;
	}

	private static void addSodium(List<String> mixins) {
		mixins.add("sodium.SodiumBlockRendererMixin");
		mixins.add("sodium.SodiumFluidRendererImplMixin");
		mixins.add("sodium.SodiumFluidRendererImplDefaultRenderContextMixin");
		mixins.add("sodium.SodiumLightDataAccessMixin");
		mixins.add("sodium.SodiumWorldRendererMixin");
		//? if >=1.21.11 {
		mixins.add("sodium.SodiumAbstractBlockRenderContextMixin");
		mixins.add("sodium.SodiumDefaultFluidRendererMixin");
		mixins.add("sodium.SodiumInnerPartitionBSPNodeMixin");
		//?} else {
		/*mixins.add("sodium.SodiumBlockOcclusionCacheMixin");
		*///?}
	}

	// Fabric Indigo (vanilla terrain goes through Indigo whenever Fabric API is installed)
	private static void addIndigo(List<String> mixins) {
		//? if >=26.1 {
		/*mixins.add("indigo.IndigoAltModelBlockRendererImplMixin");
		*///?} else {
		mixins.add("indigo.IndigoAbstractTerrainRenderContextMixin");
		mixins.add("indigo.IndigoBlockRenderInfoMixin");
		//?}
	}

	@Override
	public void preApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}

	@Override
	public void postApply(String targetClassName, ClassNode targetClass, String mixinClassName, IMixinInfo mixinInfo) {
	}
}
