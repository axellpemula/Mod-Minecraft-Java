package com.axell.voidclient.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.axell.voidclient.client.render.ShadowRenderStateAccess;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;

@Mixin(LivingEntityRenderState.class)
public class LivingEntityRenderStateMixin implements ShadowRenderStateAccess {
	@Unique
	private int void$shadowGrade = 0;

	@Override
	public int void$getShadowGrade() {
		return this.void$shadowGrade;
	}

	@Override
	public void void$setShadowGrade(int grade) {
		this.void$shadowGrade = grade;
	}
}
