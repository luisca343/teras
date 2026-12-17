package es.boffmedia.teras.mixin;

import es.boffmedia.teras.karts.vehicle.iv.IvKartVehicleService;
import minecrafttransportsimulator.baseclasses.Point3D;
import org.spongepowered.asm.mixin.Final;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/** IV 25. First clamp is translation, second is rotation. Both clientDeltaM and position
 * must consume the same scaled vector or a permanent offset would accumulate. */
@Pseudo
@Mixin(targets = "minecrafttransportsimulator.entities.instances.AEntityVehicleD_Moving", remap = false)
abstract class RoadCorrectionMixin {
    @Shadow @Final private Point3D clientDeltaMApplied;

    @Inject(method = "moveVehicle", require = 0, at = @At(value = "INVOKE",
            target = "Lminecrafttransportsimulator/baseclasses/Point3D;clamp(D)Lminecrafttransportsimulator/baseclasses/Point3D;",
            ordinal = 0, shift = At.Shift.AFTER))
    private void wingullReconcile(CallbackInfo ci) {
        IvKartVehicleService.smoothCamaro(this, clientDeltaMApplied);
    }
}
