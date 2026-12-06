package com.axell.voidclient.client.mixin;

import java.util.function.Consumer;
import net.minecraft.client.OptionInstance;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** Sets an option past its slider range (/vc fov, Meteor's IOptionInstance). */
@Mixin(OptionInstance.class)
public interface OptionInstanceAccessor {
	@Accessor("value")
	Object void$getValue();

	@Accessor("value")
	void void$setValue(Object value);

	@Accessor("onValueUpdate")
	Consumer<Object> void$getOnValueUpdate();
}
