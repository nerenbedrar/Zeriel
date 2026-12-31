package com.santiago.soulcommander.skill;

import com.santiago.soulcommander.SoulConfig;
import com.santiago.soulcommander.core.SoulLogic;
import com.santiago.soulcommander.server.SoulManager;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.skill.Skill;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;

import java.util.List;
import java.util.stream.IntStream;

/**
 * Soul Commander unique skill: one mode per action, no extra keybinds.
 * Overrides nextMode/canScroll (Tensura defaults would pin mode 0).
 */
public class SoulCommanderSkill extends Skill {
    public static final int MODE_POSSESS = 0;
    public static final int MODE_REWRITE = 1;
    public static final int MODE_TAKEOVER = 2;
    public static final int MODE_SUGGESTION = 3;
    public static final int MODE_PURIFYING_TOUCH = 4;
    public static final int MODE_CONVERT = 5;
    public static final int MODE_MAGNET = 6;

    private static final String[] MODE_IDS = {
            "possess", "rewrite", "takeover", "suggestion", "purifying_touch", "convert", "spiritron_magnet"
    };

    public SoulCommanderSkill() {
        super(SkillType.UNIQUE);
    }

    @Override
    public ResourceLocation getSkillIcon() {
        return ResourceLocation.fromNamespaceAndPath("narutsaka_tensura",
                "textures/skill/soul_commander.png");
    }

    @Override
    public double getDefaultAcquiringMagiculeCost() {
        return SoulConfig.ACQUIRE_MAGICULE_COST.get();
    }

    @Override
    public int getModes(ManasSkillInstance instance) {
        return MODE_IDS.length;
    }

    @Override
    public int nextMode(LivingEntity entity, ManasSkillInstance instance, int currentMode, boolean reverse) {
        return SoulLogic.cycleMode(currentMode, getModes(instance), reverse);
    }

    @Override
    public boolean canScroll(ManasSkillInstance instance, LivingEntity entity, int mode) {
        return true;
    }

    @Override
    public List<Integer> getModeLearningList(ManasSkillInstance instance) {
        return IntStream.range(0, MODE_IDS.length).boxed().toList();
    }

    @Override
    public String getModeId(ManasSkillInstance instance, int mode) {
        return mode >= 0 && mode < MODE_IDS.length ? MODE_IDS[mode] : "possess";
    }

    @Override
    public Component getModeName(ManasSkillInstance instance, int mode) {
        return Component.translatable("narutsaka_tensura.skill.soul_commander.mode." + (mode + 1));
    }

    @Override
    public double getMagiculeCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return switch (mode) {
            case MODE_POSSESS -> SoulConfig.POSSESS_COST.get();
            case MODE_REWRITE -> SoulConfig.REWRITE_COST.get();
            case MODE_TAKEOVER -> SoulConfig.TAKEOVER_COST.get();
            case MODE_SUGGESTION -> SoulConfig.SUGGESTION_COST.get();
            case MODE_PURIFYING_TOUCH -> SoulConfig.PURIFYING_TOUCH_COST.get();
            default -> 0.0;
        };
    }

    @Override
    public net.minecraft.network.chat.MutableComponent getSkillDescription() {
        return Component.translatable("narutsaka_tensura.skill.soul_commander.description");
    }

    @Override
    public double getAuraCost(LivingEntity entity, ManasSkillInstance instance, int mode) {
        return 0; // cost is asked in magicules, never aura
    }

    @Override
    public boolean canTick(ManasSkillInstance instance, LivingEntity entity) {
        return true;
    }

    /** Common Mas Tensura cost gate: charge before effect, refund if no
     * effect (1s cooldown shown). Purifying success shows 60s cooldown
     * (setCoolDown takes SECONDS). Convert costs 0. */
    @Override
    public void onPressed(ManasSkillInstance instance, LivingEntity entity, int keyNumber, int mode) {
        if (!(entity instanceof ServerPlayer player)) return;
        double cost = getMagiculeCost(entity, instance, mode);
        if (cost > 0) {
            if (EnergyHelper.isOutOfEnergy(entity, 0, cost)) {
                player.displayClientMessage(Component.translatable(
                        "tensura_soul_commander.message.no_magicules_cost", (long) cost), true);
                return;
            }
            EnergyHelper.drainEnergy(entity, entity, cost, false,
                    EnergyHelper.DrainType.MAGICULE, EnergyHelper.GainType.NONE);
        }
        boolean effect = SoulManager.onSkillPressed(player, mode);
        if (!effect) {
            if (cost > 0) EnergyHelper.gainMagicule(entity, cost, EnergyHelper.GainType.NONE);
            instance.setCoolDown(1, mode);
            return;
        }
        if (mode == MODE_PURIFYING_TOUCH) {
            instance.setCoolDown(SoulConfig.PURIFYING_TOUCH_COOLDOWN_SECONDS.get(), mode);
        }
        // Convert gave no Mastery (Izan, 2026-12-31): give an explicit
        // mastery point on every successful Convert, like other modes.
        if (mode == MODE_CONVERT) instance.addMasteryPoint(player, 1.0);
        else instance.addMasteryPoint(player);
    }
}
