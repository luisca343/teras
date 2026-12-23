package es.boffmedia.teras.mixin;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.item.ItemStack;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import java.util.List;

@Pseudo
@Mixin(targets = "de.lucalabs.fairylights.integrations.jei.GenericRecipeWrapper", remap = false)
abstract class FairyLightJeiMixin {
    @Shadow public abstract List<List<ItemStack>> getAllInputs();
    @Shadow abstract List<ItemStack> getOutput(List<List<ItemStack>> inputs);

    // The unfocused JEI page cycles the light and dye but caches only the first result.
    // Use Fairy Lights' own focused-view calculation for all the displayed combinations.
    @Inject(method = "getOutputs", at = @At("RETURN"), cancellable = true)
    private void teras$cycleLightOutputs(CallbackInfoReturnable<List<ItemStack>> cir) {
        var outputs = cir.getReturnValue();
        if (outputs.size() != 1) return;
        var colors = BuiltInRegistries.DATA_COMPONENT_TYPE.get(ResourceLocation.fromNamespaceAndPath("fairylights", "colors"));
        if (colors == null || !outputs.getFirst().has(colors)) return;
        var variants = getOutput(getAllInputs());
        if (variants.size() > 1) cir.setReturnValue(variants);
    }
}
