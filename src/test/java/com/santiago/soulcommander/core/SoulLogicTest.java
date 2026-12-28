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
    @Test void possessThresholds5x() {
        // Below 50% health and below 125% of wielder EP: allowed, even stronger EP.
        assertTrue(SoulLogic.canPossess(49, 100, 124000, 100000, false));
        assertFalse(SoulLogic.canPossess(50, 100, 1000, 100000, false));
        assertFalse(SoulLogic.canPossess(10, 100, 125000, 100000, false));
        // Spiritual resistance/nullification tightens to 25% / 50%.
        assertTrue(SoulLogic.canPossess(24, 100, 49000, 100000, true));
        assertFalse(SoulLogic.canPossess(25, 100, 1000, 100000, true));
        assertFalse(SoulLogic.canPossess(10, 100, 50000, 100000, true));
        assertFalse(SoulLogic.canPossess(10, 100, 1000, 0, false));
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
        assertEquals(10000.0, SoulLogic.adjustConvertAmount(1000, 9, 1000));
        assertEquals(100000.0, SoulLogic.adjustConvertAmount(10000, 90, 1000));
        assertEquals(1000.0, SoulLogic.adjustConvertAmount(1000, -5, 1000));
        assertEquals(2000.0, SoulLogic.adjustConvertAmount(0, 1, 1000));
    }
    @Test void magnetOnlyWeaker() {
        assertTrue(SoulLogic.magnetCanStrip(100000, 50000));
        assertFalse(SoulLogic.magnetCanStrip(50000, 100000));
    }
    @Test void takeoverGate() {
        assertTrue(SoulLogic.canTakeover(SoulLogic.Phase.POSSESS, true));
        assertFalse(SoulLogic.canTakeover(SoulLogic.Phase.POSSESS, false));
        assertFalse(SoulLogic.canTakeover(SoulLogic.Phase.NONE, true));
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
}
