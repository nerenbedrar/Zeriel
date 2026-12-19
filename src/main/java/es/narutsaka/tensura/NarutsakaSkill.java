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
/** Unique Skill de Narutsaka. Modos = Sets del usuario (1..n), toggle aparte. */
public class NarutsakaSkill extends Skill {
    public final String id; public final int modes; public final boolean toggle;
    public final double[] costs; public final double acquireCost;
    public NarutsakaSkill(String id,int modes,boolean toggle,double acquireCost,double... costs){
        super(SkillType.UNIQUE); this.id=id; this.modes=modes; this.toggle=toggle;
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
        return switch(id){
            case "aki" -> mode==1?10:100;
            case "iraklis" -> mode==6?3600:mode==1?1200:120;
            case "uraume" -> mode==3?300:mode==4?600:60;
            case "neren" -> mode==1?600:mode==2?100:40;
            case "nuke" -> mode==1?200:400;
            case "michael" -> mode==1?100:60;
            case "ness","nishio" -> 600;
            case "tanaka" -> mode==2?1200:80;
            case "james" -> mode==1?100:300;
            case "bin" -> mode==1?400:80;
            case "honekushi" -> mode==1?200:100;
            case "sura","francisco" -> 160;
            case "math" -> 200;
            case "masachika" -> 400;
            default -> 100;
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
