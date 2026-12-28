package com.santiago.soulcommander;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class SoulConfig {
    public static final ModConfigSpec SPEC;
    public static final ModConfigSpec.DoubleValue ACQUIRE_MAGICULE_COST;
    public static final ModConfigSpec.DoubleValue POSSESS_COST;
    public static final ModConfigSpec.DoubleValue REWRITE_COST;
    public static final ModConfigSpec.DoubleValue TAKEOVER_COST;
    public static final ModConfigSpec.DoubleValue SUGGESTION_COST;
    public static final ModConfigSpec.DoubleValue PURIFYING_TOUCH_COST;
    public static final ModConfigSpec.IntValue PURIFYING_TOUCH_SECONDS;
    public static final ModConfigSpec.IntValue PURIFYING_TOUCH_COOLDOWN_SECONDS;
    public static final ModConfigSpec.IntValue REWRITE_SLEEP_SECONDS;
    public static final ModConfigSpec.DoubleValue ANGELIC_EP_THRESHOLD;
    public static final ModConfigSpec.DoubleValue PURIFY_AURA_RATIO;
    public static final ModConfigSpec.DoubleValue CONVERSION_DEFAULT_AMOUNT;
    public static final ModConfigSpec.IntValue MAGNET_RADIUS;
    public static final ModConfigSpec.DoubleValue MAGNET_DRAIN_PER_SECOND;
    public static final ModConfigSpec.IntValue MAGNET_MAX_ENTITIES;
    public static final ModConfigSpec.DoubleValue POSSESS_RANGE;
    public static final ModConfigSpec.IntValue POSSESS_BODY_DESPAWN_SECONDS;
    public static final ModConfigSpec.BooleanValue TAKEOVER_COPY_SKILLS;
    public static final ModConfigSpec.DoubleValue AURA_TO_MAGICULE_RATE;

    static {
        ModConfigSpec.Builder b = new ModConfigSpec.Builder();
        b.push("soul_commander");
        ACQUIRE_MAGICULE_COST = b.comment("Magicule cost to acquire Soul Commander (proposal, Reducer anchor: 90000)")
                .defineInRange("acquireMagiculeCost", 100000.0, 0.0, 1.0e9);
        POSSESS_COST = b.defineInRange("possessMagiculeCost", 1000.0, 0.0, 1.0e9);
        REWRITE_COST = b.defineInRange("rewriteMagiculeCost", 5000.0, 0.0, 1.0e9);
        TAKEOVER_COST = b.defineInRange("takeoverMagiculeCost", 5000.0, 0.0, 1.0e9);
        SUGGESTION_COST = b.defineInRange("suggestionMagiculeCost", 500.0, 0.0, 1.0e9);
        PURIFYING_TOUCH_COST = b.defineInRange("purifyingTouchMagiculeCost", 10000.0, 0.0, 1.0e9);
        PURIFYING_TOUCH_SECONDS = b.comment("How long the Purifying Touch effect lasts on the wielder")
                .defineInRange("purifyingTouchSeconds", 10, 1, 120);
        PURIFYING_TOUCH_COOLDOWN_SECONDS = b.defineInRange("purifyingTouchCooldownSeconds", 60, 0, 3600);
        REWRITE_SLEEP_SECONDS = b.comment("Sleep Mode duration forced by Rewrite")
                .defineInRange("rewriteSleepSeconds", 60, 5, 3600);
        ANGELIC_EP_THRESHOLD = b.comment("Purifying a Majin above this EP adds wings/horns/halo to the player model")
                .defineInRange("angelicEpThreshold", 40000.0, 0.0, 1.0e9);
        PURIFY_AURA_RATIO = b.comment("Aura (holy power) gained per EP of a purified Majin")
                .defineInRange("purifyAuraRatio", 0.5, 0.0, 100.0);
        CONVERSION_DEFAULT_AMOUNT = b.comment("Default aura<->magicules amount per Convert activation (1:1, Santiago 2026-12-28: 1000). Shift+hold skill+mouse wheel changes the selected amount in 1000 steps with no maximum; conversion stops only when the source pool runs out. Only through Convert mode, never passive, never while possessing/in takeover")
                .defineInRange("conversionDefaultAmount", 1000.0, 1.0, 1.0e9);
        MAGNET_RADIUS = b.defineInRange("magnetRadius", 16, 1, 64);
        MAGNET_DRAIN_PER_SECOND = b.comment("Aura/magicules stripped per second from each weaker being in radius")
                .defineInRange("magnetDrainPerSecond", 50.0, 0.0, 1.0e6);
        MAGNET_MAX_ENTITIES = b.defineInRange("magnetMaxEntities", 16, 1, 128);
        POSSESS_RANGE = b.comment("Possess targeting range in blocks (Tensura intrinsic Possession: 5)")
                .defineInRange("possessRange", 5.0, 1.0, 64.0);
        POSSESS_BODY_DESPAWN_SECONDS = b.comment("Seconds your left-behind body lasts while your soul possesses a host, like Possession bodies (300). When it expires your soul returns. -1 = body never expires")
                .defineInRange("possessBodyDespawnSeconds", 300, -1, 86400);
        TAKEOVER_COPY_SKILLS = b.comment("In takeover, inherit all the host body's skills temporarily, treated as Possession (Santiago 2026-12-28): lost on death/detach, only skills obtained through Purifying Touch are kept. Soul Commander itself and Possession/Possession Magic are never copied (no nested possession)")
                .define("takeoverCopySkills", true);
        AURA_TO_MAGICULE_RATE = b.comment("Magicules gained per 1 aura spent in the Convert mode")
                .defineInRange("auraToMagiculeRate", 1.0, 0.01, 100.0);
        b.pop();
        SPEC = b.build();
    }
}
