package com.santiago.soulcommander.server;

import com.santiago.soulcommander.SoulCommanderMod;
import com.santiago.soulcommander.SoulConfig;
import com.santiago.soulcommander.core.SoulLogic;
import com.santiago.soulcommander.network.SoulPayloads;
import com.santiago.soulcommander.skill.SoulCommanderSkill;
import io.github.manasmods.manascore.attribute.api.ManasCoreAttributes;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.SkillHelper;
import io.github.manasmods.tensura.ability.SkillUtils;
import io.github.manasmods.tensura.ability.skill.Skill;
import io.github.manasmods.tensura.ability.subclass.ICloning;
import io.github.manasmods.tensura.damage.TensuraDamageTypes;
import io.github.manasmods.tensura.entity.human.CloneEntity;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.registry.skill.ResistanceSkills;
import io.github.manasmods.tensura.registry.entity.HumanEntityTypes;
import io.github.manasmods.tensura.storage.Alignment;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ep.IExistence;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.component.ResolvableProfile;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Soul Commander engine v0.3.0, implemented from scratch against Tensura /
 * ManasCore API signatures only (All Rights Reserved; no code/assets copied).
 *
 * Design closed by Santiago on 2026-12-28 for migration into Mas Tensura:
 * Possess uses Possession-style thresholds 5x more permissive (target below
 * 50% health and below 125% of the wielder's EP; 25%/50% with Spiritual
 * Attack Resistance/Nullification) and ignores the no_possession tag
 * completely. Short range (5), leaving your body behind as a static clone
 * body with a despawn timer (300s default), and in Takeover driving the
 * host body directly inheriting ALL its stats (no caps) and skills,
 * treated as Possession: inherited stats/skills are lost on death/detach,
 * only what Purifying Touch granted is kept. The soul attaches without
 * making the body its own (host AI keeps acting, undetectable even to
 * Great Sage, no Possession event fired), Rewrite into Sleep Mode gates
 * Takeover, Suggestion passive/aggressive, detaching returns the soul to
 * its own body. Holy passive repeats every landed attack in holy only
 * after wings/horns/halo are earned.
 *
 * Aura/magicule conversion is only the Convert mode: never passive, never
 * while possessing or in takeover. Skills work with aura only through
 * magicules converted beforehand.
 *
 * Safety contract: possession/takeover always exit cleanly (detach restores
 * visibility/physics/host AI/stats/copied skills and removes the left body)
 * on mode re-activation, /soulcommander detach, host or body death/despawn,
 * body timer expiry (watchdog), wielder death/respawn, disconnect,
 * dimension change, server stop, and any exception in tick handling.
 */
public final class SoulManager {
    private SoulManager() {}

    static final class State {
        SoulLogic.Phase phase = SoulLogic.Phase.NONE;
        UUID hostId;
        UUID bodyId;
        Vec3 origin;
        ResourceKey<Level> originDim;
        boolean hostWasNoAi;
        boolean hostWasInvulnerable;
        boolean hostWasInvisible;
        boolean rewrittenSleep;
        long purifyingCooldownUntil;
        long possessStartMillis;
        double convertAmount = -1; // selected Convert amount; -1 = config default
        final List<ManasSkill> copiedSkills = new ArrayList<>();
    }

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();
    /** host UUID -> true aggressive toward everything, false passive. */
    private static final Map<UUID, Boolean> SUGGESTIONS = new ConcurrentHashMap<>();
    private static final ThreadLocal<Boolean> HOLY_GUARD = ThreadLocal.withInitial(() -> false);
    private static long tick = 0;

    /** Attribute modifiers applied in takeover; removed on every exit path. */
    private static final List<Holder<Attribute>> TAKEOVER_ATTRIBUTES = List.of(
            Attributes.MAX_HEALTH, Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED,
            Attributes.ARMOR, Attributes.ARMOR_TOUGHNESS,
            Attributes.KNOCKBACK_RESISTANCE, Attributes.EXPLOSION_KNOCKBACK_RESISTANCE,
            Attributes.SAFE_FALL_DISTANCE, Attributes.FALL_DAMAGE_MULTIPLIER,
            Attributes.SCALE, Attributes.STEP_HEIGHT, Attributes.GRAVITY,
            Attributes.MOVEMENT_SPEED, Attributes.MOVEMENT_EFFICIENCY,
            Attributes.WATER_MOVEMENT_EFFICIENCY, Attributes.JUMP_STRENGTH,
            Attributes.SNEAKING_SPEED, Attributes.BURNING_TIME,
            Attributes.OXYGEN_BONUS, Attributes.SUBMERGED_MINING_SPEED,
            Attributes.MINING_EFFICIENCY, Attributes.SWEEPING_DAMAGE_RATIO,
            Attributes.ENTITY_INTERACTION_RANGE, Attributes.BLOCK_INTERACTION_RANGE,
            Attributes.LUCK, ManasCoreAttributes.SWIM_SPEED_MULTIPLIER);

    private static ResourceLocation takeoverModifierId(Holder<Attribute> attribute) {
        return ResourceLocation.fromNamespaceAndPath(SoulCommanderMod.MODID,
                "takeover/" + attribute.unwrapKey()
                        .map(key -> key.location().getPath()).orElse("stat"));
    }

    public static boolean hasSoulCommander(LivingEntity entity) {
        return SoulCommanderMod.SOUL_COMMANDER != null
                && SoulCommanderMod.SOUL_COMMANDER.get() != null
                && SkillUtils.hasSkill(entity, SoulCommanderMod.SOUL_COMMANDER.get());
    }

    public static boolean isAngelic(ServerPlayer player) {
        return player.getPersistentData().getBoolean("soul_commander_angelic");
    }

    private static State state(ServerPlayer player) {
        return STATES.computeIfAbsent(player.getUUID(), id -> new State());
    }

    private static IExistence existence(LivingEntity entity) {
        try {
            return TensuraStorages.getExistenceFrom(entity);
        } catch (Throwable t) {
            return null;
        }
    }

    private static void msg(ServerPlayer player, String key, Object... args) {
        player.displayClientMessage(Component.translatable(key, args), true);
    }

    // ------------------------------------------------------------------ modes

    /** Returns true if the mode had an effect (cost gate refunds otherwise). */
    public static boolean onSkillPressed(ServerPlayer player, int mode) {
        try {
            return switch (mode) {
                case SoulCommanderSkill.MODE_POSSESS -> togglePossess(player);
                case SoulCommanderSkill.MODE_REWRITE -> rewrite(player);
                case SoulCommanderSkill.MODE_TAKEOVER -> toggleTakeover(player);
                case SoulCommanderSkill.MODE_SUGGESTION -> suggestion(player);
                case SoulCommanderSkill.MODE_PURIFYING_TOUCH -> purifyingTouch(player);
                case SoulCommanderSkill.MODE_CONVERT -> convert(player);
                default -> {
                    msg(player, "tensura_soul_commander.message.unknown_mode", mode);
                    yield false;
                }
            };
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Soul Commander mode {} failed for {}", mode, player.getName().getString(), t);
            forceDetach(player, true);
            return false;
        }
    }

    private static LivingEntity targetedMob(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(range));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : player.level().getEntities(player, box,
                e -> e instanceof LivingEntity le && le.isAlive() && !(e instanceof ServerPlayer))) {
            var hit = e.getBoundingBox().inflate(0.3).clip(eye, end);
            if (hit.isPresent()) {
                double d = eye.distanceToSqr(hit.get());
                if (d < bestDist) {
                    bestDist = d;
                    best = (LivingEntity) e;
                }
            }
        }
        return best;
    }

    /** Find an entity in any dimension (host/body may be left in the origin dimension). */
    private static Entity findEntity(ServerPlayer player, UUID id) {
        if (id == null || player.server == null) return null;
        for (ServerLevel level : player.server.getAllLevels()) {
            Entity e = level.getEntity(id);
            if (e != null) return e;
        }
        return null;
    }

    private static LivingEntity host(ServerPlayer player) {
        Entity e = findEntity(player, state(player).hostId);
        return e instanceof LivingEntity le && le.isAlive() ? le : null;
    }

    private static CloneEntity body(ServerPlayer player) {
        Entity e = findEntity(player, state(player).bodyId);
        return e instanceof CloneEntity clone && !e.isRemoved() ? clone : null; // e.isRemoved: metodos de CloneEntity exigirian SmartBrainLib en compilacion
    }

    /**
     * Leave your body behind like Possession leaves a body: a static clone
     * with your profile/equipment where you stood, chunk-loaded, with the
     * Possession-style despawn timer. It is a real body: it can be hurt.
     * Returns null if spawning fails; possession then falls back to the
     * origin point so the player is never stranded.
     */
    private static CloneEntity spawnLeftBody(ServerPlayer player) {
        if (!(player.level() instanceof ServerLevel level)) return null;
        try {
            CloneEntity body = HumanEntityTypes.CLONE.get().create(level);
            if (body == null) return null;
            body.moveTo(player.getX(), player.getY(), player.getZ(),
                    player.getYRot(), player.getXRot());
            body.tame(player);
            body.setStatic(true);
            body.setChunkLoader(true);
            body.setProfile(new ResolvableProfile(player.getGameProfile()));
            body.copyEquipments(player);
            int despawnSeconds = SoulConfig.POSSESS_BODY_DESPAWN_SECONDS.get();
            // Clone life does not tick down on its own without Possession's
            // clone handling (verified in GameTest); our real-time watchdog
            // in tickPlayer enforces the despawn timer and discards the body.
            body.setLife(despawnSeconds < 0 ? Integer.MAX_VALUE : despawnSeconds);
            if (!level.addFreshEntity(body)) return null;
            return body;
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Could not spawn left-behind body for {}",
                    player.getName().getString(), t);
            return null;
        }
    }

    private static boolean togglePossess(ServerPlayer player) {
        State s = state(player);
        if (s.phase != SoulLogic.Phase.NONE) {
            detach(player, true);
            return true;
        }
        LivingEntity target = targetedMob(player, SoulConfig.POSSESS_RANGE.get());
        if (target == null) {
            msg(player, "tensura_soul_commander.message.no_target");
            return false;
        }
        // Other players' clone bodies cannot be possessed. The
        // no_possession tag is ignored completely (Santiago, 2026-12-28):
        // warden, hero boss, Hinata, Shizu, Gazel, Ifrit clone, armor
        // stands and dummies are all possessable if thresholds pass.
        if (target instanceof CloneEntity clone && !clone.isOwnedBy(player)) {
            msg(player, "tensura_soul_commander.message.no_possession_target");
            return false;
        }
        // Possession-style thresholds, 5x more permissive (Santiago,
        // 2026-12-28): below 50% health and 125% of wielder EP, tightened
        // to 25%/50% by Spiritual Attack Resistance/Nullification.
        boolean spiritualProtected = hasSpiritualProtection(target);
        IExistence targetEx = existence(target);
        IExistence selfEx = existence(player);
        double targetEp = targetEx != null ? targetEx.getEP() : 0;
        double wielderEp = selfEx != null ? selfEx.getEP() : 0;
        if (!SoulLogic.canPossess(target.getHealth(), target.getMaxHealth(),
                targetEp, wielderEp, spiritualProtected)) {
            msg(player, "tensura_soul_commander.message.possess_thresholds",
                    spiritualProtected ? 25 : 50, spiritualProtected ? 50 : 125);
            return false;
        }
        // Soul leaves its body behind and attaches inside the host without
        // making the body its own: host AI keeps acting, soul undetectable.
        s.origin = player.position();
        s.originDim = player.level().dimension();
        CloneEntity body = spawnLeftBody(player);
        s.bodyId = body != null ? body.getUUID() : null;
        s.phase = SoulLogic.Phase.POSSESS;
        s.hostId = target.getUUID();
        s.rewrittenSleep = false;
        s.possessStartMillis = System.currentTimeMillis();
        player.setInvisible(true);
        player.noPhysics = true;
        player.setInvulnerable(true);
        if (target instanceof Mob mob && mob.getTarget() == player) mob.setTarget(null);
        msg(player, "tensura_soul_commander.message.possessing", target.getDisplayName());
        return true;
    }

    private static boolean hasSpiritualProtection(LivingEntity target) {
        try {
            return SkillUtils.hasSkill(target, ResistanceSkills.SPIRITUAL_ATTACK_RESISTANCE.get())
                    || SkillUtils.hasSkill(target, ResistanceSkills.SPIRITUAL_ATTACK_NULLIFICATION.get());
        } catch (Throwable t) {
            return false;
        }
    }

    private static boolean rewrite(ServerPlayer player) {
        State s = state(player);
        LivingEntity host = host(player);
        if (s.phase != SoulLogic.Phase.POSSESS || host == null) {
            msg(player, "tensura_soul_commander.message.only_while_possessing");
            return false;
        }
        int seconds = SoulConfig.REWRITE_SLEEP_SECONDS.get();
        IExistence ex = existence(host);
        if (ex != null) {
            ex.setSleepModeTime(seconds);
            ex.markDirty();
        }
        host.addEffect(new MobEffectInstance(TensuraMobEffects.SLEEP, seconds * 20, 0, false, true));
        if (host instanceof Mob mob) mob.setTarget(null);
        s.rewrittenSleep = true;
        msg(player, "tensura_soul_commander.message.rewritten");
        return true;
    }

    private static boolean toggleTakeover(ServerPlayer player) {
        State s = state(player);
        if (s.phase == SoulLogic.Phase.TAKEOVER) {
            // Step back to coexisting possession inside the host.
            LivingEntity host = host(player);
            removeTakeoverStats(player);
            removeCopiedSkills(player, s);
            restoreHostControl(host, s);
            s.phase = SoulLogic.Phase.POSSESS;
            player.setInvisible(true);
            player.noPhysics = true;
            player.setInvulnerable(true);
            msg(player, "tensura_soul_commander.message.takeover_end");
            return true;
        }
        LivingEntity host = host(player);
        boolean sleeping = s.rewrittenSleep && host != null
                && (host.hasEffect(TensuraMobEffects.SLEEP)
                || (existence(host) != null && existence(host).getSleepModeTime() > 0));
        if (!SoulLogic.canTakeover(s.phase, sleeping)) {
            msg(player, "tensura_soul_commander.message.takeover_needs_sleep");
            return false;
        }
        s.phase = SoulLogic.Phase.TAKEOVER;
        s.hostWasNoAi = host instanceof Mob mob && mob.isNoAi();
        s.hostWasInvulnerable = host.isInvulnerable();
        s.hostWasInvisible = host.isInvisible();
        if (host instanceof Mob mob) {
            mob.setNoAi(true);
            mob.setTarget(null);
        }
        // Like Possession, you now drive the body directly: the host entity
        // is hidden and anchored onto you while its stats (capped like
        // Possession) and intrinsic skills are copied onto you.
        host.setInvulnerable(true);
        host.setInvisible(true);
        host.noPhysics = true;
        player.setInvisible(false);
        player.noPhysics = false;
        player.setInvulnerable(false);
        player.teleportTo(host.getX(), host.getY(), host.getZ());
        applyTakeoverStats(player, host);
        copyIntrinsicSkills(player, host, s);
        msg(player, "tensura_soul_commander.message.takeover");
        return true;
    }

    private static void restoreHostControl(LivingEntity host, State s) {
        if (host == null) return;
        if (host instanceof Mob mob) mob.setNoAi(s.hostWasNoAi);
        host.setInvulnerable(s.hostWasInvulnerable);
        host.setInvisible(s.hostWasInvisible);
        host.noPhysics = false;
    }

    /**
     * Inherit ALL host body stats onto the wielder with no caps (Santiago,
     * 2026-12-28; old Possession 1000 HP / 100 attack caps removed).
     * Movement speed and jump still use Tensura's mob->player conversion so
     * the body is drivable; every other attribute is the host's raw value.
     * Health fraction is preserved. EP/aura/magicule pools stay the
     * wielder's. Removed on every exit, including death.
     */
    private static void applyTakeoverStats(ServerPlayer player, LivingEntity host) {
        double oldMax = player.getMaxHealth();
        double health = player.getHealth();
        for (Holder<Attribute> attribute : TAKEOVER_ATTRIBUTES) {
            if (attribute == Attributes.MOVEMENT_SPEED) {
                setTakeoverStat(player, attribute, ICloning.getConvertedMovementSpeed(
                        attributeValue(host, attribute, 0.25), false));
            } else if (attribute == Attributes.JUMP_STRENGTH) {
                setTakeoverStat(player, attribute, ICloning.getConvertedJumpStrength(
                        attributeValue(host, attribute, 0.42), false));
            } else if (attribute == Attributes.MAX_HEALTH) {
                setTakeoverStat(player, attribute, SoulLogic.inheritedStat(host.getMaxHealth()));
            } else {
                AttributeInstance hostInstance = host.getAttribute(attribute);
                if (hostInstance != null) {
                    setTakeoverStat(player, attribute,
                            SoulLogic.inheritedStat(hostInstance.getValue()));
                }
            }
        }
        player.refreshDimensions();
        if (player.isAlive()) {
            player.setHealth((float) Math.max(1.0,
                    SoulLogic.mappedHealth(health, oldMax, player.getMaxHealth())));
        }
    }

    private static double attributeValue(LivingEntity entity, Holder<Attribute> attribute,
                                         double fallback) {
        AttributeInstance instance = entity.getAttribute(attribute);
        return instance != null ? instance.getValue() : fallback;
    }

    private static void setTakeoverStat(ServerPlayer player, Holder<Attribute> attribute,
                                        double targetValue) {
        AttributeInstance instance = player.getAttribute(attribute);
        if (instance == null) return;
        ResourceLocation id = takeoverModifierId(attribute);
        instance.removeModifier(id);
        double amount = targetValue - instance.getValue();
        if (Math.abs(amount) > 1.0e-9) {
            instance.addTransientModifier(new AttributeModifier(
                    id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
    }

    private static void removeTakeoverStats(ServerPlayer player) {
        double oldMax = player.getMaxHealth();
        double health = player.getHealth();
        for (Holder<Attribute> attribute : TAKEOVER_ATTRIBUTES) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null) instance.removeModifier(takeoverModifierId(attribute));
        }
        player.refreshDimensions();
        if (player.isAlive() && health > 0) {
            player.setHealth((float) Math.max(1.0,
                    SoulLogic.mappedHealth(health, oldMax, player.getMaxHealth())));
        }
    }

    /**
     * Inherit ALL the host body's skills temporarily, treated as Possession
     * (Santiago, 2026-12-28): removed on every takeover exit including
     * death; only skills obtained through Purifying Touch (granted
     * permanently in purify(), never tracked here) are kept. Skips skills
     * the wielder already has, Soul Commander itself, and
     * Possession/Possession Magic (no nested possession).
     */
    private static void copyIntrinsicSkills(ServerPlayer player, LivingEntity host, State s) {
        if (!SoulConfig.TAKEOVER_COPY_SKILLS.get()) return;
        List<ManasSkillInstance> hostSkills;
        try {
            hostSkills = new ArrayList<>(SkillAPI.getSkillsFrom(host).getLearnedSkills());
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Could not read host skills for takeover copy", t);
            return;
        }
        for (ManasSkillInstance instance : hostSkills) {
            ManasSkill skill = instance.getSkill();
            if (!(skill instanceof Skill)) continue;
            if (SoulCommanderMod.SOUL_COMMANDER != null && skill == SoulCommanderMod.SOUL_COMMANDER.get()) continue;
            ResourceLocation id = skill.getRegistryName();
            if (id != null && id.getNamespace().equals("tensura")
                    && (id.getPath().equals("possession")
                    || id.getPath().equals("possession_magic"))) continue;
            if (SkillUtils.hasSkill(player, skill)) continue;
            try {
                if (SkillHelper.learnSkill(player, skill)) s.copiedSkills.add(skill);
            } catch (Throwable t) {
                SoulCommanderMod.LOGGER.error("Could not copy host intrinsic skill {}", id, t);
            }
        }
    }

    private static void removeCopiedSkills(ServerPlayer player, State s) {
        for (ManasSkill skill : new ArrayList<>(s.copiedSkills)) {
            try {
                SkillAPI.getSkillsFrom(player).getSkill(skill)
                        .ifPresent(instance -> SkillAPI.getSkillsFrom(player).forgetSkill(instance));
            } catch (Throwable t) {
                SoulCommanderMod.LOGGER.error("Could not remove copied takeover skill {}",
                        skill.getRegistryName(), t);
            }
        }
        s.copiedSkills.clear();
    }

    private static boolean suggestion(ServerPlayer player) {
        LivingEntity target = host(player);
        if (target == null) target = targetedMob(player, SoulConfig.POSSESS_RANGE.get());
        if (target == null) {
            msg(player, "tensura_soul_commander.message.no_target");
            return false;
        }
        boolean aggressive = !SUGGESTIONS.getOrDefault(target.getUUID(), false);
        SUGGESTIONS.put(target.getUUID(), aggressive);
        if (!aggressive && target instanceof Mob mob) mob.setTarget(null);
        msg(player, aggressive
                ? "tensura_soul_commander.message.suggestion_aggressive"
                : "tensura_soul_commander.message.suggestion_passive");
        return true;
    }

    private static boolean purifyingTouch(ServerPlayer player) {
        State s = state(player);
        long now = System.currentTimeMillis();
        if (now < s.purifyingCooldownUntil) {
            msg(player, "tensura_soul_commander.message.cooldown",
                    (s.purifyingCooldownUntil - now + 999) / 1000);
            return false;
        }
        int seconds = SoulConfig.PURIFYING_TOUCH_SECONDS.get();
        player.addEffect(new MobEffectInstance(SoulCommanderMod.PURIFYING_TOUCH,
                seconds * 20, 0, false, true));
        s.purifyingCooldownUntil = now + SoulConfig.PURIFYING_TOUCH_COOLDOWN_SECONDS.get() * 1000L;
        msg(player, "tensura_soul_commander.message.purifying_ready", seconds);
        return true;
    }

    /**
     * Convert A (Santiago, 2026-12-28): the ONLY aura/magicule conversion.
     * Activate converts the selected amount (default 1,000, no maximum,
     * stops when the source pool runs out) of aura into magicules; sneak +
     * activate inverts direction (magicules into aura); shift + hold skill
     * key + mouse wheel changes the selected amount in 1,000 steps (client
     * packet, see onConvertAmountWheel). Blocked while possessing/in
     * takeover, with clear feedback.
     */
    public static void onConvertAmountWheel(ServerPlayer player, int wheelSteps) {
        if (!hasSoulCommander(player)) return;
        int steps = Math.max(-64, Math.min(64, wheelSteps));
        if (steps == 0) return;
        State s = state(player);
        double current = s.convertAmount > 0 ? s.convertAmount
                : SoulConfig.CONVERSION_DEFAULT_AMOUNT.get();
        s.convertAmount = SoulLogic.adjustConvertAmount(current, steps, 1000.0);
        msg(player, "tensura_soul_commander.message.convert_amount", (long) s.convertAmount);
    }

    private static double selectedConvertAmount(State s) {
        return s.convertAmount > 0 ? s.convertAmount
                : SoulConfig.CONVERSION_DEFAULT_AMOUNT.get();
    }
    private static boolean convert(ServerPlayer player) {
        State s = state(player);
        if (!SoulLogic.canConvert(s.phase)) {
            msg(player, "tensura_soul_commander.message.convert_blocked");
            return false;
        }
        IExistence ex = existence(player);
        if (ex == null) return false;
        double chunk = selectedConvertAmount(s);
        if (player.isShiftKeyDown()) {
            // magicules -> spiritrons -> aura (holy power)
            double amount = SoulLogic.conversionAmount(ex.getMagicule(), chunk);
            if (amount <= 0) { msg(player, "tensura_soul_commander.message.no_magicules"); return false; }
            ex.setMagicule(ex.getMagicule() - amount);
            ex.setAura(ex.getAura() + amount / SoulConfig.AURA_TO_MAGICULE_RATE.get());
            msg(player, "tensura_soul_commander.message.converted_magicules", (long) amount);
        } else {
            // aura (holy power) -> spiritrons -> magicules
            double amount = SoulLogic.conversionAmount(ex.getAura(), chunk);
            if (amount <= 0) { msg(player, "tensura_soul_commander.message.no_aura"); return false; }
            ex.setAura(ex.getAura() - amount);
            ex.setMagicule(ex.getMagicule() + amount * SoulConfig.AURA_TO_MAGICULE_RATE.get());
            msg(player, "tensura_soul_commander.message.converted_aura", (long) amount);
        }
        ex.markDirty();
        return true;
    }

    // ------------------------------------------------------------------ detach

    public static void detach(ServerPlayer player, boolean returnToOrigin) {
        State s = state(player);
        if (s.phase == SoulLogic.Phase.NONE) return;
        LivingEntity host = host(player);
        CloneEntity body = body(player);
        Vec3 bodyPos = body != null ? body.position() : null;
        if (s.phase == SoulLogic.Phase.TAKEOVER) {
            removeTakeoverStats(player);
            removeCopiedSkills(player, s);
        }
        restoreHostControl(host, s);
        s.phase = SoulLogic.Phase.NONE;
        s.hostId = null;
        s.bodyId = null;
        s.rewrittenSleep = false;
        player.setInvisible(false);
        player.noPhysics = false;
        player.setInvulnerable(false);
        if (body != null) body.discard();
        if (returnToOrigin && bodyPos != null
                && player.level().dimension().equals(s.originDim)) {
            // Soul returns to the body it left behind.
            player.teleportTo(bodyPos.x, bodyPos.y, bodyPos.z);
        } else if (returnToOrigin && s.origin != null
                && player.level().dimension().equals(s.originDim)) {
            player.teleportTo(s.origin.x, s.origin.y, s.origin.z);
        } else if (host != null) {
            player.teleportTo(host.getX(), host.getY(), host.getZ());
        }
        s.origin = null;
        msg(player, "tensura_soul_commander.message.detached");
    }

    private static void forceDetach(ServerPlayer player, boolean returnToOrigin) {
        try {
            detach(player, returnToOrigin);
        } catch (Throwable t) {
            State s = state(player);
            try { removeTakeoverStats(player); } catch (Throwable ignored) {}
            try { removeCopiedSkills(player, s); } catch (Throwable ignored) {}
            try {
                CloneEntity body = body(player);
                if (body != null) body.discard();
            } catch (Throwable ignored) {}
            s.phase = SoulLogic.Phase.NONE;
            s.hostId = null;
            s.bodyId = null;
            player.setInvisible(false);
            player.noPhysics = false;
            player.setInvulnerable(false);
        }
    }

    // ------------------------------------------------------------------ tick

    private static void onServerTick(ServerTickEvent.Post event) {
        tick++;
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            try {
                tickPlayer(player);
            } catch (Throwable t) {
                SoulCommanderMod.LOGGER.error("Soul Commander tick failed for {}",
                        player.getName().getString(), t);
                forceDetach(player, true);
            }
        }
        if (tick % 20 == 0) tickSuggestions(event);
    }

    private static void tickPlayer(ServerPlayer player) {
        if (!hasSoulCommander(player)) return;
        State s = state(player);
        if (s.phase != SoulLogic.Phase.NONE) {
            LivingEntity host = host(player);
            if (host == null || host.level() != player.level()) {
                // Host died/despawned/changed dimension: soul returns safely.
                forceDetach(player, true);
                return;
            }
            // Watchdog: left-behind body gone (killed/despawned) or its
            // Possession-style timer expired -> soul returns to its body.
            if (s.bodyId != null && body(player) == null) {
                msg(player, "tensura_soul_commander.message.body_lost");
                forceDetach(player, true);
                return;
            }
            int despawnSeconds = SoulConfig.POSSESS_BODY_DESPAWN_SECONDS.get();
            if (despawnSeconds >= 0 && System.currentTimeMillis() - s.possessStartMillis
                    > despawnSeconds * 1000L) {
                msg(player, "tensura_soul_commander.message.body_expired");
                forceDetach(player, true);
                return;
            }
            if (s.phase == SoulLogic.Phase.POSSESS) {
                // Soul anchored inside host; camera follows host. Host AI acts.
                player.teleportTo(host.getX(), host.getY(), host.getZ());
                player.setYRot(host.getYRot());
                player.setXRot(host.getXRot());
                player.setDeltaMovement(Vec3.ZERO);
                player.fallDistance = 0;
            } else { // TAKEOVER: host body driven by the wielder
                host.teleportTo(player.getX(), player.getY(), player.getZ());
                host.setYRot(player.getYRot());
                host.setYHeadRot(player.getYHeadRot());
                host.setXRot(player.getXRot());
                host.setDeltaMovement(Vec3.ZERO);
                host.fallDistance = 0;
            }
        }
        if (tick % 20 == 0) {
            spiritronMagnet(player, s);
        }
    }

    /** Magnet: only in control/incarnated/takeover states (takeover or angelic form). */
    private static void spiritronMagnet(ServerPlayer player, State s) {
        boolean active = s.phase == SoulLogic.Phase.TAKEOVER || isAngelic(player);
        if (!active) return;
        IExistence self = existence(player);
        if (self == null) return;
        int radius = SoulConfig.MAGNET_RADIUS.get();
        double drain = SoulConfig.MAGNET_DRAIN_PER_SECOND.get();
        if (drain <= 0) return;
        List<LivingEntity> nearby = new ArrayList<>(player.level().getEntitiesOfClass(
                LivingEntity.class, player.getBoundingBox().inflate(radius),
                e -> e != player && e.isAlive() && !(e instanceof ServerPlayer)
                        && !e.getUUID().equals(s.hostId) && !e.getUUID().equals(s.bodyId)));
        nearby.sort(Comparator.comparingDouble(player::distanceToSqr));
        int stripped = 0;
        double gained = 0;
        for (LivingEntity target : nearby) {
            if (stripped >= SoulConfig.MAGNET_MAX_ENTITIES.get()) break;
            IExistence ex = existence(target);
            if (ex == null || !SoulLogic.magnetCanStrip(self.getEP(), ex.getEP())) continue;
            double fromAura = Math.min(ex.getAura(), drain);
            double fromMagicule = Math.min(ex.getMagicule(), drain - fromAura);
            if (fromAura + fromMagicule <= 0) continue;
            ex.setAura(ex.getAura() - fromAura);
            ex.setMagicule(ex.getMagicule() - fromMagicule);
            ex.markDirty();
            gained += fromAura + fromMagicule / SoulConfig.AURA_TO_MAGICULE_RATE.get();
            stripped++;
        }
        if (gained > 0) {
            self.setAura(self.getAura() + gained);
            self.markDirty();
        }
    }

    private static void tickSuggestions(ServerTickEvent.Post event) {
        SUGGESTIONS.entrySet().removeIf(entry -> {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                Entity e = level.getEntity(entry.getKey());
                if (e instanceof Mob mob && mob.isAlive()) {
                    if (!entry.getValue()) {
                        mob.setTarget(null);
                    } else if (mob.getTarget() == null || !mob.getTarget().isAlive()) {
                        LivingEntity nearest = null;
                        double best = Double.MAX_VALUE;
                        for (LivingEntity candidate : mob.level().getEntitiesOfClass(
                                LivingEntity.class, mob.getBoundingBox().inflate(24),
                                c -> c != mob && c.isAlive())) {
                            double d = mob.distanceToSqr(candidate);
                            if (d < best) { best = d; nearest = candidate; }
                        }
                        if (nearest != null) mob.setTarget(nearest);
                    }
                    return false;
                }
            }
            return true; // host gone
        });
    }

    // ------------------------------------------------------------------ combat

    private static void onLivingDamagePost(LivingDamageEvent.Post event) {
        if (HOLY_GUARD.get()) return;
        LivingEntity target = event.getEntity();
        if (!(event.getSource().getEntity() instanceof ServerPlayer player)) return;
        if (!hasSoulCommander(player) || target == player) return;
        double dealt = event.getNewDamage();
        try {
            // Purifying Touch: only if the physical hit actually connected
            // (dealt > 0 after resistances/barriers/nullification).
            if (dealt > 0 && player.hasEffect(SoulCommanderMod.PURIFYING_TOUCH)
                    && isPhysicalMelee(event.getSource()) && isMajin(target)) {
                player.removeEffect(SoulCommanderMod.PURIFYING_TOUCH);
                purify(player, target);
                return;
            }
            // Holy passive (Santiago, 2026-12-28): only after wings/horns/
            // halo, every landed attack repeats once in holy for the same
            // damage. Guard + already-holy check prevent recursion, and
            // Purifying Touch above returns first so it never fires twice.
            double bonus = SoulLogic.holyRepeatDamage(dealt, isAngelic(player),
                    event.getSource().is(TensuraDamageTypes.HOLY_DAMAGE), HOLY_GUARD.get());
            if (bonus > 0 && target.isAlive()) {
                HOLY_GUARD.set(true);
                try {
                    DamageSource holy = target.damageSources().source(
                            TensuraDamageTypes.HOLY_DAMAGE, player);
                    target.hurt(holy, (float) bonus);
                } finally {
                    HOLY_GUARD.set(false);
                }
            }
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Soul Commander damage handling failed", t);
        }
    }

    private static boolean isPhysicalMelee(DamageSource source) {
        return source.is(DamageTypes.PLAYER_ATTACK) || source.is(DamageTypes.MOB_ATTACK)
                || source.is(DamageTypes.MOB_ATTACK_NO_AGGRO);
    }

    public static boolean isMajin(LivingEntity entity) {
        IExistence ex = existence(entity);
        if (ex == null || ex.isSpiritualForm()) return false;
        return ex.getAlignment() == Alignment.MAJIN;
    }

    private static void purify(ServerPlayer player, LivingEntity majin) {
        IExistence majinEx = existence(majin);
        double ep = majinEx != null ? majinEx.getEP() : 0;
        // Grant all skills the Majin had.
        List<ManasSkillInstance> skills = new ArrayList<>();
        try {
            skills.addAll(SkillAPI.getSkillsFrom(majin).getLearnedSkills());
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Could not read Majin skills", t);
        }
        int granted = 0;
        for (ManasSkillInstance instance : skills) {
            if (SoulCommanderMod.SOUL_COMMANDER != null && instance.getSkill() == SoulCommanderMod.SOUL_COMMANDER.get()) continue;
            try {
                if (SkillHelper.learnSkill(player, instance.getSkill())) granted++;
            } catch (Throwable t) {
                SoulCommanderMod.LOGGER.error("Could not grant purified skill {}", instance.getSkillId(), t);
            }
        }
        // Absorb as raw holy power: aura scaled by EP.
        IExistence self = existence(player);
        double auraGain = SoulLogic.auraGainFromPurification(ep, SoulConfig.PURIFY_AURA_RATIO.get());
        if (self != null && auraGain > 0) {
            self.setAura(self.getAura() + auraGain);
            self.markDirty();
        }
        boolean angelic = SoulLogic.unlocksAngelicForm(ep, SoulConfig.ANGELIC_EP_THRESHOLD.get());
        if (angelic && !isAngelic(player)) {
            player.getPersistentData().putBoolean("soul_commander_angelic", true);
            syncWings(player);
            msg(player, "tensura_soul_commander.message.angelic_form");
        }
        // No ego, mind, form or physical form remains: removed, no drops.
        if (player.level() instanceof ServerLevel level) {
            level.sendParticles(ParticleTypes.END_ROD, majin.getX(), majin.getY() + 1, majin.getZ(),
                    80, 0.5, 1.0, 0.5, 0.05);
            level.playSound(null, majin.blockPosition(), SoundEvents.BEACON_ACTIVATE,
                    SoundSource.PLAYERS, 1.0f, 1.4f);
        }
        SUGGESTIONS.remove(majin.getUUID());
        majin.discard();
        msg(player, "tensura_soul_commander.message.purified", granted, (long) auraGain);
    }

    public static void syncWings(ServerPlayer player) {
        PacketDistributor.sendToAllPlayers(new SoulPayloads.WingsSync(player.getUUID(), isAngelic(player)));
    }

    // ------------------------------------------------------------------ events

    private static void onAttackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && state(player).phase == SoulLogic.Phase.POSSESS) {
            event.setCanceled(true); // a coexisting soul does not strike
        }
    }

    private static void onChangeTarget(LivingChangeTargetEvent event) {
        // Undetectable soul: nothing may target a possessing wielder.
        if (event.getNewAboutToBeSetTarget() instanceof ServerPlayer player
                && state(player).phase == SoulLogic.Phase.POSSESS) {
            event.setCanceled(true);
        }
    }

    private static void onLivingDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Treated as Possession: inherited takeover stats/skills are
            // removed here on death; Purifying Touch grants stay permanent.
            forceDetach(player, false);
        }
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) forceDetach(player, false);
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) forceDetach(player, false);
    }

    private static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) forceDetach(player, false);
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            for (ServerPlayer online : player.server.getPlayerList().getPlayers()) {
                PacketDistributor.sendToPlayer(player,
                        new SoulPayloads.WingsSync(online.getUUID(), isAngelic(online)));
            }
            syncWings(player);
        }
    }

    private static void onServerStopping(ServerStoppingEvent event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            forceDetach(player, false);
        }
        STATES.clear();
        SUGGESTIONS.clear();
    }

    private static void onRegisterCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("soulcommander")
                .then(Commands.literal("grant").requires(s -> s.hasPermission(2))
                        .executes(ctx -> {
                            ServerPlayer p = ctx.getSource().getPlayerOrException();
                            boolean ok = SkillHelper.learnSkill(p, SoulCommanderMod.SOUL_COMMANDER.get());
                            ctx.getSource().sendSuccess(() -> Component.literal(
                                    "Soul Commander granted: " + ok + " (has=" + hasSoulCommander(p) + ")"), false);
                            return 1;
                        }))
                .then(Commands.literal("status").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    State s = state(p);
                    IExistence ex = existence(p);
                    ctx.getSource().sendSuccess(() -> Component.literal(
                            "phase=" + s.phase + " host=" + s.hostId + " body=" + s.bodyId
                                    + " copiedSkills=" + s.copiedSkills.size() + " convertAmount=" + (long) selectedConvertAmount(s)
                                    + " angelic=" + isAngelic(p)
                                    + (ex != null ? " EP=" + (long) ex.getEP() + " aura=" + (long) ex.getAura()
                                    + " magicules=" + (long) ex.getMagicule() : "")), false);
                    return 1;
                }))
                .then(Commands.literal("detach").executes(ctx -> {
                    ServerPlayer p = ctx.getSource().getPlayerOrException();
                    forceDetach(p, true);
                    ctx.getSource().sendSuccess(() -> Component.literal("Detached."), false);
                    return 1;
                })));
    }

    public static void registerEvents() {
        var bus = NeoForge.EVENT_BUS;
        bus.addListener(SoulManager::onServerTick);
        bus.addListener(SoulManager::onLivingDamagePost);
        bus.addListener(SoulManager::onAttackEntity);
        bus.addListener(SoulManager::onChangeTarget);
        bus.addListener(SoulManager::onLivingDeath);
        bus.addListener(SoulManager::onRespawn);
        bus.addListener(SoulManager::onLogout);
        bus.addListener(SoulManager::onChangedDimension);
        bus.addListener(SoulManager::onLogin);
        bus.addListener(SoulManager::onServerStopping);
        bus.addListener(SoulManager::onRegisterCommands);
        // No ACTIVATE_SKILL hook: aura never auto-converts to cover skill
        // costs. Conversion is only the Convert mode (see convert()).
    }
}
