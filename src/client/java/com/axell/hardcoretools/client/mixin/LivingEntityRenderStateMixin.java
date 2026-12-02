package com.axell.hardcoretools.client.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Unique;

import com.axell.hardcoretools.client.render.ShadowRenderStateAccess;

import net.minecraft.client.render.entity.state.LivingEntityRenderState;

@Mixin(LivingEntityRenderState.class)
public class LivingEntityRenderStateMixin implements ShadowRenderStateAccess {
	@Unique
	private int hardcoreTools$shadowGrade = 0;

	@Override
	public int hardcoreTools$getShadowGrade() {
		return this.hardcoreTools$shadowGrade;
	}

	@Override
	public void hardcoreTools$setShadowGrade(int grade) {
		this.hardcoreTools$shadowGrade = grade;
	}
}
