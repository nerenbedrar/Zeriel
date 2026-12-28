package com.santiago.soulcommander.effect;

import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;

/** Marker effect: while active, a connected physical hit purifies a Majin. */
public class PurifyingTouchEffect extends MobEffect {
    public PurifyingTouchEffect() {
        super(MobEffectCategory.BENEFICIAL, 0xFFE9A8);
    }
}
