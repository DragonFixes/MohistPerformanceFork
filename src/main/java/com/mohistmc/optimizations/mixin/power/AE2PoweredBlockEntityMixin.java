package com.mohistmc.optimizations.mixin.power;

import appeng.api.config.Actionable;
import appeng.blockentity.powersink.AEBasePoweredBlockEntity;
import com.mohistmc.feature.InfinitePower;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/**
 * Keeps the internal buffer of AE2 machines (inscriber, charger, energy acceptor and the like) full while
 * {@code custom.infinite_power} is on. The buffer is reported full and every draw on it is paid in full.
 */
@Mixin(value = AEBasePoweredBlockEntity.class, remap = false)
public abstract class AE2PoweredBlockEntityMixin {

    @Shadow
    public abstract double getInternalMaxPower();

    @Inject(method = "extractAEPower(DLappeng/api/config/Actionable;)D", at = @At("HEAD"), cancellable = true)
    private void ffp$infiniteExtract(double amount, Actionable mode, CallbackInfoReturnable<Double> cir) {
        if (InfinitePower.enabled) {
            cir.setReturnValue(amount);
        }
    }

    @Inject(method = {"getInternalCurrentPower()D", "getAECurrentPower()D"}, at = @At("HEAD"), cancellable = true)
    private void ffp$full(CallbackInfoReturnable<Double> cir) {
        if (InfinitePower.enabled) {
            cir.setReturnValue(getInternalMaxPower());
        }
    }
}
