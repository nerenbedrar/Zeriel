package com.santiago.soulcommander.core;

/** Pure decision logic for Soul Commander, unit-testable without Minecraft. */
public final class SoulLogic {
    private SoulLogic() {}

    public enum Phase { NONE, POSSESS, TAKEOVER }

    /** Suggestion states (Santiago real-client test, 2026-12-28). */
    public enum Suggestion { PASSIVE, NEUTRAL, AGGRESSIVE }

    /** Cycle passive -> neutral -> aggressive -> passive. */
    public static Suggestion nextSuggestion(Suggestion current) {
        if (current == null) return Suggestion.PASSIVE;
        return switch (current) {
            case PASSIVE -> Suggestion.NEUTRAL;
            case NEUTRAL -> Suggestion.AGGRESSIVE;
            case AGGRESSIVE -> Suggestion.PASSIVE;
        };
    }

    /** Angelic model change unlocks strictly above the EP threshold (Santiago: 40,000). */
    public static boolean unlocksAngelicForm(double majinEp, double threshold) {
        return majinEp > threshold;
    }

    /** Aura (holy power) absorbed from a purified Majin, scaled by EP. */
    public static double auraGainFromPurification(double majinEp, double ratio) {
        if (majinEp <= 0 || ratio <= 0) return 0;
        return majinEp * ratio;
    }

    /**
     * Possess thresholds (Santiago real-client test, 2026-12-28, superseding
     * the flat below-50%-health rule): a target at or below 100% of the
     * wielder's EP can be possessed with no health requirement. The
     * below-50%-health requirement only applies to stronger targets, up to
     * 125% of the wielder's current EP. Spiritual Attack
     * Resistance/Nullification hardens both bands proportionally
     * (confirmed by Santiago): free below 50% EP, and 50-62.5% EP only
     * below 25% health. The no_possession tag is ignored completely.
     */
    public static boolean canPossess(double targetHealth, double targetMaxHealth,
                                     double targetEp, double wielderEp,
                                     boolean spiritualProtected) {
        if (targetMaxHealth <= 0 || wielderEp <= 0 || targetEp < 0) return false;
        double freeEpLimit = spiritualProtected ? 0.50 : 1.00;
        double weakenedEpLimit = spiritualProtected ? 0.625 : 1.25;
        double healthLimit = spiritualProtected ? 0.25 : 0.50;
        if (targetEp < wielderEp * freeEpLimit) return true;
        return targetEp <= wielderEp * weakenedEpLimit
                && targetHealth < targetMaxHealth * healthLimit;
    }

    /**
     * Purifying Touch target (Santiago, 2026-12-28): Majin and Chaos
     * alignments count, BUT Tensura assigns Alignment.MAJIN to vanilla
     * hostile/undead mobs (verified in GameTest: minecraft:skeleton has
     * alignment and originalAlignment MAJIN, EP 2050), which made
     * Purifying Touch grant a skeleton's resistances. Vanilla
     * (minecraft-namespace) creatures and players are therefore never
     * purifiable; a real Majin/Chaos being from Tensura or another mod is.
     */
    public static boolean isPurifiable(String alignment, String entityNamespace,
                                       boolean isPlayer, boolean spiritualForm) {
        if (isPlayer || spiritualForm) return false;
        if (!"MAJIN".equals(alignment) && !"CHAOS".equals(alignment)) return false;
        return !"minecraft".equals(entityNamespace);
    }

    /**
     * Holy passive (Santiago, 2026-12-28): after wings/horns/halo are earned
     * (Majin above 40,000 EP purified), every attack the wielder lands is
     * repeated once with the holy element for the same damage dealt. The
     * anti-recursion guard and the already-holy check stop the holy repeat
     * from repeating itself; Purifying Touch is handled before this and
     * returns, so it never fires twice from one hit.
     */
    public static double holyRepeatDamage(double dealtDamage, boolean angelic,
                                          boolean alreadyHoly, boolean guardActive) {
        if (!angelic || alreadyHoly || guardActive || dealtDamage <= 0) return 0;
        return dealtDamage;
    }

    /** Amount actually convertible given source pool and selected amount. */
    public static double conversionAmount(double sourcePool, double selectedAmount) {
        if (sourcePool <= 0 || selectedAmount <= 0) return 0;
        return Math.min(sourcePool, selectedAmount);
    }

    /**
     * Convert amount selection (Santiago, 2026-12-28): default 1,000, each
     * shift+hold-skill+wheel notch moves it by 1,000 (1,000 -> 10,000 ->
     * more), minimum 1,000 and no maximum: conversion stops only when the
     * source pool (aura or magicules) runs out.
     */
    public static double adjustConvertAmount(double current, int wheelSteps, double step) {
        double base = current > 0 ? current : step;
        return Math.max(step, base + wheelSteps * step);
    }

    /** Spiritron magnet only strips beings weaker than the wielder. */
    public static boolean magnetCanStrip(double wielderEp, double targetEp) {
        return targetEp < wielderEp;
    }

    /** Takeover is only legal from possession while the host is in rewritten Sleep Mode. */
    public static boolean canTakeover(Phase phase, boolean hostRewrittenSleep) {
        return phase == Phase.POSSESS && hostRewrittenSleep;
    }

    /**
     * Rewrite duration in ticks (Santiago real-client report, 2026-12-28:
     * "takeover doesn't recognize the sleep effect it inflicts as sleep
     * mode"). Tensura's IExistence.sleepModeTime is a TICK counter
     * (decremented once per tick, cleared to -1 when magicules are full),
     * not seconds: passing the configured seconds made real Sleep Mode
     * last 1/20th of the intended window and vanish almost immediately,
     * leaving only the SLEEP mob effect, which is not Sleep Mode.
     */
    public static int rewriteSleepTicks(int seconds) {
        return Math.max(0, seconds) * 20;
    }

    /** Ticks left in the Rewrite window; 0 once it has expired. */
    public static long rewrittenSleepRemaining(long nowTick, long untilTick) {
        return Math.max(0, untilTick - nowTick);
    }

    /**
     * Takeover gate, unweakened: possession phase, Rewrite was actually
     * used on this host, its window has not expired, and the host is in
     * real Sleep Mode / forced sleep right now (Tensura's own
     * SleepEffect.isForcedSleeping, the SLEEP effect, or sleepModeTime).
     * Natural sleep without Rewrite never opens the gate.
     */
    public static boolean canTakeoverAfterRewrite(Phase phase, boolean rewritten,
                                                  long nowTick, long untilTick,
                                                  boolean hostSleeping) {
        return canTakeover(phase, rewritten
                && rewrittenSleepRemaining(nowTick, untilTick) > 0
                && hostSleeping);
    }

    /**
     * Aura/magicule conversion is a mode, never passive, and never runs while
     * possessing or in takeover (Santiago, 2026-12-21). Skills work with aura
     * only through magicules converted beforehand with the Convert mode.
     */
    public static boolean canConvert(Phase phase) {
        return phase == Phase.NONE;
    }

    /**
     * Takeover inherits the host body's stats as they are (Santiago,
     * 2026-12-28): no Possession caps (old 1000 HP / 100 attack caps gone).
     * Treated as Possession: inherited stats/skills are temporary and lost
     * on death or detach; only what Purifying Touch granted is kept.
     */
    public static double inheritedStat(double hostValue) {
        return Math.max(0, hostValue);
    }

    /** Health carried across a max-health change as the same fraction. */
    public static double mappedHealth(double health, double oldMax, double newMax) {
        if (oldMax <= 0 || newMax <= 0) return Math.max(0, health);
        double fraction = Math.max(0, Math.min(1, health / oldMax));
        return fraction * newMax;
    }

    /** Mode cycling with wrap-around, both directions. */
    public static int cycleMode(int current, int modes, boolean reverse) {
        if (modes <= 1) return 0;
        return Math.floorMod(reverse ? current - 1 : current + 1, modes);
    }
}
