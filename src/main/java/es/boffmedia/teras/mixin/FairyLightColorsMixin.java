package es.boffmedia.teras.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import java.util.ArrayList;
import java.util.List;

// Fairy Lights 1.2.4 appends dyes in consume() and prepends the original color in finish().
// Give every craft and JEI preview its own mutable accumulator.
@Pseudo
@Mixin(targets = "de.lucalabs.fairylights.main.items.crafting.FairyLightCraftingRecipes$4", remap = false)
abstract class FairyLightColorsMixin {
    @Redirect(method = "accumulator()Ljava/util/List;",
            at = @At(value = "INVOKE", target = "Ljava/util/Collections;emptyList()Ljava/util/List;"))
    private List<Integer> teras$newLightColors() {
        return new ArrayList<>();
    }
}
