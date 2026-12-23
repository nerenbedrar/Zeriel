package es.narutsaka.tensura;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.player.Player;
import java.lang.reflect.Method;
import java.util.*;
/** Soul Commander de Santiago (fusion 1.5.0 con Narutsaka Tensura).
    Diseno v0.1.0 + correcciones v0.2 de Santiago:
    - Possess sigue el modelo de Possession del modpack (rango 5, objetivo
      bajo el 10% de vida y el 25% de tu EP; resistencia espiritual
      endurece los requisitos), conservando coexistir sin hacer el cuerpo
      tuyo e indetectable.
    - La conversion aura<->magicules es SOLO el modo Convert; nunca
      automatica ni mientras posees.
    Aproximaciones documentadas en README (camara anclada por teletransporte,
    sin intercambio de stats/skills del huesped, alas cosmeticas). */
public class SoulCommander {
    static final Map<UUID,UUID> host=new HashMap<>();       // jugador -> huesped
    static final Set<UUID> takeover=new HashSet<>();        // control total activo
    static final Map<UUID,Long> purifyingUntil=new HashMap<>();
    static final Map<UUID,Boolean> suggestionAggro=new HashMap<>();
    static final Map<UUID,UUID> suggested=new HashMap<>();  // jugador -> sugerido

    // --- IExistence por reflexion (API verificada en el jar: getAura/setAura,
    // getMagicule/setMagicule, getAlignment, getSleepModeTime/setSleepModeTime;
    // EnergyHelper.getExistenceFrom(LivingEntity)) ---
    static Object existence(LivingEntity e){
        try{ Method m=EnergyHelper.class.getMethod("getExistenceFrom",LivingEntity.class);
            return m.invoke(null,e); }catch(Throwable t){ return null; }
    }
    static double getD(Object o,String m){ if(o==null) return 0;
        try{ Object v=o.getClass().getMethod(m).invoke(o);
            return v instanceof Number n?n.doubleValue():0; }catch(Throwable t){ return 0; } }
    static void setD(Object o,String m,double v){ if(o==null) return;
        try{ o.getClass().getMethod(m,double.class).invoke(o,v); }catch(Throwable ignored){} }
    static String alignment(LivingEntity e){ Object ex=existence(e); if(ex==null) return "";
        try{ Object a=ex.getClass().getMethod("getAlignment").invoke(ex);
            return a==null?"":a.toString(); }catch(Throwable t){ return ""; } }
    static boolean isMajin(LivingEntity e){ return alignment(e).equalsIgnoreCase("MAJIN"); }
    static void setSleep(LivingEntity e,int ticks){ Object ex=existence(e); if(ex==null) return;
        try{ ex.getClass().getMethod("setSleepModeTime",int.class).invoke(ex,ticks); }
        catch(Throwable ignored){} }
    static int sleepLeft(LivingEntity e){ Object ex=existence(e); if(ex==null) return 0;
        try{ Object v=ex.getClass().getMethod("getSleepModeTime").invoke(ex);
            return v instanceof Number n?n.intValue():0; }catch(Throwable t){ return 0; } }

    static LivingEntity hostOf(LivingEntity e){
        UUID h=host.get(e.getUUID()); if(h==null) return null;
        Entity x=((ServerLevel)e.level()).getEntity(h);
        return x instanceof LivingEntity le&&le.isAlive()?le:null;
    }
    public static void detach(LivingEntity e){
        if(host.remove(e.getUUID())!=null){
            takeover.remove(e.getUUID());
            e.setInvisible(false);
            NarutsakaSkill.msg(e,"Soul Commander: has salido del huesped");
        } else NarutsakaSkill.msg(e,"Soul Commander: no estas poseyendo a nadie");
    }
    static boolean hasSkill(LivingEntity e,String path){
        return SkillAPI.getSkillsFrom(e).getSkill(
            ResourceLocation.fromNamespaceAndPath("tensura",path)).isPresent();
    }
    public static boolean press(LivingEntity e,LivingEntity t,int mode){
        switch(mode){
            case 1 -> { // Possess / salir
                if(host.containsKey(e.getUUID())){ detach(e); return true; }
                LivingEntity target=NarutsakaSkill.target(e,5);
                if(target==null){ NarutsakaSkill.msg(e,"Soul Commander: apunta a una criatura a 5 bloques o menos"); return false; }
                boolean resist=hasSkill(target,"spiritual_attack_resistance")
                    ||hasSkill(target,"spiritual_attack_nullification");
                double hpLimit=resist?0.05:0.10, epLimit=resist?0.10:0.25;
                if(target.getHealth()>target.getMaxHealth()*hpLimit){
                    NarutsakaSkill.msg(e,"Possess: objetivo por encima del "+(int)(hpLimit*100)+"% de vida"
                        +(resist?" (resistencia espiritual)":"")); return false; }
                double mine=EnergyHelper.getMaxEP(e), theirs=EnergyHelper.getMaxEP(target);
                if(theirs>mine*epLimit){
                    NarutsakaSkill.msg(e,"Possess: su EP ("+(long)theirs+") supera el "
                        +(int)(epLimit*100)+"% del tuyo ("+(long)mine+")"); return false; }
                host.put(e.getUUID(),target.getUUID());
                e.setInvisible(true);
                NarutsakaSkill.msg(e,"Soul Commander: coexistes dentro de "+target.getName().getString()
                    +" sin hacer el cuerpo tuyo, indetectable. Reactiva Possess o /soulcommander detach para salir");
                return true;
            }
            case 2 -> { // Rewrite -> Sleep Mode
                LivingEntity h=hostOf(e);
                if(h==null){ NarutsakaSkill.msg(e,"Rewrite: primero Possess sobre un huesped"); return false; }
                setSleep(h,1200); // Sleep Mode real de Tensura, 60s
                var sleep=BuiltInRegistries.MOB_EFFECT.get(
                    ResourceLocation.fromNamespaceAndPath("tensura","sleep"));
                if(sleep!=null) h.addEffect(new MobEffectInstance(
                    BuiltInRegistries.MOB_EFFECT.wrapAsHolder(sleep),1200,0));
                h.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,1200,9));
                if(h instanceof Mob m){ m.setTarget(null); m.setLastHurtByMob(null); }
                NarutsakaSkill.msg(e,"Rewrite: creencias reescritas, "+h.getName().getString()
                    +" entra en Sleep Mode 60s. Ahora Takeover");
                return true;
            }
            case 3 -> { // Takeover
                LivingEntity h=hostOf(e);
                if(h==null){ NarutsakaSkill.msg(e,"Takeover: primero Possess"); return false; }
                if(takeover.contains(e.getUUID())){
                    takeover.remove(e.getUUID());
                    NarutsakaSkill.msg(e,"Takeover: vuelves a coexistir, su IA despierta");
                    return true;
                }
                if(sleepLeft(h)<=0){ NarutsakaSkill.msg(e,"Takeover: el huesped debe estar en Sleep Mode (Rewrite antes)"); return false; }
                takeover.add(e.getUUID());
                NarutsakaSkill.msg(e,"Takeover: control total de "+h.getName().getString()
                    +", iman de spiritrones activo (drena seres mas debiles)");
                return true;
            }
            case 4 -> { // Suggestion
                LivingEntity target=hostOf(e);
                if(target==null) target=NarutsakaSkill.target(e,16);
                if(target==null){ NarutsakaSkill.msg(e,"Suggestion: apunta a una criatura"); return false; }
                boolean aggro=!suggestionAggro.getOrDefault(target.getUUID(),false);
                suggestionAggro.put(target.getUUID(),aggro);
                suggested.put(e.getUUID(),target.getUUID());
                if(!aggro&&target instanceof Mob m){ m.setTarget(null); m.setLastHurtByMob(null); }
                NarutsakaSkill.msg(e,"Suggestion: "+target.getName().getString()
                    +(aggro?" ahora es AGRESIVO contra todo":" ahora es PASIVO"));
                return true;
            }
            case 5 -> { // Purifying Touch
                purifyingUntil.put(e.getUUID(),e.level().getGameTime()+200); // 10s
                NarutsakaSkill.msg(e,"Purifying Touch activo 10s: si tu golpe conecta sobre un Majin, "
                    +"lo purificas al instante (si su defensa bloquea el golpe, no)");
                return true;
            }
            case 6 -> { // Convert, unica via de conversion (v0.2)
                Object ex=existence(e);
                if(ex==null){ NarutsakaSkill.msg(e,"Convert: sin datos de existencia"); return false; }
                double amount=5000, aura=getD(ex,"getAura"), mag=getD(ex,"getMagicule");
                if(e.isShiftKeyDown()){ // aura -> magicules
                    double move=Math.min(amount,aura);
                    if(move<=0){ NarutsakaSkill.msg(e,"Convert: no tienes aura que convertir"); return false; }
                    setD(ex,"setAura",aura-move); setD(ex,"setMagicule",mag+move);
                    NarutsakaSkill.msg(e,"Convert: "+(long)move+" aura -> magicules (1:1)");
                } else { // magicules -> aura
                    double move=Math.min(amount,mag);
                    if(move<=0){ NarutsakaSkill.msg(e,"Convert: no tienes magicules que convertir"); return false; }
                    setD(ex,"setMagicule",mag-move); setD(ex,"setAura",aura+move);
                    NarutsakaSkill.msg(e,"Convert: "+(long)move+" magicules -> aura (1:1). Agachado invierte");
                }
                return true;
            }
            default -> { return false; }
        }
    }
    /** Golpe conectado con Purifying Touch activo sobre un Majin: purificacion
        instantanea e inevitable, absorbes todas sus skills y aura segun su EP.
        Si la defensa bloquea el golpe no hay dano y este metodo no se llama. */
    public static void onHit(LivingEntity atk,LivingEntity victim){
        Long until=purifyingUntil.get(atk.getUUID());
        if(until==null||atk.level().getGameTime()>until) return;
        if(victim==atk||!isMajin(victim)) return;
        purifyingUntil.remove(atk.getUUID());
        double ep=EnergyHelper.getMaxEP(victim);
        int learned=0;
        for(var inst:new ArrayList<>(SkillAPI.getSkillsFrom(victim).getLearnedSkills())){
            try{ if(SkillAPI.getSkillsFrom(atk).learnSkill(inst.getSkill())) learned++; }
            catch(Throwable ignored){}
        }
        Object ex=existence(atk);
        if(ex!=null) setD(ex,"setAura",getD(ex,"getAura")+ep);
        EnergyHelper.increaseMaxEP(atk,ep*0.1);
        boolean wings=ep>40000;
        if(wings&&atk instanceof Player p){
            p.getPersistentData().putBoolean("soul_commander_wings",true);
            p.setGlowingTag(true);
        }
        NarutsakaSkill.msg(atk,"Purifying Touch: "+victim.getName().getString()
            +" purificado, convertido en holy power crudo. +"+learned+" skills, aura segun su EP ("
            +(long)ep+")"+(wings?". ALAS, CUERNOS Y HALO permanentes":""));
        Behaviors.particles(victim,ParticleTypes.END_ROD,120,1.5);
        victim.discard(); // sin drops, como en la v0.1.0 de Santiago
    }
    public static void tick(LivingEntity e){
        LivingEntity h=hostOf(e);
        if(h!=null){
            // Camara anclada al huesped (sin swap real de camara, como v0.1.0)
            e.teleportTo(h.getX(),h.getY()+h.getBbHeight()+0.5,h.getZ());
            e.setInvisible(true);
            if(takeover.contains(e.getUUID())){
                if(h instanceof Mob m){
                    LivingEntity tgt=e instanceof Player p?p.getLastHurtMob():null;
                    if(tgt!=null&&tgt!=h&&tgt.isAlive()) m.setTarget(tgt);
                    else { // sigue tu mirada
                        var look=e.getLookAngle();
                        m.getNavigation().moveTo(h.getX()+look.x*6,h.getY(),h.getZ()+look.z*6,1.2);
                    }
                }
                // Iman de spiritrones: drena seres mas debiles cercanos
                for(LivingEntity x:NarutsakaSkill.around(h,8)){
                    if(x==e||x==h) continue;
                    if(EnergyHelper.getMaxEP(x)<EnergyHelper.getMaxEP(e)*0.25){
                        x.hurt(e.damageSources().magic(),2);
                        EnergyHelper.increaseMaxEP(e,1);
                    }
                }
                Behaviors.particles(h,ParticleTypes.SOUL,10,1);
            }
        } else if(host.containsKey(e.getUUID())){
            host.remove(e.getUUID()); takeover.remove(e.getUUID()); e.setInvisible(false);
            NarutsakaSkill.msg(e,"Soul Commander: el huesped ya no esta, has salido");
        }
        // Suggestion agresivo: re-apunta al ser vivo mas cercano cada segundo
        UUID sug=suggested.get(e.getUUID());
        if(sug!=null&&suggestionAggro.getOrDefault(sug,false)){
            Entity x=((ServerLevel)e.level()).getEntity(sug);
            if(x instanceof Mob m&&m.isAlive()){
                LivingEntity best=null; double bd=32*32;
                for(LivingEntity c:NarutsakaSkill.around(m,32)){
                    if(c==e) continue;
                    double d=m.distanceToSqr(c); if(d<bd){ bd=d; best=c; }
                }
                if(best!=null) m.setTarget(best);
            }
        }
        if(e instanceof Player p&&p.getPersistentData().getBoolean("soul_commander_wings"))
            Behaviors.particles(e,ParticleTypes.END_ROD,6,0.8);
    }
}
