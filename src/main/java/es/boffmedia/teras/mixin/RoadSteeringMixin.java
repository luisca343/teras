package es.boffmedia.teras.mixin;

import es.boffmedia.teras.client.roads.RoadParking;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyArg;

/** IV 25 uses argument 4 for keyboard deflection. Leave joystick, return and config alone. */
@Pseudo
@Mixin(targets = "minecrafttransportsimulator.systems.ControlSystem", remap = false)
abstract class RoadSteeringMixin {
    @ModifyArg(method = "controlGroundVehicle", index = 4, require = 0,
        at = @At(value = "INVOKE", target = "Lminecrafttransportsimulator/systems/ControlSystem;controlControlSurface(Lminecrafttransportsimulator/entities/instances/EntityVehicleF_Physics;Lminecrafttransportsimulator/systems/ControlSystem$ControlsJoystick;Lminecrafttransportsimulator/systems/ControlSystem$ControlsKeyboard;Lminecrafttransportsimulator/systems/ControlSystem$ControlsKeyboard;DDLminecrafttransportsimulator/baseclasses/ComputedVariable;D)V"))
    private static double wingullSteering(double rate) {
        return RoadParking.steering(rate);
    }
}
