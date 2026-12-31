package com.santiago.soulcommander.core;

import org.junit.jupiter.api.Test;
import static org.junit.jupiter.api.Assertions.*;

class SoulLogicTest {
    @Test void angelicThresholdStrict() {
        assertFalse(SoulLogic.unlocksAngelicForm(40000, 40000));
        assertTrue(SoulLogic.unlocksAngelicForm(40001, 40000));
    }
    @Test void auraGainScales() {
        assertEquals(20000.0, SoulLogic.auraGainFromPurification(40000, 0.5));
        assertEquals(0.0, SoulLogic.auraGainFromPurification(0, 0.5));
    }
    @Test void possessThresholdsByEpBand() {
        // Below wielder EP: no health requirement (full health is fine).
        assertTrue(SoulLogic.canPossess(100, 100, 99999, 100000, false));
        assertTrue(SoulLogic.canPossess(100, 100, 50000, 100000, false));
        // 100-125% EP: the below-50% health rule applies only here.
        assertTrue(SoulLogic.canPossess(49, 100, 125000, 100000, false));
        assertFalse(SoulLogic.canPossess(50, 100, 125000, 100000, false));
        assertFalse(SoulLogic.canPossess(10, 100, 125001, 100000, false));
        // Spiritual protection hardens proportionally (confirmed):
        // free below 50% EP, 50-62.5% EP only below 25% health.
        assertTrue(SoulLogic.canPossess(100, 100, 49999, 100000, true));
        assertTrue(SoulLogic.canPossess(24, 100, 62500, 100000, true));
        assertFalse(SoulLogic.canPossess(25, 100, 62500, 100000, true));
        assertFalse(SoulLogic.canPossess(10, 100, 62501, 100000, true));
        assertFalse(SoulLogic.canPossess(10, 100, 1000, 0, false));
    }
    @Test void suggestionCyclePassiveNeutralAggressive() {
        assertEquals(SoulLogic.Suggestion.PASSIVE, SoulLogic.nextSuggestion(null));
        assertEquals(SoulLogic.Suggestion.NEUTRAL,
                SoulLogic.nextSuggestion(SoulLogic.Suggestion.PASSIVE));
        assertEquals(SoulLogic.Suggestion.AGGRESSIVE,
                SoulLogic.nextSuggestion(SoulLogic.Suggestion.NEUTRAL));
        assertEquals(SoulLogic.Suggestion.PASSIVE,
                SoulLogic.nextSuggestion(SoulLogic.Suggestion.AGGRESSIVE));
    }
    @Test void holyRepeatOnlyAfterAngelic() {
        assertEquals(10.0, SoulLogic.holyRepeatDamage(10, true, false, false));
        assertEquals(0.0, SoulLogic.holyRepeatDamage(10, false, false, false));
        assertEquals(0.0, SoulLogic.holyRepeatDamage(10, true, true, false));
        assertEquals(0.0, SoulLogic.holyRepeatDamage(10, true, false, true));
        assertEquals(0.0, SoulLogic.holyRepeatDamage(0, true, false, false));
    }
    @Test void conversionCaps() {
        assertEquals(500.0, SoulLogic.conversionAmount(500, 1000));
        assertEquals(1000.0, SoulLogic.conversionAmount(50000, 1000));
        assertEquals(0.0, SoulLogic.conversionAmount(0, 1000));
        // No maximum: a huge selected amount converts the whole pool.
        assertEquals(50000.0, SoulLogic.conversionAmount(50000, 1000000));
    }
    @Test void convertAmountWheel() {
        // Scaling ladder (Santiago, 2026-12-28): 1,000 steps to 10,000,
        // then 10,000 steps to 100,000, then 100,000 steps, etc.
        assertEquals(2000.0, SoulLogic.adjustConvertAmount(1000, 1, 1000));
        assertEquals(10000.0, SoulLogic.adjustConvertAmount(1000, 9, 1000));
        assertEquals(20000.0, SoulLogic.adjustConvertAmount(10000, 1, 1000));
        assertEquals(100000.0, SoulLogic.adjustConvertAmount(10000, 9, 1000));
        assertEquals(200000.0, SoulLogic.adjustConvertAmount(100000, 1, 1000));
        assertEquals(1000000.0, SoulLogic.adjustConvertAmount(1000, 27, 1000));
        // Down retraces the ladder symmetrically.
        assertEquals(9000.0, SoulLogic.adjustConvertAmount(10000, -1, 1000));
        assertEquals(10000.0, SoulLogic.adjustConvertAmount(20000, -1, 1000));
        assertEquals(90000.0, SoulLogic.adjustConvertAmount(100000, -1, 1000));
        assertEquals(100000.0, SoulLogic.adjustConvertAmount(200000, -1, 1000));
        assertEquals(1000.0, SoulLogic.adjustConvertAmount(1000000, -27, 1000));
        // Minimum 1,000, no maximum, invalid current starts at minimum.
        assertEquals(1000.0, SoulLogic.adjustConvertAmount(1000, -5, 1000));
        assertEquals(2000.0, SoulLogic.adjustConvertAmount(0, 1, 1000));
        assertEquals(1000.0, SoulLogic.adjustConvertAmount(500, 0, 1000));
    }
    @Test void magnetOnlyWeaker() {
        assertTrue(SoulLogic.magnetCanStrip(100000, 50000));
        assertFalse(SoulLogic.magnetCanStrip(50000, 100000));
    }
    @Test void takeoverGate() {
        // 1.6.9: sleeping is the only condition; no prior Possess needed.
        assertTrue(SoulLogic.canTakeover(SoulLogic.Phase.POSSESS, true));
        assertTrue(SoulLogic.canTakeover(SoulLogic.Phase.NONE, true));
        assertFalse(SoulLogic.canTakeover(SoulLogic.Phase.POSSESS, false));
        assertFalse(SoulLogic.canTakeover(SoulLogic.Phase.NONE, false));
        assertFalse(SoulLogic.canTakeover(SoulLogic.Phase.TAKEOVER, true));
    }
    @Test void rewriteSleepEffectTicksAndGate() {
        // Santiago clarification (2026-12-28): Takeover recognises the
        // SLEEP effect, not Sleep Mode. Effect duration is ticks.
        assertEquals(1200, SoulLogic.rewriteSleepTicks(60));
        assertEquals(0, SoulLogic.rewriteSleepTicks(0));
        assertEquals(0, SoulLogic.rewriteSleepTicks(-5));
        // Gate (1.6.9): target sleeping, nothing else; prior Possess
        // is not required and already-in-Takeover exits instead.
        assertTrue(SoulLogic.canTakeover(SoulLogic.Phase.POSSESS, true));
        assertTrue(SoulLogic.canTakeover(SoulLogic.Phase.NONE, true));
        assertFalse(SoulLogic.canTakeover(SoulLogic.Phase.POSSESS, false));
        assertFalse(SoulLogic.canTakeover(SoulLogic.Phase.NONE, false));
        assertFalse(SoulLogic.canTakeover(SoulLogic.Phase.TAKEOVER, true));
    }
    @Test void convertOnlyOutsidePossession() {
        assertTrue(SoulLogic.canConvert(SoulLogic.Phase.NONE));
        assertFalse(SoulLogic.canConvert(SoulLogic.Phase.POSSESS));
        assertFalse(SoulLogic.canConvert(SoulLogic.Phase.TAKEOVER));
    }
    @Test void takeoverStatsInheritedUncapped() {
        assertEquals(5000.0, SoulLogic.inheritedStat(5000));
        assertEquals(250.0, SoulLogic.inheritedStat(250));
        assertEquals(0.0, SoulLogic.inheritedStat(0));
        assertEquals(0.0, SoulLogic.inheritedStat(-10));
    }
    @Test void healthFractionPreserved() {
        assertEquals(500.0, SoulLogic.mappedHealth(10, 20, 1000), 1e-9);
        assertEquals(10.0, SoulLogic.mappedHealth(500, 1000, 20), 1e-9);
        assertEquals(20.0, SoulLogic.mappedHealth(9999, 1000, 20), 1e-9);
    }
    @Test void modeCycle() {
        assertEquals(1, SoulLogic.cycleMode(0, 6, false));
        assertEquals(0, SoulLogic.cycleMode(5, 6, false));
        assertEquals(5, SoulLogic.cycleMode(0, 6, true));
    }
    @Test void purifiableMajinChaosNotVanillaSkeleton() {
        // Regression: Tensura gives minecraft:skeleton Alignment.MAJIN.
        assertFalse(SoulLogic.isPurifiable("MAJIN", "minecraft", false, false));
        assertFalse(SoulLogic.isPurifiable("CHAOS", "minecraft", false, false));
        assertTrue(SoulLogic.isPurifiable("MAJIN", "tensura", false, false));
        assertTrue(SoulLogic.isPurifiable("CHAOS", "tensura", false, false));
        assertFalse(SoulLogic.isPurifiable("HOLY", "tensura", false, false));
        assertFalse(SoulLogic.isPurifiable("DEFAULT", "tensura", false, false));
        // Players: only Majin/Chaos current/original alignment counts,
        // even though the player entity namespace is minecraft.
        assertTrue(SoulLogic.isPurifiable("MAJIN", "minecraft", true, false));
        assertTrue(SoulLogic.isPurifiable("CHAOS", "minecraft", true, false));
        assertTrue(SoulLogic.isPurifiable("HOLY", "MAJIN", "minecraft", true, false));
        assertTrue(SoulLogic.isPurifiable("DEFAULT", "CHAOS", "minecraft", true, true));
        assertFalse(SoulLogic.isPurifiable("HOLY", "HOLY", "minecraft", true, false));
        assertFalse(SoulLogic.isPurifiable("DEFAULT", null, "minecraft", true, false));
        assertFalse(SoulLogic.isPurifiable(null, null, "minecraft", true, false));
        // Spiritual form no longer blocks; original alignment counts
        // (Luminous Valentine case: changed current alignment, Majin origin).
        assertTrue(SoulLogic.isPurifiable("MAJIN", "tensura", false, true));
        assertTrue(SoulLogic.isPurifiable("HOLY", "MAJIN", "tensura_neb", false, false));
        assertTrue(SoulLogic.isPurifiable("HOLY", "CHAOS", "tensura_neb", false, true));
        assertFalse(SoulLogic.isPurifiable("HOLY", "HOLY", "tensura_neb", false, false));
        assertFalse(SoulLogic.isPurifiable("HOLY", "MAJIN", "minecraft", false, false));
    }
    @Test void leonCromwellAllowlistedMajin() {
        // Santiago, 2026-12-28: Leon Cromwell counts as Majin regardless
        // of alignment (Fox Boss addon entity in the pack).
        assertTrue(SoulLogic.isAllowlistedMajin("foxboss_leon_cromwell:leon_cromwell"));
        assertTrue(SoulLogic.isPurifiable("HOLY", "HOLY",
                "foxboss_leon_cromwell:leon_cromwell", "foxboss_leon_cromwell", false, false));
        assertTrue(SoulLogic.isPurifiable(null, null,
                "foxboss_leon_cromwell:leon_cromwell", "foxboss_leon_cromwell", false, true));
        assertTrue(SoulLogic.isPurifiable("DEFAULT", null,
                "tensura_neb:leon_cromwell", "tensura_neb", false, false));
        // Exclusions preserved: allowlist never purifies a player
        // (Majin/Chaos alignment required) and vanilla creatures /
        // non-allowlisted Holy beings still do not count.
        assertFalse(SoulLogic.isPurifiable("HOLY", "HOLY",
                "foxboss_leon_cromwell:leon_cromwell", "foxboss_leon_cromwell", true, false));
        assertFalse(SoulLogic.isPurifiable("MAJIN", "MAJIN",
                "minecraft:skeleton", "minecraft", false, false));
        assertFalse(SoulLogic.isPurifiable("HOLY", "HOLY",
                "tensura:hinata_sakaguchi", "tensura", false, false));
        assertFalse(SoulLogic.isAllowlistedMajin(null));
        assertFalse(SoulLogic.isAllowlistedMajin("minecraft:skeleton"));
    }

    @org.junit.jupiter.api.Test
    void rewriteNeverExpels() {
        org.junit.jupiter.api.Assertions.assertEquals(SoulLogic.Phase.POSSESS,
                SoulLogic.phaseAfterRewrite(SoulLogic.Phase.POSSESS));
        org.junit.jupiter.api.Assertions.assertEquals(SoulLogic.Phase.NONE,
                SoulLogic.phaseAfterRewrite(SoulLogic.Phase.NONE));
        org.junit.jupiter.api.Assertions.assertEquals(SoulLogic.Phase.TAKEOVER,
                SoulLogic.phaseAfterRewrite(SoulLogic.Phase.TAKEOVER));
    }
    @Test void purifyStealsOnlyUltimate() {
        // Santiago: purifying grants all skills; ultimate is stolen.
        assertTrue(SoulLogic.purifyStealsSkill("ULTIMATE"));
        assertFalse(SoulLogic.purifyStealsSkill("UNIQUE"));
        assertFalse(SoulLogic.purifyStealsSkill("EXTRA"));
        assertFalse(SoulLogic.purifyStealsSkill("RESISTANCE"));
        assertFalse(SoulLogic.purifyStealsSkill(null));
    }
    @Test void suggestionPassiveBlocksPlayerAttacks() {
        assertTrue(SoulLogic.suggestionBlocksAttacks(SoulLogic.Suggestion.PASSIVE));
        assertFalse(SoulLogic.suggestionBlocksAttacks(SoulLogic.Suggestion.NEUTRAL));
        assertFalse(SoulLogic.suggestionBlocksAttacks(SoulLogic.Suggestion.AGGRESSIVE));
        assertFalse(SoulLogic.suggestionBlocksAttacks(null));
    }

    @Test void auraNeverPassesCap() {
        // Izan 2026-12-31: aura hard-capped at 100% however much absorbed.
        assertEquals(100.0, SoulLogic.cappedAura(90, 50, 100));
        assertEquals(100.0, SoulLogic.cappedAura(100, 100000, 100));
        assertEquals(95.0, SoulLogic.cappedAura(90, 5, 100));
        assertEquals(100.0, SoulLogic.clampAuraToCap(250, 100));
        assertEquals(40.0, SoulLogic.clampAuraToCap(40, 100));
    }
    @Test void onlyRealResistancesCopied() {
        // Salmon case: placeholder resistances at mastery 0 not copied.
        assertFalse(SoulLogic.shouldCopyResistance(0));
        assertTrue(SoulLogic.shouldCopyResistance(0.5));
        assertTrue(SoulLogic.shouldCopyResistance(100));
    }

    @Test void takeoverNeedsBelowHalfEp() {
        // Izan 2026-12-31 23:40: sleeping AND target EP < 50% of wielder.
        assertTrue(SoulLogic.takeoverEpAllowed(499, 1000));
        assertFalse(SoulLogic.takeoverEpAllowed(500, 1000));
        assertFalse(SoulLogic.takeoverEpAllowed(900, 1000));
        assertFalse(SoulLogic.takeoverEpAllowed(0, 0));
    }

    @Test void purifyUniqueNeedsMastery() {
        assertFalse(SoulLogic.purifyCanGrantUnique("UNIQUE", false));
        assertTrue(SoulLogic.purifyCanGrantUnique("UNIQUE", true));
        assertTrue(SoulLogic.purifyCanGrantUnique("ULTIMATE", false));
        assertTrue(SoulLogic.purifyCanGrantUnique("EXTRA", false));
    }

    @Test void purifyAbsorbsOnly25PercentWeaker() {
        assertTrue(SoulLogic.purifyAbsorbs(75, 100));
        assertTrue(SoulLogic.purifyAbsorbs(10, 100));
        assertFalse(SoulLogic.purifyAbsorbs(76, 100));
        assertFalse(SoulLogic.purifyAbsorbs(100, 100));
    }
}
