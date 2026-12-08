package com.axell.voidclient.mixin;

//? if >=26.1 {
/*import net.minecraft.world.item.ItemStackTemplate;
*///?} else {
import net.minecraft.world.item.ItemStack;
//?}
import net.minecraft.world.item.crafting.ShapelessRecipe;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

@Mixin(ShapelessRecipe.class)
public interface ShapelessRecipeAccessor {
	// 26.1 stores the result as an ItemStackTemplate (McCompat.craftingResult turns it into a stack)
	//? if >=26.1 {
	/*@Accessor("result")
	ItemStackTemplate void$getResult();
	*///?} else {
	@Accessor("result")
	ItemStack void$getResult();
	//?}
}
