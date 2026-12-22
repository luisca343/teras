package es.boffmedia.teras.blocks;

import es.boffmedia.teras.init.EntityInit;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What a player rides while sitting on a bench. Invisible, one to a block, and gone as soon as
 * nobody is on it or the bench under it is broken; it is never written to disk, so a server that
 * stops with somebody sitting down does not leave seats behind.
 */
public class Asiento extends Entity {

    private static final double SEAT_HEIGHT = 0.4;
    private static final double REACH_SQUARED = 9.0;

    public Asiento(EntityType<? extends Asiento> type, Level level) {
        super(type, level);
        noPhysics = true;
        setNoGravity(true);
    }

    /** Sits the player down facing the way the bench does. An occupied bench is a no-op. */
    static InteractionResult sit(Level level, BlockPos pos, Player player, Direction facing) {
        if (player.isShiftKeyDown() || player.isPassenger()
                || player.distanceToSqr(Vec3.atCenterOf(pos)) > REACH_SQUARED) {
            return InteractionResult.PASS;
        }
        if (!level.isClientSide && level.getEntitiesOfClass(Asiento.class, new AABB(pos)).isEmpty()) {
            Asiento seat = new Asiento(EntityInit.ASIENTO.get(), level);
            seat.moveTo(pos.getX() + 0.5, pos.getY() + SEAT_HEIGHT, pos.getZ() + 0.5, facing.toYRot(), 0);
            level.addFreshEntity(seat);
            player.startRiding(seat);
        }
        return InteractionResult.sidedSuccess(level.isClientSide);
    }

    @Override
    public void tick() {
        super.tick();
        if (!level().isClientSide && (getPassengers().isEmpty()
                || !(level().getBlockState(blockPosition()).getBlock() instanceof BancoParque))) {
            ejectPassengers();
            discard();
        }
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {}

    @Override
    protected void readAdditionalSaveData(CompoundTag tag) {}

    @Override
    protected void addAdditionalSaveData(CompoundTag tag) {}
}
