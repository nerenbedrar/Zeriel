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

    /** Rewrite never expels: possessing stays possessing (Santiago, 1.6.2). */
    public static Phase phaseAfterRewrite(Phase phase) {
        return phase == Phase.POSSESS ? Phase.POSSESS : phase;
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
     * (minecraft-namespace) creatures are therefore never purifiable.
     * Players ARE purifiable, but only when their current or original
     * alignment is Majin/Chaos (Santiago decision, 2026-12-28); the
     * vanilla-namespace exclusion does not apply to them, since every
     * player entity type is minecraft:player.
     */
    public static boolean isPurifiable(String alignment, String entityNamespace,
                                       boolean isPlayer, boolean spiritualForm) {
        return isPurifiable(alignment, null, entityNamespace, isPlayer, spiritualForm);
    }

    /**
     * Majin/Chaos by current OR original alignment counts: named Demon
     * Lords such as Luminous Valentine (tensura_neb:luminous_valentine,
     * Santiago 2026-12-28: Purifying Touch did not work on her) can carry
     * a changed current alignment (e.g. Holy) over a Majin/Chaos origin,
     * and spiritual form no longer blocks purification. Vanilla-namespace
     * creatures (Tensura marks skeletons MAJIN) and players never count.
     * The physical-hit-connects rule still applies in SoulManager.
     */
    public static boolean isPurifiable(String alignment, String originalAlignment,
                                       String entityNamespace,
                                       boolean isPlayer, boolean spiritualForm) {
        return isPurifiable(alignment, originalAlignment, null,
                entityNamespace, isPlayer, spiritualForm);
    }

    /**
     * Explicit Majin allowlist (Santiago, 2026-12-28: "anade a Leon
     * Cromwell a la lista de majin"). Leon Cromwell ships in the pack as
     * the Fox Boss addon entity (pack config evidence:
     * foxboss_leon_cromwell:leon_cromwell_spawn_egg and
     * foxboss_leon_cromwell-common.toml; he is not in tensura.jar), and
     * his alignment need not be Majin/Chaos, so these entity ids count
     * as Majin for Purifying Touch regardless of alignment or spiritual
     * form. Alternate namespaces are listed defensively in case another
     * addon registers him. The allowlist never makes a player
     * purifiable (players need Majin/Chaos alignment) and
     * vanilla-namespace creatures are still never purifiable; the
     * physical-hit-connects rule (with
     * blocked vs not-Majin feedback) still applies in SoulManager, as
     * does the >40,000 body-EP angelic threshold.
     */
    private static final java.util.Set<String> PURIFIABLE_ENTITY_IDS = java.util.Set.of(
            "foxboss_leon_cromwell:leon_cromwell",
            "foxboss:leon_cromwell",
            "tensura_neb:leon_cromwell",
            "tensura:leon_cromwell");

    /** True if this exact entity type is on the Majin allowlist. */
    public static boolean isAllowlistedMajin(String entityId) {
        return entityId != null && PURIFIABLE_ENTITY_IDS.contains(entityId);
    }

    public static boolean isPurifiable(String alignment, String originalAlignment,
                                       String entityId, String entityNamespace,
                                       boolean isPlayer, boolean spiritualForm) {
        boolean majinChaos = "MAJIN".equals(alignment) || "CHAOS".equals(alignment)
                || "MAJIN".equals(originalAlignment) || "CHAOS".equals(originalAlignment);
        // Players (Santiago, 2026-12-28): purifiable only if Majin/Chaos
        // by current/original alignment. No namespace/allowlist shortcut.
        if (isPlayer) return majinChaos;
        if ("minecraft".equals(entityNamespace)) return false;
        if (isAllowlistedMajin(entityId)) return true;
        return majinChaos;
    }

    /**
     * Purifying Touch skill transfer (Santiago, 2026-12-28): purifying
     * grants ALL the target's skills; an ULTIMATE skill is stolen, i.e.
     * removed from the target (a purified player respawns without it; a
     * mob is eliminated anyway), and the wielder gains it at the
     * target's mastery. Non-ultimate skills are granted as copies.
     */
    public static boolean purifyStealsSkill(String skillType) {
        return "ULTIMATE".equals(skillType);
    }

    /**
     * Purifying Touch Unique gate (Izan, 2026-12-31 23:41, 1.6.12):
     * Unique skills are only gained through Purifying Touch once
     * Soul Commander itself is mastered. Without Mastery, Unique
     * skills are not granted (other skill types are unaffected).
     */
    /**
     * Purifying Touch absorb gate (Izan, 2026-12-31 23:42, 1.6.12):
     * absorbs only if the creature is at least 25% weaker in EP
     * (target total EP <= 75% of wielder total EP; 100 vs 75 absorbs).
     * Above 75% it does not absorb: massive spiritual damage instead.
     */
    public static boolean purifyAbsorbs(double targetTotalEp, double wielderTotalEp) {
        return wielderTotalEp > 0 && targetTotalEp <= wielderTotalEp * 0.75;
    }

    public static boolean purifyCanGrantUnique(String skillType, boolean soulCommanderMastered) {
        return !"UNIQUE".equals(skillType) || soulCommanderMastered;
    }

    /**
     * Suggestion on a player (Santiago, 2026-12-28): a player has no AI
     * to retarget, so passive is enforced by blocking the suggested
     * player's attacks, neutral is normal control, and aggressive is a
     * fighting compulsion (strength/speed urge refreshed by the server)
     * rather than forced inputs. Mobs keep target clearing/retargeting.
     */
    public static boolean suggestionBlocksAttacks(Suggestion suggestion) {
        return suggestion == Suggestion.PASSIVE;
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
     * Convert amount selection (Santiago, 2026-12-28): default 1,000, and
     * each shift+hold-skill+wheel notch moves it by the step for its
     * current magnitude: 1,000 steps up to 10,000, then 10,000 steps up to
     * 100,000, then 100,000 steps, and so on. Scrolling down retraces the
     * same ladder (100,000 -> 90,000 by 10,000; 10,000 -> 9,000 by 1,000).
     * Minimum is the base step (1,000) and there is no maximum: conversion
     * stops only when the source pool (aura or magicules) runs out.
     */
    public static double adjustConvertAmount(double current, int wheelSteps, double step) {
        double base = step > 0 ? step : 1000.0;
        double amount = current > base ? current : base;
        for (int i = 0; i < Math.abs(wheelSteps); i++) {
            if (wheelSteps > 0) {
                double increment = convertStepFor(amount, base);
                amount = Math.min(Double.MAX_VALUE / 2, amount + increment);
            } else {
                // Just below a power of ten the ladder used the smaller
                // step to get there, so measure magnitude from amount - 1
                // base unit: 100,000 steps down by 10,000, not 100,000.
                double decrement = convertStepFor(Math.max(base, amount - base), base);
                amount = Math.max(base, amount - decrement);
            }
        }
        return amount;
    }

    /** Step for an amount's magnitude: 1,000s below 10,000, 10,000s below 100,000, ... */
    private static double convertStepFor(double amount, double base) {
        double step = base;
        while (amount >= step * 10 && step < Double.MAX_VALUE / 20) {
            step *= 10;
        }
        return step;
    }

    /**
     * Hard aura cap (Izan playtest, 2026-12-31): aura can NEVER pass
     * 100% of max aura, however much is absorbed (spiritron magnet,
     * Convert, Purifying Touch). Overflowing aura gives insanity and
     * kills the wielder in Tensura, so every aura gain is clamped to
     * the cap and excess is simply not gained.
     */
    public static double cappedAura(double currentAura, double gain, double maxAura) {
        if (maxAura <= 0) return Math.max(0, currentAura);
        return Math.max(0, Math.min(maxAura, currentAura + Math.max(0, gain)));
    }

    /** Aura clamped to the 100% cap, for the per-second safety clamp. */
    public static double clampAuraToCap(double currentAura, double maxAura) {
        return cappedAura(currentAura, 0, maxAura);
    }

    /**
     * Resistance skills copied on Takeover (Izan playtest, 2026-12-31):
     * Tensura registers every resistance skill on every creature
     * (a salmon included) at mastery 0, so copying the learned list
     * verbatim tried to grant ALL resistances. Only a resistance the
     * body really has counts: mastery above 0. No real resistance,
     * no resistance copied.
     */
    public static boolean shouldCopyResistance(double mastery) {
        return mastery > 0;
    }

    /** Spiritron magnet only strips beings weaker than the wielder. */
    public static boolean magnetCanStrip(double wielderEp, double targetEp) {
        return targetEp < wielderEp;
    }

    /**
     * Takeover gate (Santiago clarification, 2026-12-28): possession phase
     * and the host is sleeping under the active SLEEP effect. NOT Tensura
     * Sleep Mode (sleepModeTime): Rewrite already gives the host the SLEEP
     * effect, and that effect alone is what Takeover recognises.
     */
    public static boolean canTakeover(Phase phase, boolean targetSleeping) {
        return phase != Phase.TAKEOVER && targetSleeping;
    }

    /**
     * Takeover EP condition (Izan, 2026-12-31 23:40, 1.6.12):
     * Possess/Suggestion/Rewrite work on any creature, but Takeover
     * additionally needs the sleeping creature's total EP to be
     * BELOW 50% of the wielder's total EP. At or above 50% it is
     * blocked.
     */
    public static boolean takeoverEpAllowed(double targetTotalEp, double wielderTotalEp) {
        return wielderTotalEp > 0 && targetTotalEp < wielderTotalEp * 0.5;
    }

    /** Rewrite SLEEP-effect duration in ticks from configured seconds. */
    public static int rewriteSleepTicks(int seconds) {
        return Math.max(0, seconds) * 20;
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
