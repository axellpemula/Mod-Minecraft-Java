package com.axell.voidclient.client.mixin;

import net.minecraft.client.renderer.rendertype.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;
//? if >=1.21.11
import net.minecraft.client.renderer.rendertype.RenderSetup;

/**
 * 1.21.11+: {@code RenderType.create(String, RenderSetup)} is package-private. 1.21.10 builds render types
 * differently (CompositeState) and keeps the vanilla depth-tested types, so the interface is empty there.
 */
@Mixin(RenderType.class)
public interface RenderTypeInvoker {
	//? if >=1.21.11 {
	@Invoker("create")
	static RenderType void$create(String name, RenderSetup setup) {
		throw new AssertionError();
	}
	//?}
}
