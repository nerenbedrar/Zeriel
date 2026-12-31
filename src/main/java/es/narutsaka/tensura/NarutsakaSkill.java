package es.narutsaka.tensura;
import io.github.manasmods.manascore.skill.api.ManasSkillInstance;
import io.github.manasmods.tensura.ability.skill.Skill;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.*;
import java.util.List;
/** Skill de Narutsaka (Unique o Ultimate). Modos = Sets del usuario (1..n), toggle aparte. */
public class NarutsakaSkill extends Skill {
    public final String id; public final int modes; public final boolean toggle;
    public final double[] costs; public final double acquireCost;
    public final SkillType type;
    public NarutsakaSkill(String id,int modes,boolean toggle,double acquireCost,double... costs){
        this(id,SkillType.UNIQUE,modes,toggle,acquireCost,costs);
    }
    public NarutsakaSkill(String id,SkillType type,int modes,boolean toggle,double acquireCost,double... costs){
        super(type); this.id=id; this.type=type; this.modes=modes; this.toggle=toggle;
        this.acquireCost=acquireCost; this.costs=costs;
    }
    @Override public ResourceLocation getSkillIcon(){
        return ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"textures/skill/"+id+".png");
    }
    @Override public double getDefaultAcquiringMagiculeCost(){ return acquireCost; }
    @Override public int getModes(ManasSkillInstance i){ return modes; }
    @Override public boolean canScroll(ManasSkillInstance i,LivingEntity e,int k){ return modes>1; }
    // El mod usa modos 0..n-1 y la clase base nextMode() siempre devuelve 0:
    // sin este override no se puede cambiar de modo (bug de la 1.0.0).
    @Override public int nextMode(LivingEntity e,ManasSkillInstance i,int mode,boolean reverse){
        if(modes<=1) return 0;
        return reverse ? (mode<=0?modes-1:mode-1) : (mode>=modes-1?0:mode+1);
    }
    @Override public net.minecraft.network.chat.MutableComponent getSkillDescription(){
        return net.minecraft.network.chat.Component.translatable("narutsaka_tensura.skill."+id+".description");
    }
    /** Cooldown en ticks por modo (1..n). */
    public int cooldownTicks(int mode){
        // Cooldowns cortos (nota de Izan: los largos no dejaban usar casi nada).
        // 20 ticks = 1s. Si la skill no tiene efecto, Behaviors lo baja a 1s.
        // Se muestran en la propia skill con setCoolDown(ticks, modo) y se
        // fuerzan en Behaviors con mapa propio sincronizado con ese valor.
        return switch(id){
            case "aki" -> mode==1?20:60;               // metralleta 1s, sniper/disparo potente 3s (nota 19)
            case "iraklis" -> switch(mode){case 1->600;case 4->200;case 6->3600;default->60;}; // Alcmión
            case "uraume" -> switch(mode){case 3->200;case 4->300;default->40;};
            case "neren" -> mode==1?300:mode==2?100:40;
            case "nuke" -> mode==1?200:300;
            case "michael" -> mode==1?60:40;
            case "ness","nishio" -> 600;
            case "tanaka" -> mode==2?600:60;
            case "james" -> mode==1?100:200;
            case "bin" -> mode==1?300:60;
            case "honekushi" -> mode==1?200:100;
            case "sura" -> 40;
            case "francisco" -> mode==1?200:100;
            case "math" -> mode==1?100:mode==2?20:2;   // Copy 5s, Use 1s, Usar las 5: 0,1s (nota 23)
            case "masachika" -> 200;
            case "nikola" -> 60;
            case "tsuki","kurt" -> 60;
            case "ace" -> mode==1?60:200;
            case "ari" -> 10;                          // crear insectos: 0,5s (nota 21, menor cooldown)
            case "drew" -> mode==1?60:300;
            case "grate" -> 300;
            case "kuni" -> mode==3?600:200; // virus letal 30s, resto 10s
            case "kuro_ultimate" -> mode==1?300:100;
            case "zeriel" -> switch(mode){case 1->660;case 4->1200;case 5->200;default->60;}; // rayo 33s
            default -> Skills.EMPTY.contains(id)?0:60;
        };
    }
    /** Duración máxima de toggles/buffs potentes (ticks); 0 = sin límite. */
    public int toggleDurationTicks(){
        return switch(id){
            case "michael" -> 1200;   // x8 velocidad: 60s
            case "honekushi" -> 1200; // regeneración: 60s
            case "kurt" -> 1200;      // resistencia/espinas: 60s
            case "bin" -> 2400;       // piel-armadura: 120s
            case "iraklis" -> 2400;   // Alcmión trabajos: 120s
            case "james" -> 2400;     // veneno/respiración: 120s
            case "tsuki" -> 3600;     // adaptación: 180s
            default -> 0;
        };
    }
    @Override public boolean canBeToggled(ManasSkillInstance i,LivingEntity e){ return toggle; }
    @Override public String getModeId(ManasSkillInstance i,int mode){ return id+".mode"+(mode+1); }
    @Override public Component getModeName(ManasSkillInstance i,int mode){
        return Component.translatable("narutsaka_tensura.skill."+id+".mode."+(mode+1));
    }
    @Override public double getMagiculeCost(LivingEntity e,ManasSkillInstance i,int mode){
        return (mode>=0&&mode<costs.length)?costs[mode]:0;
    }
    /** Comprueba y cobra magiculas del modo. Costes adaptados a uniques existentes (cientos a miles). */
    @Override public double getAuraCost(LivingEntity e,ManasSkillInstance i,int mode){ return 0; }
    public boolean pay(LivingEntity e,ManasSkillInstance i,int mode){
        double c=getMagiculeCost(e,i,mode-1);
        if(c<=0) return true;
        if(EnergyHelper.isOutOfEnergy(e,0,c)) { msg(e,"Sin magiculas suficientes ("+(int)c+")"); return false; }
        EnergyHelper.drainEnergy(e,e,c,false,EnergyHelper.DrainType.MAGICULE,EnergyHelper.GainType.NONE);
        return true;
    }
    public static void msg(LivingEntity e,String s){ if(e instanceof Player p) p.displayClientMessage(Component.literal(s),true); }
    public static LivingEntity target(LivingEntity e,double range){
        Vec3 from=e.getEyePosition(), to=from.add(e.getLookAngle().scale(range));
        AABB box=e.getBoundingBox().expandTowards(e.getLookAngle().scale(range)).inflate(1);
        LivingEntity best=null; double bd=range*range;
        for(LivingEntity c:e.level().getEntitiesOfClass(LivingEntity.class,box,x->x!=e&&x.isAlive())){
            var hit=c.getBoundingBox().inflate(0.3).clip(from,to);
            if(hit.isPresent()){ double d=from.distanceToSqr(hit.get()); if(d<bd){bd=d;best=c;} }
        }
        return best;
    }
    public static List<LivingEntity> around(LivingEntity e,double r){
        return e.level().getEntitiesOfClass(LivingEntity.class,e.getBoundingBox().inflate(r),x->x!=e&&x.isAlive());
    }
    public static BlockHitResult blockTarget(LivingEntity e,double range){
        Vec3 from=e.getEyePosition(), to=from.add(e.getLookAngle().scale(range));
        return e.level().clip(new ClipContext(from,to,ClipContext.Block.OUTLINE,ClipContext.Fluid.NONE,e));
    }
    @Override public void onPressed(ManasSkillInstance i,LivingEntity e,int key,int mode){
        if(e.level().isClientSide) return;
        Behaviors.press(this,i,e,mode+1); // interno 1..n
    }
    @Override public void onToggleOn(ManasSkillInstance i,LivingEntity e){ if(!e.level().isClientSide) Behaviors.toggle(this,i,e,true); }
    @Override public void onToggleOff(ManasSkillInstance i,LivingEntity e){ if(!e.level().isClientSide) Behaviors.toggle(this,i,e,false); }
    @Override public void onTick(ManasSkillInstance i,LivingEntity e){ if(!e.level().isClientSide) Behaviors.tick(this,i,e); }
    @Override public boolean canTick(ManasSkillInstance i,LivingEntity e){ return true; }
}
