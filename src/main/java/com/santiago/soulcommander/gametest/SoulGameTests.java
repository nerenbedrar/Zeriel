package com.santiago.soulcommander.gametest;

import com.santiago.soulcommander.SoulCommanderMod;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.entity.human.CloneEntity;
import io.github.manasmods.tensura.registry.entity.HumanEntityTypes;
import net.minecraft.core.BlockPos;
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
     * The left-behind possession body is Tensura's CloneEntity: it must
     * spawn static and stay alive. Its life timer does not tick down on
     * its own without Possession's clone handling (observed: life stayed
     * 200 over 20 ticks), so SoulManager's watchdog enforces despawn.
     */
    @GameTest(template = "empty")
    public static void leftBodyCloneStays(GameTestHelper helper) {
        CloneEntity body = helper.spawn(HumanEntityTypes.CLONE.get(), new BlockPos(1, 2, 1));
        body.setStatic(true);
        body.setLife(300);
        helper.runAfterDelay(20, () -> {
            if (!body.isAlive() || !body.isStatic()) {
                helper.fail("Left-behind clone body died/despawned or lost static flag");
                return;
            }
            body.discard();
            helper.succeed();
        });
    }
}
