package dev.handy.mods.handyindicator.mixin;

import dev.handy.mods.handyindicator.ContainerStateHelper;
import dev.handy.mods.handyindicator.HandyIndicator;
import net.minecraft.world.Container;
import net.minecraft.world.level.block.entity.BlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * Catches content changes that bypass setItem/removeItem. A hopper that tops up an
 * existing stack grows it in place and only calls setChanged() on the target
 * (HopperBlockEntity.tryMoveInItem), so without this a container filled by stacking
 * never turns "full". Double chests arrive here per half (CompoundContainer.setChanged
 * forwards to both).
 */
@Mixin(BlockEntity.class)
public abstract class BlockEntitySetChangedMixin {

    @Inject(method = "setChanged()V", at = @At("TAIL"))
    private void handyindicator$onSetChanged(CallbackInfo ci) {
        BlockEntity self = (BlockEntity) (Object) this;
        if (self instanceof Container container && self.getBlockState().hasProperty(HandyIndicator.FULL)) {
            ContainerStateHelper.refresh(self, container);
        }
    }
}
