package es.narutsaka.tensura.entity;
import es.narutsaka.tensura.NarutsakaTensura;
import io.github.manasmods.manascore.race.api.RaceAPI;
import io.github.manasmods.tensura.storage.Alignment;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.ai.goal.WaterAvoidingRandomStrollGoal;
import net.minecraft.world.entity.ai.goal.target.HurtByTargetGoal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
/**
 * Cucaracha Kuro (Izan, 2026-12-28): mob neutral con la raza Kuro y sus
 * atributos (35 vida, 5.97 dano, 15 armadura, EP base 5000-9000), ademas
 * Majin, 3 bloques de alto. IA de un Kuro: neutral, deambula y solo se
 * defiende si le pegan (HurtByTarget, sin buscar victimas). Modelo tipo
 * Enderman marron con elitros marrones en la espalda (cliente).
 */
public class KuroCockroachEntity extends Monster {
    public KuroCockroachEntity(EntityType<? extends Monster> type, Level level) {
        super(type, level);
        this.xpReward = 12;
    }
    public static AttributeSupplier.Builder createAttributes() {
        return Monster.createMonsterAttributes()
            .add(Attributes.MAX_HEALTH, 35.0)          // raza Kuro
            .add(Attributes.ATTACK_DAMAGE, 5.97)       // raza Kuro (x5.97)
            .add(Attributes.ARMOR, 15.0)               // raza Kuro (15 defensa)
            .add(Attributes.MOVEMENT_SPEED, 0.30)
            .add(Attributes.FOLLOW_RANGE, 32.0)
            .add(Attributes.KNOCKBACK_RESISTANCE, 0.25);
    }
    @Override protected void registerGoals() {
        this.goalSelector.addGoal(0, new FloatGoal(this));
        this.goalSelector.addGoal(2, new MeleeAttackGoal(this, 1.0, false));
        this.goalSelector.addGoal(5, new WaterAvoidingRandomStrollGoal(this, 0.8));
        this.goalSelector.addGoal(6, new LookAtPlayerGoal(this, Player.class, 8.0f));
        this.goalSelector.addGoal(7, new RandomLookAroundGoal(this));
        // Neutral: solo ataca a quien le ha pegado (y avisa a las suyas).
        this.targetSelector.addGoal(1, new HurtByTargetGoal(this).setAlertOthers());
    }
    @Override public void onAddedToLevel() {
        super.onAddedToLevel();
        if (!this.level().isClientSide
                && !this.getPersistentData().getBoolean("narutsaka_kuro_applied")) {
            this.getPersistentData().putBoolean("narutsaka_kuro_applied", true);
            applyKuroRace();
        }
    }
    /** Raza Kuro de verdad (no solo stats) + Majin + EP de la raza. */
    private void applyKuroRace() {
        try {
            RaceAPI.getRaceFrom(this).setRace(
                ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID, "kuro"), false);
        } catch (Throwable ignored) {}
        try { TensuraStorages.getExistenceFrom(this).setAlignment(Alignment.MAJIN); }
        catch (Throwable ignored) {}
        try {
            double ep = 5000 + this.random.nextInt(4001); // rango Kuro 5000-9000
            EnergyHelper.setBaseMaxEP(this, ep);
        } catch (Throwable ignored) {}
        // La raza pone escala 3/1.8 pensando en un jugador de 1.8; esta
        // entidad ya mide 3 bloques de base, asi que escala 1 = 3 bloques.
        var scale = this.getAttribute(Attributes.SCALE);
        if (scale != null) scale.setBaseValue(1.0);
        this.setHealth(this.getMaxHealth());
    }
    @Override protected SoundEvent getAmbientSound() { return SoundEvents.ENDERMAN_AMBIENT; }
    @Override protected SoundEvent getHurtSound(DamageSource s) { return SoundEvents.ENDERMAN_HURT; }
    @Override protected SoundEvent getDeathSound() { return SoundEvents.ENDERMAN_DEATH; }
    @Override public float getVoicePitch() { return 0.7f; }
}
