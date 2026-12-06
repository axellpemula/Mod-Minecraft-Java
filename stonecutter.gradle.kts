plugins {
	id("dev.kikugie.stonecutter")
}

// Version whose code is "uncommented" in src/ right now. Switch with the
// "Set active project to ..." Gradle tasks; commit only with the vcsVersion active.
stonecutter active "1.21.11"

stonecutter parameters {
	// `/*$ mc_version*/ "1.21.11"` in Java code becomes the version being built.
	swaps["mc_version"] = "\"${current.version}\";"

	replacements {
		// src/ uses 1.21.11 names: newer versions get the forward replacement, older ones the reverse.
		// 26.1: Fabric API switched to Mojang names
		string(current.parsed >= "26.1") {
			replace("import net.fabricmc.fabric.api.itemgroup.v1.ItemGroupEvents;", "import net.fabricmc.fabric.api.creativetab.v1.CreativeModeTabEvents;")
			replace("ItemGroupEvents.modifyEntriesEvent(", "CreativeModeTabEvents.modifyOutputEvent(")
			replace("PayloadTypeRegistry.playS2C()", "PayloadTypeRegistry.clientboundPlay()")
			replace("PayloadTypeRegistry.playC2S()", "PayloadTypeRegistry.serverboundPlay()")
			replace("import net.fabricmc.fabric.api.client.keybinding.v1.KeyBindingHelper;", "import net.fabricmc.fabric.api.client.keymapping.v1.KeyMappingHelper;")
			replace("KeyBindingHelper.registerKeyBinding(", "KeyMappingHelper.registerKeyMapping(")
			replace("LivingEntityFeatureRendererRegistrationCallback", "LivingEntityRenderLayerRegistrationCallback")
			// 26.1 Minecraft renames
			replace("FarmBlock", "FarmlandBlock")
			replace(".getTags()", ".entityTags()") // entity scoreboard tags
			replace("import net.minecraft.world.level.block.WaterlilyBlock;", "import net.minecraft.world.level.block.LilyPadBlock;")
			replace("instanceof WaterlilyBlock", "instanceof LilyPadBlock")
			replace("ChunkPos.asLong(", "ChunkPos.pack(")
			replace("import net.minecraft.client.renderer.LightTexture;", "import net.minecraft.util.LightCoordsUtil;")
			replace("LightTexture.FULL_BRIGHT", "LightCoordsUtil.FULL_BRIGHT")
			replace("LightTexture.pack(", "LightCoordsUtil.pack(")
			replace("LightTexture.block(", "LightCoordsUtil.block(")
			replace("LightTexture.sky(", "LightCoordsUtil.sky(")
			replace("RenderTypes.entityCutoutNoCull(", "RenderTypes.entityCutout(")
			replace("net.minecraft.client.renderer.state.LevelRenderState;", "net.minecraft.client.renderer.state.level.LevelRenderState;")
			replace("net.minecraft.client.renderer.state.CameraRenderState;", "net.minecraft.client.renderer.state.level.CameraRenderState;")
			replace("import net.minecraft.client.gui.render.state.", "import net.minecraft.client.renderer.state.gui.")
			replace("import net.minecraft.client.renderer.block.model.BakedQuad;", "import net.minecraft.client.resources.model.geometry.BakedQuad;")
			replace("import net.minecraft.client.renderer.block.model.ItemTransform;", "import net.minecraft.client.resources.model.cuboid.ItemTransform;")
			replace("renderer/state/CameraRenderState;", "renderer/state/level/CameraRenderState;") // mixin descriptors
			// 26.1 moved the client block-rendering view and chat messages into client packages
			replace("import net.minecraft.world.level.BlockAndTintGetter;", "import net.minecraft.client.renderer.block.BlockAndTintGetter;")
			replace("import net.minecraft.client.GuiMessage;", "import net.minecraft.client.multiplayer.chat.GuiMessage;")
			replace("import net.minecraft.client.GuiMessageTag;", "import net.minecraft.client.multiplayer.chat.GuiMessageTag;")
			// GUI: render* -> extract*, GuiGraphics -> GuiGraphicsExtractor (draw*/render* prefixes dropped, String -> Text)
			replace("ScreenEvents.afterRender(", "ScreenEvents.afterExtract(")
			replace("renderBlurredBackground(", "extractBlurredBackground(")
			replace(".drawCenteredString(", ".centeredText(")
			replace(".drawString(", ".text(")
			replace(".renderItemDecorations(", ".itemDecorations(")
			replace(".renderFakeItem(", ".fakeItem(")
			replace(".renderItem(", ".item(")
			replace("void render(GuiGraphics ", "void extractRenderState(GuiGraphicsExtractor ")
			replace("void renderBackground(GuiGraphics ", "void extractBackground(GuiGraphicsExtractor ")
			replace("Input.render(", "Input.extractRenderState(") // EditBox widgets
			replace("Field.render(", "Field.extractRenderState(")
			replace("this.renderBackground(", "this.extractBackground(")
			replace("InventoryScreen.renderEntityInInventoryFollowsMouse(", "InventoryScreen.extractEntityInInventoryFollowsMouse(")
			replace(".handleInventoryMouseClick(", ".handleContainerInput(")
			replace(".guiRenderState.submitGuiElement(", ".guiRenderState.addGuiElement(")
			// mixin targets in AbstractContainerScreen
			replace("method = \"renderContents\"", "method = \"extractContents\"")
			replace("method = \"renderCarriedItem\"", "method = \"extractCarriedItem\"")
			replace("method = \"renderTooltip\"", "method = \"extractTooltip\"")
		}
		regex(current.parsed >= "26.1") {
			replace("\\bGuiGraphics\\b", "GuiGraphicsExtractor", "\\bGuiGraphicsExtractor\\b", "GuiGraphics")
			replace("\\bClickType\\b", "ContainerInput", "\\bContainerInput\\b", "ClickType")
		}
		// Mojang renamed ResourceLocation -> Identifier in 1.21.11.
		string(current.parsed >= "1.21.11") {
			replace("ResourceLocation", "Identifier")
			replace(".location()", ".identifier()") // ResourceKey
			// 1.21.11 moved the boats into entity.vehicle.boat
			replace("import net.minecraft.world.entity.vehicle.AbstractBoat;", "import net.minecraft.world.entity.vehicle.boat.AbstractBoat;")
			replace("Lnet/minecraft/world/entity/vehicle/AbstractBoat;", "Lnet/minecraft/world/entity/vehicle/boat/AbstractBoat;") // mixin descriptors
			// 1.21.11 moved RenderType into renderer.rendertype and its factories into RenderTypes.
			replace("import net.minecraft.client.renderer.RenderType;", "import net.minecraft.client.renderer.rendertype.RenderType;")
			replace("import net.minecraft.client.renderer.RenderType; // RenderTypes", "import net.minecraft.client.renderer.rendertype.RenderTypes;")
			replace("RenderType.entityTranslucent(", "RenderTypes.entityTranslucent(")
			replace("RenderType.entityTranslucentEmissive(", "RenderTypes.entityTranslucentEmissive(")
			replace("RenderType.eyes(", "RenderTypes.eyes(")
			replace("RenderType.energySwirl(", "RenderTypes.energySwirl(")
			replace("RenderType.entityCutoutNoCull(", "RenderTypes.entityCutoutNoCull(")
			replace("RenderType.lines(", "RenderTypes.lines(") // module system Renderer3D
			replace("RenderType.debugQuads(", "RenderTypes.debugQuads(")
			replace("client/renderer/RenderType;", "client/renderer/rendertype/RenderType;") // mixin descriptors
			replace("import net.minecraft.client.model.EndCrystalModel;", "import net.minecraft.client.model.object.crystal.EndCrystalModel;")
			replace("net.minecraft.world.entity.vehicle.MinecartTNT;", "net.minecraft.world.entity.vehicle.minecart.MinecartTNT;")
			replace("import net.minecraft.client.model.PlayerModel;", "import net.minecraft.client.model.player.PlayerModel;")
			replace("net.minecraft.world.entity.boss.EnderDragonPart;", "net.minecraft.world.entity.boss.enderdragon.EnderDragonPart;")
			// 1.21.11 moved many entity classes into sub-packages (imports only; one line per class).
			replace("net.minecraft.world.entity.npc.AbstractVillager;", "net.minecraft.world.entity.npc.villager.AbstractVillager;")
			replace("net.minecraft.world.entity.npc.Villager;", "net.minecraft.world.entity.npc.villager.Villager;")
			replace("net.minecraft.world.entity.npc.VillagerData;", "net.minecraft.world.entity.npc.villager.VillagerData;")
			replace("net.minecraft.world.entity.npc.VillagerProfession;", "net.minecraft.world.entity.npc.villager.VillagerProfession;")
			replace("net.minecraft.world.entity.projectile.AbstractArrow;", "net.minecraft.world.entity.projectile.arrow.AbstractArrow;")
			replace("net.minecraft.world.entity.projectile.ThrownTrident;", "net.minecraft.world.entity.projectile.arrow.ThrownTrident;")
			replace("net.minecraft.world.entity.monster.Evoker;", "net.minecraft.world.entity.monster.illager.Evoker;")
			replace("net.minecraft.world.entity.monster.Pillager;", "net.minecraft.world.entity.monster.illager.Pillager;")
			replace("net.minecraft.world.entity.monster.AbstractSkeleton;", "net.minecraft.world.entity.monster.skeleton.AbstractSkeleton;")
			replace("net.minecraft.world.entity.monster.WitherSkeleton;", "net.minecraft.world.entity.monster.skeleton.WitherSkeleton;")
			replace("net.minecraft.world.entity.monster.Husk;", "net.minecraft.world.entity.monster.zombie.Husk;")
			replace("net.minecraft.world.entity.monster.ZombifiedPiglin;", "net.minecraft.world.entity.monster.zombie.ZombifiedPiglin;")
			replace("net.minecraft.world.entity.monster.Zombie;", "net.minecraft.world.entity.monster.zombie.Zombie;")
			replace("net.minecraft.world.entity.projectile.Arrow;", "net.minecraft.world.entity.projectile.arrow.Arrow;")
			replace("net.minecraft.world.entity.projectile.SpectralArrow;", "net.minecraft.world.entity.projectile.arrow.SpectralArrow;")
			replace("net.minecraft.world.entity.animal.Parrot;", "net.minecraft.world.entity.animal.parrot.Parrot;")
			replace("net.minecraft.world.entity.animal.Pig;", "net.minecraft.world.entity.animal.pig.Pig;")
			replace("net.minecraft.world.entity.animal.horse.Llama;", "net.minecraft.world.entity.animal.equine.Llama;")
			replace("net.minecraft.world.entity.animal.horse.SkeletonHorse;", "net.minecraft.world.entity.animal.equine.SkeletonHorse;")
			replace("net.minecraft.world.entity.animal.horse.ZombieHorse;", "net.minecraft.world.entity.animal.equine.ZombieHorse;")
			replace("net.minecraft.world.entity.animal.horse.AbstractHorse;", "net.minecraft.world.entity.animal.equine.AbstractHorse;")
			replace("net.minecraft.world.entity.animal.AbstractGolem;", "net.minecraft.world.entity.animal.golem.AbstractGolem;")
		}
	}
}
