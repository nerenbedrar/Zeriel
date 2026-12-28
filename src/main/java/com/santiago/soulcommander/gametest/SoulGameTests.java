package com.santiago.soulcommander.gametest;

import com.santiago.soulcommander.SoulCommanderMod;
import com.santiago.soulcommander.core.SoulLogic;
import com.santiago.soulcommander.server.SoulManager;
import io.github.manasmods.tensura.effect.debuff.SleepEffect;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.storage.TensuraStorages;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Skeleton;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(SoulCommanderMod.MODID)
@PrefixGameTestTemplate(false)
public class SoulGameTests {

    @GameTest(template = "empty")
    public static void soulCommanderRegistered(GameTestHelper helper) {
        var skill = SkillAPI.getSkillRegistry().get(
                ResourceLocation.fromNamespaceAndPath("narutsaka_tensura", "soul_commander"));
        if (skill == null || skill != SoulCommanderMod.SOUL_COMMANDER.get()) {
            helper.fail("narutsaka_tensura:soul_commander not in ManasCore skill registry");
            return;
        }
        helper.succeed();
    }

    @GameTest(template = "empty")
    public static void soulCommanderModesCycle(GameTestHelper helper) {
        var skill = (com.santiago.soulcommander.skill.SoulCommanderSkill) SoulCommanderMod.SOUL_COMMANDER.get();
        var instance = skill.createDefaultInstance();
        if (skill.getModes(instance) != 6) {
            helper.fail("Expected 6 Soul Commander modes, got " + skill.getModes(instance));
            return;
        }
        int mode = 0;
        for (int i = 1; i <= 6; i++) {
            mode = skill.nextMode(null, instance, mode, false);
            if (mode != i % 6) {
                helper.fail("nextMode did not advance: step " + i + " gave " + mode);
                return;
            }
        }
        if (skill.nextMode(null, instance, 0, true) != 5 || !skill.canScroll(instance, null, 0)) {
            helper.fail("Reverse cycling / canScroll broken");
            return;
        }
        helper.succeed();
    }

    /**
     * Santiago real-client corrections (2026-12-28): EP-band possess
     * thresholds and the passive -> neutral -> aggressive suggestion
     * cycle, exercised in the GameTest server (no left-behind clone body
     * exists anymore to test).
     */
    @GameTest(template = "empty")
    public static void possessBandsAndSuggestionCycle(GameTestHelper helper) {
        if (!SoulLogic.canPossess(100, 100, 99999, 100000, false)
                || SoulLogic.canPossess(50, 100, 125000, 100000, false)
                || !SoulLogic.canPossess(49, 100, 125000, 100000, false)
                || !SoulLogic.canPossess(100, 100, 49999, 100000, true)
                || SoulLogic.canPossess(25, 100, 62500, 100000, true)) {
            helper.fail("EP-band possess thresholds broken");
            return;
        }
        if (SoulLogic.nextSuggestion(null) != SoulLogic.Suggestion.PASSIVE
                || SoulLogic.nextSuggestion(SoulLogic.Suggestion.PASSIVE)
                        != SoulLogic.Suggestion.NEUTRAL
                || SoulLogic.nextSuggestion(SoulLogic.Suggestion.NEUTRAL)
                        != SoulLogic.Suggestion.AGGRESSIVE
                || SoulLogic.nextSuggestion(SoulLogic.Suggestion.AGGRESSIVE)
                        != SoulLogic.Suggestion.PASSIVE) {
            helper.fail("Suggestion passive/neutral/aggressive cycle broken");
            return;
        }
        helper.succeed();
    }

    /** Regression (Santiago, 2026-12-28): Purifying Touch on a skeleton
     * granted all resistances; a skeleton is not a Majin/Chaos being and
     * must never be purifiable. */
    @GameTest(template = "empty")
    public static void skeletonNotPurifiable(GameTestHelper helper) {
        Skeleton skeleton = helper.spawn(EntityType.SKELETON, new BlockPos(1, 2, 1));
        var ex = TensuraStorages.getExistenceFrom(skeleton);
        helper.succeedWhen(() -> {
            if (SoulManager.isMajin(skeleton)) {
                helper.fail("Skeleton purifiable: alignment="
                        + (ex != null ? ex.getAlignment() : null)
                        + " original=" + (ex != null ? ex.getOriginalAlignment() : null)
                        + " EP=" + (ex != null ? ex.getEP() : -1));
            }
        });
    }

    /**
     * Regression (Santiago, 2026-12-28): Rewrite put the host to sleep but
     * Takeover did not recognise it as Sleep Mode. sleepModeTime is ticks
     * (Tensura clears it to -1 at full magicules), so Rewrite must set the
     * real state in ticks and re-asserting it after Tensura clears it must
     * restore recognition by Tensura's own isForcedSleeping check.
     */
    @GameTest(template = "empty")
    public static void rewriteSleepModeRecognized(GameTestHelper helper) {
        Skeleton host = helper.spawn(EntityType.SKELETON, new BlockPos(1, 2, 1));
        helper.runAfterDelay(2, () -> {
            int ticks = SoulLogic.rewriteSleepTicks(60);
            SoulManager.applyRewrittenSleep(host, ticks);
            var ex = TensuraStorages.getExistenceFrom(host);
            int sleepModeTime = ex != null ? ex.getSleepModeTime() : -999;
            if (sleepModeTime <= 60 || !SleepEffect.isForcedSleeping(host)
                    || !SoulManager.hostInSleepMode(host)
                    || !SoulLogic.canTakeoverAfterRewrite(SoulLogic.Phase.POSSESS,
                            true, 0, ticks, SoulManager.hostInSleepMode(host))) {
                helper.fail("Rewrite sleep not recognised: sleepModeTime="
                        + sleepModeTime + " forced=" + SleepEffect.isForcedSleeping(host));
                return;
            }
            // Simulate Tensura clearing Sleep Mode (full magicules) and
            // damage stripping the effect, then the tick re-assert.
            if (ex != null) ex.setSleepModeTime(-1);
            host.removeEffect(TensuraMobEffects.SLEEP);
            SoulManager.applyRewrittenSleep(host, ticks);
            if (!SoulManager.hostInSleepMode(host)
                    || !SleepEffect.isForcedSleeping(host)) {
                helper.fail("Re-asserted Rewrite sleep not recognised");
                return;
            }
            helper.succeed();
        });
    }
}
