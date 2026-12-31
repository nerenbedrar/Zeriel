package com.santiago.soulcommander.gametest;

import com.santiago.soulcommander.SoulCommanderMod;
import com.santiago.soulcommander.core.SoulLogic;
import com.santiago.soulcommander.server.SoulManager;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.storage.TensuraStorages;
import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.Skeleton;
import net.minecraft.world.entity.monster.Zombie;
import net.minecraft.world.entity.ai.attributes.Attributes;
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
     * Takeover sleep gate. Santiago (2026-12-28): Rewrite gives the
     * SLEEP effect without touching sleepModeTime. Izan (2026-12-31,
     * 1.6.9): no limits, possess anything once it is in sleep, no
     * prior Possess needed; so SLEEP effect OR Sleep Mode opens the
     * gate, from Phase.NONE as well as Phase.POSSESS.
     */
    @GameTest(template = "empty")
    public static void rewriteSleepEffectRecognized(GameTestHelper helper) {
        Skeleton host = helper.spawn(EntityType.SKELETON, new BlockPos(1, 2, 1));
        helper.runAfterDelay(2, () -> {
            var ex = TensuraStorages.getExistenceFrom(host);
            // Awake: gate closed from every phase.
            if (ex != null) ex.setSleepModeTime(0);
            host.removeEffect(TensuraMobEffects.SLEEP);
            if (SoulManager.targetIsSleeping(host)
                    || SoulLogic.canTakeover(SoulLogic.Phase.NONE,
                            SoulManager.targetIsSleeping(host))
                    || SoulLogic.canTakeover(SoulLogic.Phase.POSSESS,
                            SoulManager.targetIsSleeping(host))) {
                helper.fail("Awake target opened Takeover gate");
                return;
            }
            // Sleep Mode alone counts (1.6.9), even without Possess.
            if (ex != null) ex.setSleepModeTime(1200);
            if (!SoulManager.targetIsSleeping(host)
                    || !SoulLogic.canTakeover(SoulLogic.Phase.NONE,
                            SoulManager.targetIsSleeping(host))) {
                helper.fail("Sleep Mode did not open Takeover gate");
                return;
            }
            // Rewrite effect counts, sleepModeTime untouched (-1 sentinel).
            if (ex != null) ex.setSleepModeTime(-1);
            int ticks = SoulLogic.rewriteSleepTicks(60);
            SoulManager.applyRewriteSleepEffect(host, ticks);
            int sleepModeTime = ex != null ? ex.getSleepModeTime() : -999;
            if (!host.hasEffect(TensuraMobEffects.SLEEP)
                    || !SoulManager.hostHasSleepEffect(host)
                    || !SoulLogic.canTakeover(SoulLogic.Phase.NONE,
                            SoulManager.targetIsSleeping(host))
                    || !SoulLogic.canTakeover(SoulLogic.Phase.POSSESS,
                            SoulManager.targetIsSleeping(host))
                    || sleepModeTime != -1) {
                helper.fail("Rewrite SLEEP effect not recognised: effect="
                        + host.hasEffect(TensuraMobEffects.SLEEP)
                        + " sleepModeTime=" + sleepModeTime);
                return;
            }
            // Effect gone (expired/stripped): gate closes again.
            host.removeEffect(TensuraMobEffects.SLEEP);
            if (SoulLogic.canTakeover(SoulLogic.Phase.NONE,
                    SoulManager.targetIsSleeping(host))) {
                helper.fail("Takeover gate stayed open without SLEEP effect");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * Santiago client test of joint 1.6.2 (2026-12-28): Takeover felt
     * like expulsion and gave no body/stats. The stat inheritance must
     * demonstrably land on the driver (permanent modifiers, uncapped,
     * body health) and clean up completely on removal.
     */
    @GameTest(template = "empty")
    public static void takeoverStatsAppliedAndRemoved(GameTestHelper helper) {
        Zombie host = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        Skeleton driver = helper.spawn(EntityType.SKELETON, new BlockPos(2, 2, 1));
        helper.runAfterDelay(2, () -> {
            host.getAttribute(Attributes.MAX_HEALTH).setBaseValue(123.0);
            host.setHealth(77.0f);
            host.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(31.0);
            host.getAttribute(Attributes.ARMOR).setBaseValue(14.0);
            double driverOrigHealth = driver.getMaxHealth();
            double driverOrigAttack = driver.getAttributeValue(Attributes.ATTACK_DAMAGE);
            int applied = SoulManager.applyTakeoverStats(driver, host);
            boolean ok = applied > 0
                    && Math.abs(driver.getMaxHealth() - 123.0) < 0.01
                    && Math.abs(driver.getHealth() - 77.0) < 0.01
                    && Math.abs(driver.getAttributeValue(Attributes.ATTACK_DAMAGE) - 31.0) < 0.01
                    && Math.abs(driver.getAttributeValue(Attributes.ARMOR) - 14.0) < 0.01
                    && driver.getAttribute(Attributes.MAX_HEALTH)
                            .getModifier(net.minecraft.resources.ResourceLocation
                                    .fromNamespaceAndPath("narutsaka_tensura",
                                            "takeover/generic.max_health")) != null;
            if (!ok) {
                helper.fail("Takeover stats not applied: applied=" + applied
                        + " maxHealth=" + driver.getMaxHealth()
                        + " health=" + driver.getHealth()
                        + " attack=" + driver.getAttributeValue(Attributes.ATTACK_DAMAGE)
                        + " armor=" + driver.getAttributeValue(Attributes.ARMOR));
                return;
            }
            SoulManager.removeTakeoverStats(driver);
            if (Math.abs(driver.getMaxHealth() - driverOrigHealth) > 0.01
                    || Math.abs(driver.getAttributeValue(Attributes.ATTACK_DAMAGE)
                            - driverOrigAttack) > 0.01) {
                helper.fail("Takeover stats not removed: maxHealth=" + driver.getMaxHealth()
                        + " attack=" + driver.getAttributeValue(Attributes.ATTACK_DAMAGE));
                return;
            }
            helper.succeed();
        });
    }

    /**
     * Santiago absorbed Rimuru without gaining wings/halo/horns: the
     * threshold must judge the body's EP (max/base), not leftover
     * current EP, and the grant must persist on the entity.
     */
    @GameTest(template = "empty")
    public static void angelicGrantFromBodyEp(GameTestHelper helper) {
        Zombie majin = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        helper.runAfterDelay(2, () -> {
            var ex = TensuraStorages.getExistenceFrom(majin);
            if (ex != null) ex.setEP(100.0); // spent current EP, boss-like
            io.github.manasmods.tensura.util.EnergyHelper.setBaseMaxEP(majin, 60000.0);
            double ep = SoulManager.purificationEp(majin);
            if (ep <= 40000.0 || !SoulLogic.unlocksAngelicForm(ep, 40000.0)) {
                helper.fail("Body EP not captured for angelic threshold: ep=" + ep);
                return;
            }
            if (SoulManager.isAngelic(majin) || !SoulManager.grantAngelicForm(majin)
                    || !SoulManager.isAngelic(majin) || SoulManager.grantAngelicForm(majin)) {
                helper.fail("Angelic grant/persistence broken");
                return;
            }
            helper.succeed();
        });
    }

    /**
     * Santiago clarified design (1.6.4 test): Takeover gives a physical
     * body with all stats/skills and eliminates the original mob; only
     * condition is the SLEEP effect, regardless of target. Consume must
     * discard the host, land stats/skills/equipment on the driver, and
     * exit cleanup must restore the driver.
     */
    @GameTest(template = "empty")
    public static void takeoverConsumesHost(GameTestHelper helper) {
        Zombie host = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        Skeleton driver = helper.spawn(EntityType.SKELETON, new BlockPos(2, 2, 1));
        helper.runAfterDelay(2, () -> {
            host.getAttribute(Attributes.MAX_HEALTH).setBaseValue(150.0);
            host.setHealth(90.0f);
            host.getAttribute(Attributes.ATTACK_DAMAGE).setBaseValue(42.0);
            host.setItemSlot(net.minecraft.world.entity.EquipmentSlot.MAINHAND,
                    new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.DIAMOND_SWORD));
            var skill = io.github.manasmods.tensura.registry.skill.ResistanceSkills
                    .PHYSICAL_ATTACK_RESISTANCE.get();
            io.github.manasmods.tensura.ability.SkillHelper.learnSkill(host, skill);
            SoulManager.applyRewriteSleepEffect(host, 1200);
            double driverOrigHealth = driver.getMaxHealth();
            var copiedSkills = new java.util.ArrayList<io.github.manasmods.manascore.skill.api.ManasSkill>();
            var copiedEffects = new java.util.ArrayList<net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect>>();
            int applied = SoulManager.consumeTakeoverBody(driver, host, copiedSkills, copiedEffects);
            boolean ok = applied > 0
                    && host.isRemoved()
                    && Math.abs(driver.getMaxHealth() - 150.0) < 0.01
                    && Math.abs(driver.getHealth() - 90.0) < 2.0
                    && Math.abs(driver.getAttributeValue(Attributes.ATTACK_DAMAGE) - 42.0) < 0.01
                    && driver.getMainHandItem().is(net.minecraft.world.item.Items.DIAMOND_SWORD)
                    && io.github.manasmods.tensura.ability.SkillUtils.hasSkill(driver, skill)
                    && copiedSkills.contains(skill)
                    && !driver.hasEffect(TensuraMobEffects.SLEEP);
            if (!ok) {
                helper.fail("Takeover consume failed: applied=" + applied
                        + " hostRemoved=" + host.isRemoved()
                        + " maxHealth=" + driver.getMaxHealth()
                        + " health=" + driver.getHealth()
                        + " attack=" + driver.getAttributeValue(Attributes.ATTACK_DAMAGE)
                        + " hand=" + driver.getMainHandItem()
                        + " skill=" + io.github.manasmods.tensura.ability.SkillUtils.hasSkill(driver, skill)
                        + " copied=" + copiedSkills.size());
                return;
            }
            SoulManager.removeTakeoverStats(driver);
            if (Math.abs(driver.getMaxHealth() - driverOrigHealth) > 0.01) {
                helper.fail("Takeover exit did not restore driver maxHealth="
                        + driver.getMaxHealth());
                return;
            }
            helper.succeed();
        });
    }

    /**
     * v0.3.8 player targets + purify steal (Santiago, 2026-12-28):
     * players purifiable only Majin/Chaos, ultimate stolen, passive
     * suggestion blocks attacks. Mock players can crash ManasCore sync,
     * so player elimination/camera are not GameTested; the shared
     * transfer entry point is exercised mob-to-mob: all skills granted
     * at target mastery, non-ultimate kept by target (only ULTIMATE is
     * forgotten, and base Tensura registers no ultimate instance to
     * learn here; steal decision is unit-tested in SoulLogicTest).
     */
    @GameTest(template = "empty")
    public static void purifyTransferAndPlayerLogic(GameTestHelper helper) {
        if (!SoulLogic.isPurifiable("MAJIN", "minecraft", true, false)
                || !SoulLogic.isPurifiable("HOLY", "CHAOS", "minecraft", true, false)
                || SoulLogic.isPurifiable("HOLY", "HOLY", "minecraft", true, false)
                || !SoulLogic.purifyStealsSkill("ULTIMATE")
                || SoulLogic.purifyStealsSkill("UNIQUE")
                || !SoulLogic.suggestionBlocksAttacks(SoulLogic.Suggestion.PASSIVE)
                || SoulLogic.suggestionBlocksAttacks(SoulLogic.Suggestion.AGGRESSIVE)) {
            helper.fail("Player purify / ultimate steal / suggestion logic broken");
            return;
        }
        Zombie target = helper.spawn(EntityType.ZOMBIE, new BlockPos(1, 2, 1));
        Skeleton wielder = helper.spawn(EntityType.SKELETON, new BlockPos(2, 2, 1));
        helper.runAfterDelay(2, () -> {
            var skill = io.github.manasmods.tensura.registry.skill.ResistanceSkills
                    .PHYSICAL_ATTACK_RESISTANCE.get();
            io.github.manasmods.tensura.ability.SkillHelper.learnSkill(target, skill);
            SkillAPI.getSkillsFrom(target).getSkill(skill)
                    .ifPresent(inst -> inst.setMastery(123.0));
            int[] transfer = SoulManager.transferPurifiedSkills(wielder, target);
            double mastery = SkillAPI.getSkillsFrom(wielder).getSkill(skill)
                    .map(inst -> inst.getMastery()).orElse(-1.0);
            boolean ok = transfer[0] >= 1 && transfer[1] == 0
                    && io.github.manasmods.tensura.ability.SkillUtils.hasSkill(wielder, skill)
                    && Math.abs(mastery - 123.0) < 0.01
                    && io.github.manasmods.tensura.ability.SkillUtils.hasSkill(target, skill);
            if (!ok) {
                helper.fail("Purify transfer failed: granted=" + transfer[0]
                        + " stolen=" + transfer[1] + " mastery=" + mastery);
                return;
            }
            helper.succeed();
        });
    }
}
