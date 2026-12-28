package com.santiago.soulcommander.core;

/** Pure decision logic for Soul Commander, unit-testable without Minecraft. */
public final class SoulLogic {
    private SoulLogic() {}

    public enum Phase { NONE, POSSESS, TAKEOVER }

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
     * Possess thresholds (Santiago, 2026-12-28): Possession-style but 5x more
     * permissive. Target strictly below 50% health and below 125% of the
     * wielder's EP; with Spiritual Attack Resistance/Nullification the limits
     * tighten to below 25% health and below 50% EP. The no_possession tag is
     * ignored completely, so it is not an input here.
     */
    public static boolean canPossess(double targetHealth, double targetMaxHealth,
                                     double targetEp, double wielderEp,
                                     boolean spiritualProtected) {
        if (targetMaxHealth <= 0 || wielderEp <= 0) return false;
        double healthLimit = spiritualProtected ? 0.25 : 0.50;
        double epLimit = spiritualProtected ? 0.50 : 1.25;
        return targetHealth < targetMaxHealth * healthLimit
                && targetEp < wielderEp * epLimit;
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
