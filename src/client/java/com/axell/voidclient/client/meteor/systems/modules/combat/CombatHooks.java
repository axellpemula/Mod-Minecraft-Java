/*
 * This file is part of the Meteor Client distribution (https://github.com/MeteorDevelopment/meteor-client).
 * Copyright (c) Meteor Development.
 *
 * Modified for Void Client by xVoid Axell, 2026 (GPL-3.0 section 5a).
 * Original: https://github.com/MeteorDevelopment/meteor-client/blob/efb676db75/src/main/java/meteordevelopment/meteorclient/mixin/EntityHitboxDebugRendererMixin.java
 * Shared Hitboxes hook bodies for the ModuleCombat* / ModuleHitboxes* mixins
 * (mixins can't call each other, so the logic lives outside the mixin package).
 */

package com.axell.voidclient.client.meteor.systems.modules.combat;

import com.axell.voidclient.client.meteor.systems.modules.ModuleHooks;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.AABB;

public final class CombatHooks {
	private CombatHooks() {
	}

	/** Hitboxes expansion for this entity, 0 when Hitboxes is off or does not apply. */
	public static double hitboxValue(Entity entity) {
		if (entity == null) return 0;
		Hitboxes hitboxes = ModuleHooks.get(Hitboxes.class);
		return hitboxes == null ? 0 : hitboxes.getEntityValue(entity);
	}

	public static AABB inflateHitbox(AABB box, Entity entity) {
		double v = hitboxValue(entity);
		return v == 0 ? box : box.inflate(v);
	}
}
