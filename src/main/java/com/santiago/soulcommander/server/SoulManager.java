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
import io.github.manasmods.manascore.race.api.RaceAPI;
import io.github.manasmods.tensura.ability.SkillHelper;
import io.github.manasmods.tensura.data.TensuraRaceTags;
import io.github.manasmods.tensura.ability.SkillUtils;
import io.github.manasmods.tensura.ability.skill.Skill;
import io.github.manasmods.tensura.ability.skill.resist.ResistSkill;
import io.github.manasmods.tensura.ability.subclass.ICloning;
import io.github.manasmods.tensura.damage.TensuraDamageTypes;
import io.github.manasmods.tensura.entity.human.CloneEntity;
import io.github.manasmods.tensura.registry.attribute.TensuraAttributes;
import io.github.manasmods.tensura.registry.effect.TensuraMobEffects;
import io.github.manasmods.tensura.util.EnergyHelper;
import io.github.manasmods.tensura.registry.skill.ResistanceSkills;
import io.github.manasmods.tensura.storage.Alignment;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.storage.ep.IExistence;
import net.minecraft.commands.Commands;
import net.minecraft.core.Holder;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.protocol.game.ClientboundUpdateAttributesPacket;
import net.minecraft.resources.ResourceKey;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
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
 * Soul Commander engine v0.3.9 (Mas Tensura 1.6.9), implemented from scratch against Tensura /
 * ManasCore API signatures only (All Rights Reserved; no code/assets copied).
 *
 * Santiago's real-client test corrections (2026-12-28, superseding v0.3.0):
 * Rewrite never returns the soul to a clone body: the wielder stays inside
 * the host under the SLEEP effect. Possess leaves NO body behind: the wielder's own
 * form is hidden (invisible, intangible, invulnerable, model and hand not
 * rendered client-side) and the client camera entity is the host mob, so
 * the view is the mob's perspective with no free look; detach restores the
 * wielder's own form where the host is. Possess thresholds by EP band: at
 * or below 100% of the wielder's EP no health requirement; 100-125% EP
 * requires below 50% health; Spiritual Attack Resistance/Nullification
 * hardens proportionally (free to 40% EP, to 50% EP below 25% health).
 * Suggestion cycles passive -> neutral -> aggressive with a small action
 * bar text each time; neutral is a real third state (normal AI, no
 * implanted target clearing or retargeting). Earlier design kept:
 * no_possession ignored completely, host AI keeps acting undetectable,
 * Rewrite SLEEP effect gates Takeover (not Sleep Mode), Takeover inherits ALL stats/skills
 * uncapped and loses them on death/detach except Purifying Touch grants,
 * holy repeat only after wings/horns/halo, conversion only via Convert.
 *
 * v0.3.4 Takeover body fix (Santiago client test of joint 1.6.2:
 * "takeover now recognizes but simply expels me, doesn't give me an
 * actual body nor gives me the stats of said creature"): the old entry
 * hid the host, showed the player and restored the player camera, which
 * read as expulsion, and stats were transient modifiers with no explicit
 * sync. Possession in Tensura: Reincarnated (API signatures / method
 * refs / lang only, nothing copied) consumes the target body and copies
 * it onto the player: copyStatsAndSkills, permanent attribute modifiers
 * (AttributeHelper.addPermanentAttribute), temporary skills with mastery,
 * max aura/magicule/base EP via EnergyHelper, race attribute modifiers,
 * equipment/effects, health set from the body, spiritual form cleared.
 * Takeover now mirrors that shape without consuming the host: host stays
 * VISIBLE as the body (NoAi, invulnerable shell, damage forwarded to the
 * driver), player stays hidden/intangible-looking with host camera and
 * FREE look, player movement drives the host body each tick, ALL stats
 * uncapped as permanent modifiers explicitly synced to clients, body
 * EP/aura/magicule/SHP maxima+pools inherited and restored on exit,
 * copied skills keep host mastery. Deliberate differences from
 * Possession: no caps, host not consumed (step back/detach returns it),
 * inventory/equipment not swapped, race not changed.
 *
 * v0.3.7 Takeover consume fix (Santiago client test 1.6.4: still
 * expels; clarified design: physical body, all stats/skills, eliminate
 * original mob; only condition is the SLEEP effect, regardless of
 * target): the v0.3.4 visible-host-shell approach is replaced by
 * Possession's actual shape. On Takeover the host's stats/pools/
 * skills/mastery/effects/equipment/health are copied onto the player
 * and the original mob is discarded with no drops. The player is the
 * visible physical body (own camera, free look, normal collision);
 * no morph API exists in Tensura, so the player model carries the
 * consumed body. Exit/death/detach restores the wielder's own
 * stats/skills/pools/equipment in place; there is no host to return.
 * Takeover gate remains ONLY possession + active SLEEP effect: no
 * EP/health/alignment/no_possession/boss/spiritual restrictions.
 *
 * v0.3.8 player targets (Santiago, 2026-12-28: "possess, purifying
 * touch and such don't work on players"): players are valid targets.
 * Possess uses the same EP bands, hides the wielder, camera is the host
 * player, no body behind, undetectable; Rewrite sleep effect stays
 * inside; Takeover's only condition remains the SLEEP effect regardless
 * of target and consumes the body: stats/skills/pools/equipment/effects
 * copied to the wielder, then the original player is eliminated by
 * death/respawn (never discard(), which would corrupt a connection):
 * inventory/XP cleared first so nothing drops or duplicates, copied
 * skills forgotten so they respawn without the consumed body, pools
 * drained. Suggestion on a player: passive blocks their attacks,
 * neutral is normal control, aggressive is a refreshed strength/speed
 * fighting compulsion (no AI exists to retarget; inputs are not
 * forced). Purifying Touch on a player only if Majin/Chaos current or
 * original alignment; connecting physical hit, blocked feedback, grants
 * ALL skills, ULTIMATE skills are stolen (removed from target, wielder
 * gains at target mastery), aura + angelic >40,000 body EP, target
 * player eliminated by death/respawn with no drop duplication.
 * Non-Majin/Chaos players get not-Majin feedback, touch kept.
 *
 * v0.3.9 Takeover no-limits fix (Izan playtest 2026-12-31: Possess
 * and Revive fine; Takeover "expels me directly, doesn't possess like
 * Tensura default"; design: no limits, possess anything once it is in
 * sleep, inherit stats/skills, lose them when the body is lost):
 * Takeover no longer requires prior Possess. Target is the possessed
 * host while possessing, otherwise the living creature/player aimed
 * at; the ONLY condition is that it is sleeping (active SLEEP effect
 * from Rewrite/Sleep Mist/etc. OR Tensura Sleep Mode sleepModeTime>0).
 * No EP/health/alignment/no_possession/boss/clone/spiritual limits.
 * Entry is failure-atomic: if copying the body throws, everything
 * borrowed is rolled back and the wielder stays where they were
 * (still possessing the sleeping host, or standing in front of the
 * target) instead of being expelled with the body half-consumed.
 * While in Takeover the visible-body state (visible, physical,
 * vulnerable, own camera) is re-asserted every second like Possess
 * re-asserts its hidden state, so framework side effects cannot
 * strand the wielder looking expelled. Exit/death/detach still
 * restores the wielder's own stats/skills/pools/equipment: losing
 * the body loses everything inherited from it.
 *
 * Safety contract: possession/takeover always exit cleanly (detach restores
 * camera/visibility/physics/host AI/stats/copied skills) on mode
 * re-activation, /soulcommander detach, host death/despawn, wielder
 * death/respawn, disconnect, dimension change, server stop, and any
 * exception in tick handling. No left-behind body exists to strand anyone.
 */
public final class SoulManager {
    private SoulManager() {}

    static final class State {
        SoulLogic.Phase phase = SoulLogic.Phase.NONE;
        UUID hostId;
        Vec3 origin;
        ResourceKey<Level> originDim;
        // v0.3.7: original mob is eliminated on Takeover; nothing to restore.
        boolean equipmentSaved;
        boolean origSpiritualForm;
        final List<ItemStack> origEquipment = new ArrayList<>();
        final List<Holder<MobEffect>> copiedEffects = new ArrayList<>();
        long purifyingCooldownUntil;
        double convertAmount = -1; // selected Convert amount; -1 = config default
        // Wielder pools saved on Takeover entry, restored on every exit.
        int hostMissingTicks;
        boolean poolsSaved;
        double origBaseMaxEp, origMaxAura, origMaxMagicule;
        double origEp, origAura, origMagicule, origSpiritualHealth;
        final List<ManasSkill> copiedSkills = new ArrayList<>();
    }

    private static final Map<UUID, State> STATES = new ConcurrentHashMap<>();
    /** Creature UUID -> implanted suggestion; absent = neutral (normal AI). */
    private static final Map<UUID, SoulLogic.Suggestion> SUGGESTIONS = new ConcurrentHashMap<>();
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
            Attributes.LUCK, ManasCoreAttributes.SWIM_SPEED_MULTIPLIER,
            // Tensura body stats (MAX_AURA/MAX_MAGICULE go through
            // EnergyHelper maxima instead, like Possession).
            TensuraAttributes.MAX_SPIRITUAL_HEALTH,
            TensuraAttributes.SPIRITUAL_HEALTH_REGENERATION,
            TensuraAttributes.AURA_REGENERATION_MULTIPLIER, TensuraAttributes.AURA_GAIN,
            TensuraAttributes.MAGICULE_REGENERATION_MULTIPLIER, TensuraAttributes.MAGICULE_GAIN,
            TensuraAttributes.ABILITY_MASTERY_GAIN, TensuraAttributes.ABILITY_LEARNING_GAIN,
            TensuraAttributes.PRESENCE_CONCEALMENT, TensuraAttributes.PRESENCE_SENSE,
            TensuraAttributes.PRESENCE_SENSE_RADIUS, TensuraAttributes.HEAT_SENSE_RADIUS,
            TensuraAttributes.ANALYSIS_LEVEL, TensuraAttributes.ANALYSIS_DISTANCE,
            TensuraAttributes.VIEW_ZOOM, TensuraAttributes.DARK_VISION,
            TensuraAttributes.DODGE_STRENGTH, TensuraAttributes.DODGE_INVULNERABILITY,
            TensuraAttributes.AUTO_MELEE_DODGE_CHANCE,
            TensuraAttributes.AUTO_PROJECTILE_DODGE_CHANCE, TensuraAttributes.DODGE_NEGATE_CHANCE,
            TensuraAttributes.CHANT_SPEED, TensuraAttributes.MAGIC_COST_MULTIPLIER,
            TensuraAttributes.MULTILAYER_BARRIER, TensuraAttributes.WARP_SHOT,
            TensuraAttributes.HEIGHT_MULTIPLIER, TensuraAttributes.WIDTH_MULTIPLIER,
            TensuraAttributes.WATER_CAPACITY, TensuraAttributes.LAVA_CAPACITY,
            TensuraAttributes.LAW_DEGRADATION, TensuraAttributes.RESISTANCE_DEGRADATION,
            TensuraAttributes.PHYSICAL_RESIST_DEGRADATION, TensuraAttributes.PHYSICAL_BARRIER,
            TensuraAttributes.MAGIC_INTERFERENCE, TensuraAttributes.MAGIC_RESISTANCE,
            TensuraAttributes.MAGIC_BARRIER, TensuraAttributes.EARTH_BOOST,
            TensuraAttributes.EARTH_RESISTANCE, TensuraAttributes.EARTH_RESIST_DEGRADATION,
            TensuraAttributes.DARKNESS_BOOST, TensuraAttributes.DARKNESS_RESISTANCE,
            TensuraAttributes.DARKNESS_RESIST_DEGRADATION, TensuraAttributes.FLAME_BOOST,
            TensuraAttributes.FLAME_RESISTANCE, TensuraAttributes.FLAME_RESIST_DEGRADATION,
            TensuraAttributes.LIGHT_BOOST, TensuraAttributes.LIGHT_RESISTANCE,
            TensuraAttributes.LIGHT_RESIST_DEGRADATION, TensuraAttributes.SPACE_BOOST,
            TensuraAttributes.SPACE_RESISTANCE, TensuraAttributes.SPACE_RESIST_DEGRADATION,
            TensuraAttributes.WATER_BOOST, TensuraAttributes.WATER_RESISTANCE,
            TensuraAttributes.WATER_RESIST_DEGRADATION, TensuraAttributes.WIND_BOOST,
            TensuraAttributes.WIND_RESISTANCE, TensuraAttributes.WIND_RESIST_DEGRADATION,
            TensuraAttributes.GRAVITY_BOOST, TensuraAttributes.GRAVITY_RESIST_DEGRADATION,
            TensuraAttributes.LIGHTNING_BOOST, TensuraAttributes.LIGHTNING_RESIST_DEGRADATION,
            TensuraAttributes.ILLUSION_BOOST, TensuraAttributes.SOUND_BOOST);

    private static ResourceLocation takeoverModifierId(Holder<Attribute> attribute) {
        return ResourceLocation.fromNamespaceAndPath(SoulCommanderMod.MODID,
                "takeover/" + attribute.unwrapKey()
                        .map(key -> key.location().getPath()).orElse("stat"));
    }

    public static boolean hasSoulCommander(LivingEntity entity) {
        return SoulCommanderMod.SOUL_COMMANDER.get() != null
                && SkillUtils.hasSkill(entity, SoulCommanderMod.SOUL_COMMANDER.get());
    }

    public static boolean isAngelic(LivingEntity entity) {
        return entity.getPersistentData().getBoolean("soul_commander_angelic");
    }

    /**
     * Grant wings/horns/halo + holy passive permanently and sync the
     * model change to every client. Returns true if newly granted.
     */
    public static boolean grantAngelicForm(LivingEntity entity) {
        boolean already = isAngelic(entity);
        entity.getPersistentData().putBoolean("soul_commander_angelic", true);
        if (entity instanceof ServerPlayer player) syncWings(player);
        return !already;
    }

    /**
     * EP that counts for purification rewards, captured BEFORE the Majin
     * is discarded: the greatest of current, max and base-max EP.
     * Santiago absorbed Rimuru without gaining wings/halo/horns: current
     * EP alone can sit far below the body's real EP after a boss fight
     * spends energy, so the 40,000 threshold must judge the body's EP,
     * not whatever current EP remained at the killing touch.
     */
    public static double purificationEp(LivingEntity majin) {
        IExistence ex = existence(majin);
        double ep = ex != null ? ex.getEP() : 0;
        try {
            ep = Math.max(ep, EnergyHelper.getMaxEP(majin));
            ep = Math.max(ep, EnergyHelper.getBaseMaxEP(majin));
        } catch (Throwable ignored) {}
        return ep;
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

    /** Mas Tensura adaptation: true only when an effect happened, so the
     *  common cost gate can refund magicules on no-effect presses. */
    public static boolean onSkillPressed(ServerPlayer player, int mode) {
        try {
            return switch (mode) {
                case SoulCommanderSkill.MODE_POSSESS -> togglePossess(player);
                case SoulCommanderSkill.MODE_REWRITE -> rewrite(player);
                case SoulCommanderSkill.MODE_TAKEOVER -> toggleTakeover(player);
                case SoulCommanderSkill.MODE_SUGGESTION -> suggestion(player);
                case SoulCommanderSkill.MODE_PURIFYING_TOUCH -> purifyingTouch(player);
                case SoulCommanderSkill.MODE_CONVERT -> convert(player);
                case SoulCommanderSkill.MODE_MAGNET -> toggleMagnet(player);
                default -> {
                    msg(player, "tensura_soul_commander.message.unknown_mode", mode);
                    yield false;
                }
            };
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Soul Commander mode {} failed for {}", mode, player.getName().getString(), t);
            // Rewrite must never expel (Santiago, 1.6.2): a failure while
            // rewriting re-asserts possession instead of detaching.
            State s = state(player);
            if (mode == SoulCommanderSkill.MODE_REWRITE
                    && s.phase == SoulLogic.Phase.POSSESS) {
                LivingEntity host = host(player);
                if (host != null) {
                    player.setInvisible(true);
                    player.noPhysics = true;
                    player.setInvulnerable(true);
                    player.teleportTo(host.getX(), host.getY(), host.getZ());
                    syncPossessCamera(player, host, true);
                    return false;
                }
            }
            forceDetach(player, true);
            return false;
        }
    }

    private static LivingEntity targetedLiving(ServerPlayer player, double range) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 end = eye.add(look.scale(range));
        AABB box = player.getBoundingBox().expandTowards(look.scale(range)).inflate(1.0);
        LivingEntity best = null;
        double bestDist = Double.MAX_VALUE;
        for (Entity e : player.level().getEntities(player, box,
                e -> e instanceof LivingEntity le && le.isAlive())) {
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

    /**
     * Tell the client to use the host as camera entity (or restore own).
     * lockRotation=true for coexistence Possess; Takeover restores the
     * player's own camera (the mob is eliminated, player is the body).
     */
    private static void syncPossessCamera(ServerPlayer player, LivingEntity host,
                                          boolean lockRotation) {
        PacketDistributor.sendToPlayer(player, new SoulPayloads.PossessCamera(
                host != null ? host.getId() : -1, host != null, lockRotation));
    }

    private static boolean togglePossess(ServerPlayer player) {
        State s = state(player);
        if (s.phase != SoulLogic.Phase.NONE) {
            detach(player, true);
            return true;
        }
        LivingEntity target = targetedLiving(player, SoulConfig.POSSESS_RANGE.get());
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
        // EP-band thresholds (Santiago real-client test, 2026-12-28):
        // at/below 100% of wielder EP no health requirement; 100-125% EP
        // requires below 50% health; spiritual protection hardens both
        // bands proportionally (40% free / 50% below 25% health).
        boolean spiritualProtected = hasSpiritualProtection(target);
        IExistence targetEx = existence(target);
        IExistence selfEx = existence(player);
        double targetEp = targetEx != null ? targetEx.getEP() : 0;
        double wielderEp = selfEx != null ? selfEx.getEP() : 0;
        if (!SoulLogic.canPossess(target.getHealth(), target.getMaxHealth(),
                targetEp, wielderEp, spiritualProtected)) {
            msg(player, "tensura_soul_commander.message.possess_thresholds",
                    spiritualProtected ? "50" : "100",
                    spiritualProtected ? "62.5" : "125",
                    spiritualProtected ? "25" : "50");
            return false;
        }
        // No body is left behind (Santiago, 2026-12-28): the soul attaches
        // inside the host without making the body its own, the wielder's
        // own form is hidden, and the client camera becomes the host mob.
        s.origin = player.position();
        s.originDim = player.level().dimension();
        s.phase = SoulLogic.Phase.POSSESS;
        s.hostId = target.getUUID();
        player.setInvisible(true);
        player.noPhysics = true;
        player.setInvulnerable(true);
        player.teleportTo(target.getX(), target.getY(), target.getZ());
        syncPossessCamera(player, target, true);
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
        int ticks = SoulLogic.rewriteSleepTicks(SoulConfig.REWRITE_SLEEP_SECONDS.get());
        // Santiago clarification (2026-12-28): Takeover needs the host
        // sleeping under the SLEEP effect, NOT Tensura Sleep Mode.
        // Rewrite gives that effect; sleepModeTime is never touched.
        applyRewriteSleepEffect(host, ticks);
        if (host instanceof Mob mob) mob.setTarget(null);
        // Rewrite must NOT expel/return the soul anywhere (Santiago:
        // "upon using rewrite you do not get expelled of the body").
        // Stay possessing: phase, hidden form, host anchor and mob
        // camera all re-asserted here.
        s.phase = SoulLogic.phaseAfterRewrite(s.phase);
        player.setInvisible(true);
        player.noPhysics = true;
        player.setInvulnerable(true);
        player.teleportTo(host.getX(), host.getY(), host.getZ());
        syncPossessCamera(player, host, true);
        msg(player, "tensura_soul_commander.message.rewritten");
            return true;
    }

    /**
     * Give/refresh the host's SLEEP effect for the given ticks. This is
     * the whole Rewrite sleep state: Tensura Sleep Mode (sleepModeTime)
     * is deliberately not set. Public so GameTests and the Mas Tensura
     * port exercise the same entry point.
     */
    public static void applyRewriteSleepEffect(LivingEntity host, int ticks) {
        if (host == null || ticks <= 0) return;
        var current = host.getEffect(TensuraMobEffects.SLEEP);
        if (current == null || current.getDuration() < ticks) {
            host.addEffect(new MobEffectInstance(
                    TensuraMobEffects.SLEEP, ticks, 0, false, true));
        }
    }

    /** Host has the active SLEEP effect (Rewrite / Sleep Mist / ...). */
    public static boolean hostHasSleepEffect(LivingEntity host) {
        return host != null && host.hasEffect(TensuraMobEffects.SLEEP);
    }

    /**
     * Target is sleeping for Takeover (1.6.9, no limits): active SLEEP
     * effect OR Tensura Sleep Mode (sleepModeTime > 0). Either one is
     * enough, whatever put the target to sleep.
     */
    public static boolean targetIsSleeping(LivingEntity target) {
        if (target == null) return false;
        if (hostHasSleepEffect(target)) return true;
        IExistence ex = existence(target);
        return ex != null && ex.getSleepModeTime() > 0;
    }

    /** Consume the sleep state once Takeover starts driving the body. */
    private static void clearRewriteSleepEffect(LivingEntity host) {
        if (host == null) return;
        host.removeEffect(TensuraMobEffects.SLEEP);
        IExistence ex = existence(host);
        if (ex != null && ex.getSleepModeTime() > 0) {
            ex.setSleepModeTime(0);
            ex.markDirty();
        }
    }

    private static boolean toggleTakeover(ServerPlayer player) {
        State s = state(player);
        if (s.phase == SoulLogic.Phase.TAKEOVER) {
            // Original mob was eliminated on entry: exiting simply
            // restores the wielder's own stats/skills/pools/equipment
            // at the current position. No host to step back into.
            exitTakeover(player, s);
            msg(player, "tensura_soul_commander.message.takeover_end");
            return true;
        }
        // 1.6.9 no limits (Izan, 2026-12-31): Takeover works directly
        // on any sleeping target, no prior Possess required. While
        // possessing, the host is the target; otherwise aim at it.
        // Sleeping (SLEEP effect or Sleep Mode) is the ONLY condition:
        // no EP/health/alignment/no_possession/boss/clone limits.
        LivingEntity host = s.phase == SoulLogic.Phase.POSSESS
                ? host(player)
                : targetedLiving(player, SoulConfig.POSSESS_RANGE.get());
        if (host == null) {
            msg(player, "tensura_soul_commander.message.no_target");
            return false;
        }
        if (!SoulLogic.canTakeover(s.phase, targetIsSleeping(host))) {
            msg(player, "tensura_soul_commander.message.takeover_needs_sleep");
            return false;
        }
        // EP condition (Izan, 2026-12-31 23:40): besides sleeping
        // (Rewrite), the creature's total EP must be below 50% of
        // the wielder's total EP, or Takeover is blocked.
        double targetTotalEp = EnergyHelper.getMaxEP(host);
        double wielderTotalEp = EnergyHelper.getMaxEP(player);
        if (!SoulLogic.takeoverEpAllowed(targetTotalEp, wielderTotalEp)) {
            msg(player, "tensura_soul_commander.message.takeover_ep_too_high",
                    (long) targetTotalEp, (long) wielderTotalEp);
            return false;
        }
        // Like Tensura Possession, the body is consumed and copied onto
        // the player: ALL stats/skills/pools/effects/equipment, no caps;
        // losing the body (exit/death/detach) loses all of it again.
        // Capture the wielder's own pools/equipment first for exit
        // restoration and for rollback if entry fails halfway.
        SoulLogic.Phase previousPhase = s.phase;
        saveTakeoverPools(player, s);
        saveEquipment(player, s);
        IExistence self = existence(player);
        s.origSpiritualForm = self != null && self.isSpiritualForm();
        Vec3 pos = host.position();
        float yRot = host.getYRot(), headRot = host.getYHeadRot(), xRot = host.getXRot();
        try {
            consumeTakeoverBody(player, host, s.copiedSkills, s.copiedEffects);
        } catch (Throwable failure) {
            // Failure-atomic entry: never expel the wielder with the
            // body half-consumed. Roll back everything borrowed and
            // stay exactly as before (possessing the sleeping host,
            // or standing in front of the target).
            SoulCommanderMod.LOGGER.error(
                    "Takeover entry failed for {}; rolled back",
                    player.getName().getString(), failure);
            try { removeTakeoverStats(player); } catch (Throwable ignored) {}
            try { removeCopiedSkills(player, s); } catch (Throwable ignored) {}
            for (Holder<MobEffect> effect : s.copiedEffects) {
                player.removeEffect(effect);
            }
            s.copiedEffects.clear();
            restoreTakeoverPools(player, s);
            restoreEquipment(player, s);
            s.phase = previousPhase;
            if (previousPhase == SoulLogic.Phase.POSSESS && host.isAlive()) {
                s.hostId = host.getUUID();
                player.setInvisible(true);
                player.noPhysics = true;
                player.setInvulnerable(true);
                player.teleportTo(host.getX(), host.getY(), host.getZ());
                syncPossessCamera(player, host, true);
            } else {
                s.hostId = null;
                player.setInvisible(false);
                player.noPhysics = false;
                player.setInvulnerable(false);
                syncPossessCamera(player, null, true);
            }
            msg(player, "tensura_soul_commander.message.takeover_failed");
            return false;
        }
        s.phase = SoulLogic.Phase.TAKEOVER;
        s.hostId = null; // mob eliminated in consume; no host remains
        // The player IS the physical body now: visible, own camera with
        // free look, normal physics/collision. No host camera, no
        // invisibility, nothing left to expel the wielder from.
        player.setInvisible(false);
        player.noPhysics = false;
        player.setInvulnerable(false);
        player.teleportTo(pos.x, pos.y, pos.z);
        player.setYRot(yRot);
        player.setYHeadRot(headRot);
        player.setXRot(xRot);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        syncPossessCamera(player, null, true); // own camera again
        msg(player, "tensura_soul_commander.message.takeover");
        return true;
    }

    /**
     * Consume the host body onto the driver, Possession-style: ALL
     * stats uncapped (permanent synced modifiers, body health), energy
     * pools, ALL skills at body mastery, active effects (except the
     * Rewrite SLEEP), and equipment are copied; spiritual form is
     * cleared; then the original mob is eliminated with no drops.
     * Copied skills/effects are recorded in the out-lists so exit can
     * remove exactly what was borrowed. Returns stats applied.
     * Public so GameTests exercise the same entry point on mobs.
     * No mob-model morph API exists in Tensura: Reincarnated (checked
     * class list: Possession/PossessionMagic/ICloning, no morph), so
     * the visible physical body is the player model carrying the
     * consumed body's stats/skills/pools/equipment.
     */
    public static int consumeTakeoverBody(LivingEntity driver, LivingEntity host,
                                          List<ManasSkill> copiedSkillsOut,
                                          List<Holder<MobEffect>> copiedEffectsOut) {
        try {
            clearRewriteSleepEffect(host);
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Takeover: could not clear sleep state", t);
        }
        // Capture every host skill id before copying: a consumed player
        // body must respawn without them (no duplication while the
        // wielder carries the body), even skills the wielder already had.
        List<ManasSkill> hostSkills = new ArrayList<>();
        try {
            for (ManasSkillInstance instance
                    : SkillAPI.getSkillsFrom(host).getLearnedSkills()) {
                hostSkills.add(instance.getSkill());
            }
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Could not list host skills for takeover", t);
        }
        // 1.6.10 (Izan, 2026-12-31): sleeping IS the requirement and
        // the gate already passed; a failure in one copy step must not
        // abort the whole Takeover and report back as if sleeping
        // were the problem. Each step is guarded and logged; whatever
        // could be inherited is inherited and the body is consumed.
        int applied = 0;
        try {
            applied = applyTakeoverStats(driver, host);
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Takeover: could not inherit stats", t);
        }
        try {
            applyBodyPools(driver, host);
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Takeover: could not inherit pools", t);
        }
        try {
            copyBodySkills(driver, host, copiedSkillsOut);
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Takeover: could not inherit skills", t);
        }
        try {
            for (MobEffectInstance effect : new ArrayList<>(host.getActiveEffects())) {
                if (effect.is(TensuraMobEffects.SLEEP)) continue;
                if (driver.hasEffect(effect.getEffect())) continue;
                driver.addEffect(new MobEffectInstance(effect));
                copiedEffectsOut.add(effect.getEffect());
            }
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Takeover: could not inherit effects", t);
        }
        try {
            for (EquipmentSlot slot : EquipmentSlot.values()) {
                ItemStack stack = host.getItemBySlot(slot);
                if (!stack.isEmpty()) driver.setItemSlot(slot, stack.copy());
            }
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Takeover: could not inherit equipment", t);
        }
        try {
            IExistence self = existence(driver);
            if (self != null) {
                self.setSpiritualForm(false);
                self.markDirty();
            }
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Takeover: could not clear spiritual form", t);
        }
        SUGGESTIONS.remove(host.getUUID());
        if (host instanceof ServerPlayer hostPlayer) {
            // Eliminate the original player body by death/respawn.
            // discard() on a connected player would corrupt the session.
            eliminatePlayerBody(hostPlayer, hostSkills);
        } else {
            host.discard(); // eliminated: no drops, no corpse, no shell
        }
        return applied;
    }

    /**
     * Eliminate a player body (Takeover consume / Purifying Touch):
     * detach any soul state of theirs first (restoring their own
     * takeover/possess state so nothing is stranded), forget the given
     * skills, clear inventory and XP so death drops nothing and copied
     * equipment cannot duplicate, drain energy pools, then kill so they
     * respawn. Never discard() a ServerPlayer.
     */
    private static void eliminatePlayerBody(ServerPlayer target,
                                            List<ManasSkill> forgetSkills) {
        forceDetach(target, false);
        for (ManasSkill skill : forgetSkills) {
            try {
                SkillAPI.getSkillsFrom(target).getSkill(skill)
                        .ifPresent(instance -> SkillAPI.getSkillsFrom(target)
                                .forgetSkill(instance));
            } catch (Throwable t) {
                SoulCommanderMod.LOGGER.error(
                        "Could not forget eliminated-body skill {}",
                        skill.getRegistryName(), t);
            }
        }
        target.getInventory().clearContent();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            target.setItemSlot(slot, ItemStack.EMPTY);
        }
        target.experienceLevel = 0;
        target.totalExperience = 0;
        target.experienceProgress = 0;
        IExistence ex = existence(target);
        if (ex != null) {
            ex.setEP(0);
            ex.setAura(0);
            ex.setMagicule(0);
            ex.setSpiritualHealth(0);
            ex.markDirty();
        }
        SUGGESTIONS.remove(target.getUUID());
        target.kill();
        if (target.isAlive()) {
            target.setHealth(0.0f);
            target.die(target.damageSources().genericKill());
        }
    }

    /** Exit Takeover: restore wielder's own everything, stay in place. */
    private static void exitTakeover(ServerPlayer player, State s) {
        removeTakeoverStats(player);
        removeCopiedSkills(player, s);
        for (Holder<MobEffect> effect : s.copiedEffects) player.removeEffect(effect);
        s.copiedEffects.clear();
        restoreTakeoverPools(player, s);
        restoreEquipment(player, s);
        IExistence self = existence(player);
        if (self != null) {
            self.setSpiritualForm(s.origSpiritualForm);
            self.markDirty();
        }
        s.phase = SoulLogic.Phase.NONE;
        s.hostId = null;
        player.setInvisible(false);
        player.noPhysics = false;
        player.setInvulnerable(false);
        syncPossessCamera(player, null, true);
    }

    private static void saveEquipment(ServerPlayer player, State s) {
        s.origEquipment.clear();
        for (EquipmentSlot slot : EquipmentSlot.values()) {
            s.origEquipment.add(player.getItemBySlot(slot).copy());
        }
        s.equipmentSaved = true;
    }

    private static void restoreEquipment(ServerPlayer player, State s) {
        if (!s.equipmentSaved) return;
        s.equipmentSaved = false;
        EquipmentSlot[] slots = EquipmentSlot.values();
        for (int i = 0; i < slots.length && i < s.origEquipment.size(); i++) {
            player.setItemSlot(slots[i], s.origEquipment.get(i).copy());
        }
        s.origEquipment.clear();
    }

    /**
     * Inherit ALL host body stats onto the driver with no caps (Santiago,
     * 2026-12-28; Possession's 1000 HP / 100 attack caps deliberately not
     * used). Movement speed and jump still use Tensura's mob->player
     * conversion so the body is drivable; every other attribute is the
     * host's raw value. Modifiers are PERMANENT (like Possession's
     * AttributeHelper.addPermanentAttribute) and explicitly synced to
     * clients, after Santiago's 1.6.2 test where transient unsynced-feeling
     * modifiers read as "doesn't give me the stats". Health becomes the
     * body's current health. Returns how many stats were applied.
     * Public so GameTests exercise the same entry point on mobs.
     */
    public static int applyTakeoverStats(LivingEntity driver, LivingEntity host) {
        int applied = 0;
        for (Holder<Attribute> attribute : TAKEOVER_ATTRIBUTES) {
            double target;
            if (attribute == Attributes.MOVEMENT_SPEED) {
                target = ICloning.getConvertedMovementSpeed(
                        attributeValue(host, attribute, 0.25), false);
            } else if (attribute == Attributes.JUMP_STRENGTH) {
                target = ICloning.getConvertedJumpStrength(
                        attributeValue(host, attribute, 0.42), false);
            } else if (attribute == Attributes.MAX_HEALTH) {
                target = SoulLogic.inheritedStat(host.getMaxHealth());
            } else {
                AttributeInstance hostInstance = host.getAttribute(attribute);
                if (hostInstance == null) continue;
                target = SoulLogic.inheritedStat(hostInstance.getValue());
            }
            if (setTakeoverStat(driver, attribute, target)) applied++;
        }
        driver.refreshDimensions();
        if (driver.isAlive()) {
            driver.setHealth((float) Math.max(1.0,
                    Math.min(host.getHealth(), driver.getMaxHealth())));
        }
        syncAttributes(driver);
        return applied;
    }

    /** Push attribute values to the driver and everyone tracking them. */
    private static void syncAttributes(LivingEntity driver) {
        if (!(driver instanceof ServerPlayer player)) return;
        List<AttributeInstance> instances = new ArrayList<>();
        for (Holder<Attribute> attribute : TAKEOVER_ATTRIBUTES) {
            AttributeInstance instance = player.getAttribute(attribute);
            if (instance != null) instances.add(instance);
        }
        if (!instances.isEmpty()) {
            var packet = new ClientboundUpdateAttributesPacket(player.getId(), instances);
            player.connection.send(packet);
            if (player.level() instanceof ServerLevel level) {
                level.getChunkSource().broadcast(player, packet);
            }
        }
    }

    /**
     * Inherit the body's energy pools like Possession (max aura/magicule/
     * base EP via EnergyHelper, current EP/aura/magicule/SHP from the
     * body); the wielder's own pools are saved and restored on exit, so
     * death/detach loses the body's pools with its stats/skills.
     */
    private static void saveTakeoverPools(ServerPlayer player, State s) {
        IExistence self = existence(player);
        if (self == null) return;
        try {
            s.origBaseMaxEp = EnergyHelper.getBaseMaxEP(player);
            s.origMaxAura = EnergyHelper.getMaxAura(player);
            s.origMaxMagicule = EnergyHelper.getMaxMagicule(player);
            s.origEp = self.getEP();
            s.origAura = self.getAura();
            s.origMagicule = self.getMagicule();
            s.origSpiritualHealth = self.getSpiritualHealth();
            s.poolsSaved = true;
        } catch (Throwable th) {
            SoulCommanderMod.LOGGER.error("Could not save takeover pools", th);
        }
    }

    /**
     * Copy ONLY the body's spiritual health (Izan playtest,
     * 2026-12-31): possessing/taking over gives the body's stats,
     * health, spiritual health and skills, but NEVER its EP. Aura
     * and magicule pools (and their maxima, from which EP derives)
     * stay the wielder's own, so the creature's EP is not inherited
     * in any form. The wielder's pools are still saved/restored on
     * exit so spiritual health returns to their own value.
     */
    private static void applyBodyPools(LivingEntity driver, LivingEntity host) {
        IExistence self = existence(driver);
        IExistence body = existence(host);
        if (self == null || body == null) return;
        try {
            self.setSpiritualHealth(body.getSpiritualHealth());
            self.markDirty();
        } catch (Throwable th) {
            SoulCommanderMod.LOGGER.error("Could not inherit takeover pools", th);
        }
    }

    /**
     * Add aura with the hard 100% cap (Izan, 2026-12-31): aura must
     * never pass max aura however much is absorbed, or insanity
     * kills the wielder. Excess is not gained.
     */
    private static void addAuraCapped(LivingEntity entity, IExistence ex, double gain) {
        if (ex == null || gain <= 0) return;
        ex.setAura(SoulLogic.cappedAura(ex.getAura(), gain,
                EnergyHelper.getMaxAura(entity)));
        ex.markDirty();
    }

    private static void restoreTakeoverPools(ServerPlayer player, State s) {
        if (!s.poolsSaved) return;
        s.poolsSaved = false;
        IExistence self = existence(player);
        if (self == null) return;
        try {
            EnergyHelper.setBaseMaxEP(player, s.origBaseMaxEp);
            EnergyHelper.setMaxAura(player, s.origMaxAura);
            EnergyHelper.setMaxMagicule(player, s.origMaxMagicule);
            self.setEP(s.origEp);
            self.setAura(s.origAura);
            self.setMagicule(s.origMagicule);
            self.setSpiritualHealth(s.origSpiritualHealth);
            self.markDirty();
        } catch (Throwable th) {
            SoulCommanderMod.LOGGER.error("Could not restore takeover pools", th);
        }
    }

    private static double attributeValue(LivingEntity entity, Holder<Attribute> attribute,
                                         double fallback) {
        AttributeInstance instance = entity.getAttribute(attribute);
        return instance != null ? instance.getValue() : fallback;
    }

    private static boolean setTakeoverStat(LivingEntity driver, Holder<Attribute> attribute,
                                           double targetValue) {
        AttributeInstance instance = driver.getAttribute(attribute);
        if (instance == null) return false;
        ResourceLocation id = takeoverModifierId(attribute);
        instance.removeModifier(id);
        double amount = targetValue - instance.getValue();
        if (Math.abs(amount) > 1.0e-9) {
            instance.addPermanentModifier(new AttributeModifier(
                    id, amount, AttributeModifier.Operation.ADD_VALUE));
        }
        return true;
    }

    /** Remove every takeover modifier; health fraction is preserved. */
    public static void removeTakeoverStats(LivingEntity driver) {
        double oldMax = driver.getMaxHealth();
        double health = driver.getHealth();
        for (Holder<Attribute> attribute : TAKEOVER_ATTRIBUTES) {
            AttributeInstance instance = driver.getAttribute(attribute);
            if (instance != null) instance.removeModifier(takeoverModifierId(attribute));
        }
        driver.refreshDimensions();
        if (driver.isAlive() && health > 0) {
            driver.setHealth((float) Math.max(1.0,
                    SoulLogic.mappedHealth(health, oldMax, driver.getMaxHealth())));
        }
        syncAttributes(driver);
    }

    /** v0.3.7: no host shell exists; the mob is eliminated on entry. */
    public static boolean isTakeoverBody(LivingEntity entity) {
        return false;
    }

    /**
     * Inherit ALL the host body's skills temporarily, treated as Possession
     * (Santiago, 2026-12-28): removed on every takeover exit including
     * death; only skills obtained through Purifying Touch (granted
     * permanently in purify(), never tracked here) are kept. Skips skills
     * the wielder already has, Soul Commander itself, and
     * Possession/Possession Magic (no nested possession).
     */
    private static void copyBodySkills(LivingEntity player, LivingEntity host, List<ManasSkill> copiedOut) {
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
            if (skill == SoulCommanderMod.SOUL_COMMANDER.get()) continue;
            ResourceLocation id = skill.getRegistryName();
            if (id != null && id.getNamespace().equals("tensura")
                    && (id.getPath().equals("possession")
                    || id.getPath().equals("possession_magic"))) continue;
            // Resistances only if the body really has them (Izan,
            // 2026-12-31): Tensura registers every resistance at
            // mastery 0 on every creature (salmon included); those
            // placeholders are not copied. Mastery > 0 = real.
            if (skill instanceof ResistSkill
                    && !SoulLogic.shouldCopyResistance(instance.getMastery())) continue;
            if (SkillUtils.hasSkill(player, skill)) continue;
            try {
                if (SkillHelper.learnSkill(player, skill)) {
                    copiedOut.add(skill);
                    // Body skills at the body's mastery, like Possession.
                    double mastery = instance.getMastery();
                    SkillAPI.getSkillsFrom(player).getSkill(skill)
                            .ifPresent(copy -> copy.setMastery(mastery));
                }
            } catch (Throwable t) {
                SoulCommanderMod.LOGGER.error("Could not copy host intrinsic skill {}", id, t);
            }
        }
    }

    private static void removeCopiedSkills(LivingEntity player, State s) {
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

    /**
     * Suggestion cycle passive -> neutral -> aggressive (Santiago,
     * 2026-12-28): neutral is a real third state, normal AI with no
     * implanted clearing/retargeting. A small action-bar text names the
     * new state every activation.
     */
    private static boolean suggestion(ServerPlayer player) {
        LivingEntity target = host(player);
        if (target == null) target = targetedLiving(player, SoulConfig.POSSESS_RANGE.get());
        if (target == null) {
            msg(player, "tensura_soul_commander.message.no_target");
            return false;
        }
        SoulLogic.Suggestion next = SoulLogic.nextSuggestion(SUGGESTIONS.get(target.getUUID()));
        if (next == SoulLogic.Suggestion.NEUTRAL) {
            SUGGESTIONS.remove(target.getUUID());
        } else {
            SUGGESTIONS.put(target.getUUID(), next);
        }
        if (next == SoulLogic.Suggestion.PASSIVE && target instanceof Mob mob) mob.setTarget(null);
        if (next == SoulLogic.Suggestion.AGGRESSIVE && target instanceof ServerPlayer) {
            applyAggressiveCompulsion(target);
        }
        msg(player, switch (next) {
            case PASSIVE -> "tensura_soul_commander.message.suggestion_passive";
            case NEUTRAL -> "tensura_soul_commander.message.suggestion_neutral";
            case AGGRESSIVE -> "tensura_soul_commander.message.suggestion_aggressive";
        });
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
     * key + mouse wheel changes the selected amount in scaling steps
     * (1,000s to 10,000, then 10,000s to 100,000, then 100,000s; client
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
            // Hard aura cap: never convert past 100% max aura, and
            // do not spend magicules that would overflow it.
            double room = Math.max(0, EnergyHelper.getMaxAura(player) - ex.getAura());
            amount = Math.min(amount, room * SoulConfig.AURA_TO_MAGICULE_RATE.get());
            if (amount <= 0) { msg(player, "tensura_soul_commander.message.no_magicules"); return false; }
            ex.setMagicule(ex.getMagicule() - amount);
            addAuraCapped(player, ex, amount / SoulConfig.AURA_TO_MAGICULE_RATE.get());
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
        if (s.phase == SoulLogic.Phase.TAKEOVER) {
            // Mob eliminated on entry: restore own everything in place.
            exitTakeover(player, s);
            s.origin = null;
            msg(player, "tensura_soul_commander.message.detached");
            return;
        }
        LivingEntity host = host(player);
        s.phase = SoulLogic.Phase.NONE;
        s.hostId = null;
        syncPossessCamera(player, null, true);
        player.setInvisible(false);
        player.noPhysics = false;
        player.setInvulnerable(false);
        // No clone body to return to: the wielder's own form reappears
        // where the host is (origin only as fallback if the host is gone).
        if (host != null && host.level() == player.level()) {
            player.teleportTo(host.getX(), host.getY(), host.getZ());
        } else if (returnToOrigin && s.origin != null
                && player.level().dimension().equals(s.originDim)) {
            player.teleportTo(s.origin.x, s.origin.y, s.origin.z);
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
            try { restoreTakeoverPools(player, s); } catch (Throwable ignored) {}
            try { restoreEquipment(player, s); } catch (Throwable ignored) {}
            try { syncPossessCamera(player, null, true); } catch (Throwable ignored) {}
            s.copiedEffects.clear();
            s.phase = SoulLogic.Phase.NONE;
            s.hostId = null;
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
        if (s.phase == SoulLogic.Phase.POSSESS) {
            LivingEntity host = host(player);
            if (host == null || host.level() != player.level()) {
                // Grace period: a transient lookup/dimension hiccup must
                // not read as expulsion (Santiago Rewrite report, 1.6.2).
                if (++s.hostMissingTicks > 20) {
                    forceDetach(player, true);
                }
                return;
            }
            s.hostMissingTicks = 0;
            // Periodic re-assert (1s): lost camera packet, cleared
            // invisibility or framework side effects self-heal instead
            // of leaving the wielder visibly expelled.
            if (tick % 20 == 0) {
                player.setInvisible(true);
                player.noPhysics = true;
                player.setInvulnerable(true);
                syncPossessCamera(player, host, true);
            }
            // Soul anchored inside host; camera follows host. Host AI acts.
            player.teleportTo(host.getX(), host.getY(), host.getZ());
            player.setYRot(host.getYRot());
            player.setYHeadRot(host.getYHeadRot());
            player.setXRot(host.getXRot());
            player.setDeltaMovement(Vec3.ZERO);
            player.fallDistance = 0;
        }
        // TAKEOVER: player is the physical body; normal movement,
        // collision and camera. No host entity exists to track.
        // Re-assert the visible-body state every second (1.6.9), like
        // Possess re-asserts its hidden state, so a lost camera packet
        // or framework side effect cannot leave the wielder looking
        // expelled from a body they still own.
        if (s.phase == SoulLogic.Phase.TAKEOVER && tick % 20 == 0) {
            player.setInvisible(false);
            player.noPhysics = false;
            player.setInvulnerable(false);
            syncPossessCamera(player, null, true);
        }
        if (tick % 20 == 0) {
            // Safety clamp (Izan, 2026-12-31): aura can never sit
            // above 100% of max aura, whatever raised it.
            IExistence self = existence(player);
            if (self != null) {
                double capped = SoulLogic.clampAuraToCap(self.getAura(),
                        EnergyHelper.getMaxAura(player));
                if (capped != self.getAura()) {
                    self.setAura(capped);
                    self.markDirty();
                }
            }
            spiritronMagnet(player, s);
        }
    }

    /** Spiritron magnet toggle (mode 7, Izan 2026-12-31): default ON
     *  as before; stored per player so it survives relog. The magnet
     *  is the death aura: it steals aura/magicules from weaker beings
     *  around, and beings drained dry die. It is NOT holy damage:
     *  holy only repeats attacks the wielder already landed. */
    public static boolean magnetEnabled(LivingEntity entity) {
        return !entity.getPersistentData().getBoolean("soul_commander_magnet_off");
    }

    private static boolean toggleMagnet(ServerPlayer player) {
        boolean nowOff = magnetEnabled(player);
        player.getPersistentData().putBoolean("soul_commander_magnet_off", nowOff);
        msg(player, nowOff
                ? "tensura_soul_commander.message.magnet_off"
                : "tensura_soul_commander.message.magnet_on");
        return true;
    }

    /** Magnet: only in control/incarnated/takeover states (takeover or angelic form). */
    private static void spiritronMagnet(ServerPlayer player, State s) {
        boolean active = magnetEnabled(player)
                && (s.phase == SoulLogic.Phase.TAKEOVER || isAngelic(player));
        if (!active) return;
        IExistence self = existence(player);
        if (self == null) return;
        // Aura already at the 100% cap: stealing more would only
        // overflow into insanity, so the magnet does nothing.
        if (self.getAura() >= EnergyHelper.getMaxAura(player)) return;
        int radius = SoulConfig.MAGNET_RADIUS.get();
        double drain = SoulConfig.MAGNET_DRAIN_PER_SECOND.get();
        if (drain <= 0) return;
        List<LivingEntity> nearby = new ArrayList<>(player.level().getEntitiesOfClass(
                LivingEntity.class, player.getBoundingBox().inflate(radius),
                e -> e != player && e.isAlive()
                        && !e.getUUID().equals(s.hostId)));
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
            // Hard 100% cap: spiritron stealing can never overflow
            // aura into insanity, however much is absorbed.
            addAuraCapped(player, self, gained);
        }
    }

    /** Aggressive suggestion on a player: fighting compulsion urge. */
    private static void applyAggressiveCompulsion(LivingEntity target) {
        target.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST, 30, 0, false, false));
        target.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED, 30, 0, false, false));
    }

    private static void tickSuggestions(ServerTickEvent.Post event) {
        SUGGESTIONS.entrySet().removeIf(entry -> {
            for (ServerLevel level : event.getServer().getAllLevels()) {
                Entity e = level.getEntity(entry.getKey());
                if (e instanceof Mob mob && mob.isAlive()) {
                    if (entry.getValue() == SoulLogic.Suggestion.PASSIVE) {
                        mob.setTarget(null);
                    } else if (entry.getValue() == SoulLogic.Suggestion.AGGRESSIVE
                            && (mob.getTarget() == null || !mob.getTarget().isAlive())) {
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
                if (e instanceof ServerPlayer suggested && suggested.isAlive()) {
                    // No player AI to retarget: passive is enforced in
                    // the attack/damage events, aggressive refreshes the
                    // fighting compulsion, neutral is not stored.
                    if (entry.getValue() == SoulLogic.Suggestion.AGGRESSIVE) {
                        applyAggressiveCompulsion(suggested);
                    }
                    return false;
                }
            }
            return true; // target gone/offline/dead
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
            // Purifying Touch: inevitable once a physical hit connects
            // (dealt > 0 after resistances/barriers/nullification;
            // barrier-ignoring skills help it connect). Named Demon
            // Lords (Milim, Luminous Valentine, Rimuru) are purifiable
            // by current/original Majin/Chaos alignment; Leon Cromwell
            // is allowlisted as Majin regardless of alignment. Feedback
            // distinguishes blocked (hit dealt 0: protection) from
            // not-Majin, and the touch is NOT consumed either way.
            if (player.hasEffect(SoulCommanderMod.PURIFYING_TOUCH)
                    && isPhysicalMelee(event.getSource())) {
                if (!isMajin(target)) {
                    IExistence tex = existence(target);
                    msg(player, "tensura_soul_commander.message.purify_not_majin",
                            tex != null ? tex.getAlignment().name() : "?",
                            tex != null && tex.getOriginalAlignment() != null
                                    ? tex.getOriginalAlignment().name() : "?");
                    return;
                }
                if (dealt <= 0) {
                    msg(player, "tensura_soul_commander.message.purify_blocked",
                            target.getDisplayName());
                    return;
                }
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

    /**
     * Purifying Touch target (Santiago, 2026-12-28): Chaos alignment also
     * counts as Majin. Root cause of the skeleton bug: Tensura assigns
     * Alignment.MAJIN (and originalAlignment MAJIN) to vanilla hostile/
     * undead mobs, verified in GameTest for minecraft:skeleton, so
     * alignment alone purifies vanilla mobs and grants their resistances.
     * Vanilla-namespace creatures are never purifiable; players are
     * purifiable only if Majin/Chaos by current/original alignment
     * (Santiago decision, 2026-12-28).
     */
    public static boolean isMajin(LivingEntity entity) {
        var typeId = net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                .getKey(entity.getType());
        IExistence ex = existence(entity);
        // Leon Cromwell allowlist (Santiago, 2026-12-28): counts as Majin
        // regardless of alignment, even if the addon entity carries no
        // Tensura existence. SoulLogic still excludes vanilla creatures
        // and non-Majin/Chaos players.
        return SoulLogic.isPurifiable(
                ex != null ? ex.getAlignment().name() : null,
                ex != null && ex.getOriginalAlignment() != null
                        ? ex.getOriginalAlignment().name() : null,
                typeId != null ? typeId.toString() : null,
                typeId != null ? typeId.getNamespace() : "",
                entity instanceof ServerPlayer,
                ex != null && ex.isSpiritualForm());
    }

    private static void purify(ServerPlayer player, LivingEntity majin) {
        if (!isMajin(majin)) return; // never purify/grant from non-Majin/Chaos
        double ep = purificationEp(majin); // before elimination, body EP
        // Absorb gate (Izan, 2026-12-31 23:42): only absorbs if the
        // creature is 25%+ weaker in EP (<=75% of wielder total EP).
        // Stronger than that: no absorption, massive spiritual damage.
        double wielderTotalEp = EnergyHelper.getMaxEP(player);
        if (!SoulLogic.purifyAbsorbs(EnergyHelper.getMaxEP(majin), wielderTotalEp)) {
            float dmg = (float) Math.max(100.0, majin.getMaxHealth() * 0.25);
            majin.hurt(majin.damageSources().source(
                    TensuraDamageTypes.SOUL_SCATTER, player), dmg);
            msg(player, "tensura_soul_commander.message.purify_too_strong",
                    (long) EnergyHelper.getMaxEP(majin), (long) wielderTotalEp, (long) dmg);
            return;
        }
        // Grant ALL skills; ULTIMATE skills are stolen (Santiago,
        // 2026-12-28): removed from the target, wielder gains them at
        // the target's mastery. A purified player respawns without the
        // stolen ultimate; non-ultimate skills are granted as copies.
        int[] transfer = transferPurifiedSkills(player, majin);
        int granted = transfer[0];
        int stolen = transfer[1];
        if (transfer.length > 2 && transfer[2] > 0) {
            msg(player, "tensura_soul_commander.message.purify_unique_needs_mastery",
                    transfer[2]);
        }
        // Absorb as raw holy power: aura scaled by EP.
        IExistence self = existence(player);
        double auraGain = SoulLogic.auraGainFromPurification(ep, SoulConfig.PURIFY_AURA_RATIO.get());
        if (self != null && auraGain > 0) {
            addAuraCapped(player, self, auraGain);
        }
        boolean angelic = SoulLogic.unlocksAngelicForm(ep, SoulConfig.ANGELIC_EP_THRESHOLD.get());
        if (angelic && grantAngelicForm(player)) {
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
        if (majin instanceof ServerPlayer majinPlayer) {
            // Eliminated by death/respawn, no drops/duplication; the
            // stolen ultimate was already forgotten above.
            eliminatePlayerBody(majinPlayer, List.of());
        } else {
            majin.discard();
        }
        msg(player, "tensura_soul_commander.message.purified",
                granted, stolen, (long) auraGain, (long) ep);
    }

    /**
     * Transfer every skill of a purified target to the wielder at the
     * target's mastery (never lowering mastery the wielder already
     * has). ULTIMATE skills are stolen: forgotten by the target after
     * the wielder gains them. Returns {granted, stolenUltimates}.
     * Public so GameTests exercise the same entry point on mobs
     * (mock players can crash ManasCore sync, so player elimination
     * itself is logic/documented, not GameTested).
     */
    public static int[] transferPurifiedSkills(LivingEntity wielder, LivingEntity target) {
        List<ManasSkillInstance> skills = new ArrayList<>();
        try {
            skills.addAll(SkillAPI.getSkillsFrom(target).getLearnedSkills());
        } catch (Throwable t) {
            SoulCommanderMod.LOGGER.error("Could not read purified target skills", t);
        }
        int granted = 0;
        int stolen = 0;
        int skippedUniques = 0;
        boolean mastered = false;
        try {
            mastered = SkillAPI.getSkillsFrom(wielder)
                    .getSkill(SoulCommanderMod.SOUL_COMMANDER.get())
                    .map(ManasSkillInstance::isMastered).orElse(false);
        } catch (Throwable ignored) {}
        for (ManasSkillInstance instance : skills) {
            ManasSkill skill = instance.getSkill();
            if (skill == SoulCommanderMod.SOUL_COMMANDER.get()) continue;
            // Unique only with Soul Commander mastered (Izan 23:41).
            String type = skill instanceof Skill ts ? ts.getType().name() : null;
            if (!SoulLogic.purifyCanGrantUnique(type, mastered)) {
                skippedUniques++;
                continue;
            }
            boolean ultimate = skill instanceof Skill tensuraSkill
                    && SoulLogic.purifyStealsSkill(tensuraSkill.getType().name());
            double mastery = instance.getMastery();
            try {
                boolean already = SkillUtils.hasSkill(wielder, skill);
                if (!already && SkillHelper.learnSkill(wielder, skill)) granted++;
                SkillAPI.getSkillsFrom(wielder).getSkill(skill).ifPresent(copy -> {
                    if (copy.getMastery() < mastery) copy.setMastery(mastery);
                });
                if (ultimate) {
                    SkillAPI.getSkillsFrom(target).getSkill(skill)
                            .ifPresent(owned -> SkillAPI.getSkillsFrom(target)
                                    .forgetSkill(owned));
                    stolen++;
                }
            } catch (Throwable t) {
                SoulCommanderMod.LOGGER.error("Could not transfer purified skill {}",
                        instance.getSkillId(), t);
            }
        }
        return new int[]{granted, stolen, skippedUniques};
    }

    /** Race already grants innate creative flight (daemon line etc.). */
    public static boolean raceHasCreativeFlight(LivingEntity entity) {
        try {
            return RaceAPI.getRaceFrom(entity).getRace()
                    .map(race -> race.is(TensuraRaceTags.HAS_CREATIVE_FLIGHT))
                    .orElse(false);
        } catch (Throwable th) {
            return false;
        }
    }

    /**
     * Angelic innate flight, toggled with RACE_ABILITY (R) exactly like
     * daemon races (Santiago, 2026-12-28): wings grant the flight, not
     * just the model. Skipped when the player's race already provides
     * creative flight (their own R toggle handles it, no double toggle),
     * while possessing/in takeover, and in creative/spectator. Flight
     * state persists in player data and is restored on login; death
     * resets it (clone copies the angelic flag, not flight).
     */
    public static void toggleAngelicFlight(ServerPlayer player) {
        if (!isAngelic(player) || raceHasCreativeFlight(player)) return;
        if (state(player).phase != SoulLogic.Phase.NONE) return;
        if (player.isCreative() || player.isSpectator()) return;
        boolean enable = !player.getAbilities().mayfly;
        setAngelicFlight(player, enable);
        msg(player, enable
                ? "tensura_soul_commander.message.flight_on"
                : "tensura_soul_commander.message.flight_off");
    }

    public static void setAngelicFlight(ServerPlayer player, boolean enable) {
        player.getAbilities().mayfly = enable;
        player.getAbilities().flying = enable && player.getAbilities().flying;
        if (!enable) player.getAbilities().flying = false;
        player.onUpdateAbilities();
        player.getPersistentData().putBoolean("soul_commander_flying", enable);
        if (!enable) player.fallDistance = 0;
    }

    /** Alcmion black wings/golden apple/deer horns sync (1.6.12):
     *  visible while the player has the iraklis (Alcmion) skill. */
    public static void syncAlcmion(ServerPlayer player) {
        boolean has = false;
        try {
            var skill = SkillAPI.getSkillRegistry().get(
                    ResourceLocation.fromNamespaceAndPath(MODID_ALCMION, "iraklis"));
            has = skill != null && SkillUtils.hasSkill(player, skill);
        } catch (Throwable ignored) {}
        PacketDistributor.sendToAllPlayers(
                new SoulPayloads.AlcmionSync(player.getUUID(), has));
    }

    private static final String MODID_ALCMION = "narutsaka_tensura";

    public static void syncWings(ServerPlayer player) {
        PacketDistributor.sendToAllPlayers(new SoulPayloads.WingsSync(player.getUUID(), isAngelic(player)));
    }

    // ------------------------------------------------------------------ events

    private static void onAttackEntity(AttackEntityEvent event) {
        if (event.getEntity() instanceof ServerPlayer player
                && (state(player).phase == SoulLogic.Phase.POSSESS
                        || SoulLogic.suggestionBlocksAttacks(
                                SUGGESTIONS.get(player.getUUID())))) {
            // A coexisting soul does not strike; a passively suggested
            // player cannot initiate attacks.
            event.setCanceled(true);
        }
    }

    private static void onIncomingDamage(LivingIncomingDamageEvent event) {
        // Passive suggestion enforcement beyond melee clicks: the
        // suggested player deals no damage to others (skills included).
        if (event.getSource().getEntity() instanceof ServerPlayer attacker
                && event.getEntity() != attacker
                && SoulLogic.suggestionBlocksAttacks(
                        SUGGESTIONS.get(attacker.getUUID()))) {
            event.setCanceled(true);
        }
    }

    /** Detach every wielder possessing the given host (death/logout/dimension). */
    private static void detachWieldersPossessing(
            net.minecraft.server.MinecraftServer server, UUID hostId) {
        if (server == null || hostId == null) return;
        for (ServerPlayer online : new ArrayList<>(server.getPlayerList().getPlayers())) {
            State s = STATES.get(online.getUUID());
            if (s != null && s.phase == SoulLogic.Phase.POSSESS
                    && hostId.equals(s.hostId)) {
                forceDetach(online, true);
            }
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
        // Soul form on death (Izan, 2026-12-31, 1.6.12): with Soul
        // Commander mastered, death turns you into a soul directly
        // instead of dying, unless killed by spiritual damage
        // (Soul Scatter), which kills for real.
        if (event.getEntity() instanceof ServerPlayer dying
                && hasSoulCommander(dying)
                && !event.getSource().is(TensuraDamageTypes.SOUL_SCATTER)) {
            boolean mastered = false;
            try {
                mastered = SkillAPI.getSkillsFrom(dying)
                        .getSkill(SoulCommanderMod.SOUL_COMMANDER.get())
                        .map(ManasSkillInstance::isMastered).orElse(false);
            } catch (Throwable ignored) {}
            if (mastered) {
                event.setCanceled(true);
                forceDetach(dying, false);
                dying.setHealth(Math.max(1.0f, dying.getMaxHealth() * 0.2f));
                IExistence ex = existence(dying);
                if (ex != null) { ex.setSpiritualForm(true); ex.markDirty(); }
                dying.setInvisible(true);
                dying.noPhysics = true;
                dying.setInvulnerable(true);
                msg(dying, "tensura_soul_commander.message.soul_form_death");
                return;
            }
        }
        // Host died (mob or player): the soul does not follow a respawn.
        detachWieldersPossessing(event.getEntity().getServer(),
                event.getEntity().getUUID());
        SUGGESTIONS.remove(event.getEntity().getUUID());
        if (event.getEntity() instanceof ServerPlayer player) {
            // Treated as Possession: inherited takeover stats/skills are
            // removed here on death; Purifying Touch grants stay permanent.
            forceDetach(player, false);
        }
    }

    /** Wings/horns/halo are permanent: carry the flag across respawn clone. */
    private static void onClone(PlayerEvent.Clone event) {
        if (isAngelic(event.getOriginal())) {
            event.getEntity().getPersistentData()
                    .putBoolean("soul_commander_angelic", true);
        }
    }

    private static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) forceDetach(player, false);
    }

    private static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            detachWieldersPossessing(player.server, player.getUUID());
            SUGGESTIONS.remove(player.getUUID());
            forceDetach(player, false);
        }
    }

    private static void onChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            detachWieldersPossessing(player.server, player.getUUID());
            forceDetach(player, false);
        }
    }

    private static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            // Permanent takeover modifiers survive a crash; a fresh login
            // is never mid-takeover, so strip any leftovers.
            if (state(player).phase != SoulLogic.Phase.TAKEOVER) {
                removeTakeoverStats(player);
            }
            for (ServerPlayer online : player.server.getPlayerList().getPlayers()) {
                PacketDistributor.sendToPlayer(player,
                        new SoulPayloads.WingsSync(online.getUUID(), isAngelic(online)));
            }
            syncWings(player);
            syncAlcmion(player);
            if (isAngelic(player) && !raceHasCreativeFlight(player)
                    && player.getPersistentData().getBoolean("soul_commander_flying")
                    && !player.isCreative() && !player.isSpectator()) {
                setAngelicFlight(player, true);
                player.getAbilities().flying = true;
                player.onUpdateAbilities();
            }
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
                            "phase=" + s.phase + " host=" + s.hostId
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
        bus.addListener(SoulManager::onIncomingDamage);
        bus.addListener(SoulManager::onChangeTarget);
        bus.addListener(SoulManager::onLivingDeath);
        bus.addListener(SoulManager::onClone);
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
