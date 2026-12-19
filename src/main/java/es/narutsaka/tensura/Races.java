package es.narutsaka.tensura;
import com.mojang.datafixers.util.Pair;
import dev.architectury.registry.registries.RegistrySupplier;
import io.github.manasmods.manascore.race.api.ManasRace;
import io.github.manasmods.manascore.race.api.ManasRaceInstance;
import io.github.manasmods.manascore.race.api.RaceAPI;
import io.github.manasmods.tensura.race.TensuraRace;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
/** Raza Kuro: 3 bloques (escala), reputación -5 (documentada), x5.97 daño, 35 vida, 15 defensa, 2 brazos extra (visual no implementado). */
public class Races {
    public static RegistrySupplier<ManasRace> KURO;
    public static class KuroRace extends TensuraRace {
        public KuroRace(){ super(Difficulty.INTERMEDIATE); }
        @Override public Pair<Double,Double> getBaseAuraRange(){ return Pair.of(5000.0,9000.0); }
        @Override public Pair<Double,Double> getBaseMagiculeRange(){ return Pair.of(5000.0,9000.0); }
        @Override public ResourceLocation getRaceIcon(){
            return ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"textures/race/kuro.png");
        }
        @Override public void onRaceSet(ManasRaceInstance i,LivingEntity e){
            super.onRaceSet(i,e);
            set(e,Attributes.MAX_HEALTH,35); set(e,Attributes.ARMOR,15);
            set(e,Attributes.ATTACK_DAMAGE,5.97); set(e,Attributes.SCALE,3.0/1.8);
            e.setHealth(Math.min(e.getHealth(),35));
        }
        static void set(LivingEntity e,net.minecraft.core.Holder<Attribute> a,double v){
            AttributeInstance in=e.getAttribute(a); if(in!=null) in.setBaseValue(v);
        }
    }
    public static void init(){
        KURO=RaceAPI.getRaceRegistry().register(
            ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"kuro"),KuroRace::new);
    }
    /** El selector de raza lee las listas de ReincarnationConfig, no el registro:
        hay que meter kuro ahí o no se puede seleccionar. */
    public static void addToSelector(){
        try{
            var cfg=io.github.manasmods.manascore.config.ConfigRegistry
                .getConfig(io.github.manasmods.tensura.config.ReincarnationConfig.class);
            if(cfg==null) return;
            // Las 19 Unique de Narutsaka en el pool de reencarnación (como cualquier otra Unique)
            if(cfg.Skills!=null){
                String[] ids={"neren","nishio","honekushi","sura","nikola","francisco","tsuki","uraume",
                    "iraklis","michael","math","kurt","tanaka","nuke","ness","aki","james","masachika","bin"};
                for(String n:ids){ String sid=NarutsakaTensura.MODID+":"+n;
                    if(cfg.Skills.startingSkills!=null&&!cfg.Skills.startingSkills.contains(sid))
                        cfg.Skills.startingSkills.add(sid);
                    if(cfg.Skills.secondSkills!=null&&!cfg.Skills.secondSkills.contains(sid))
                        cfg.Skills.secondSkills.add(sid);
                }
            }
            if(cfg.Races==null) return;
            String id=NarutsakaTensura.MODID+":kuro";
            for(var list:new java.util.List[]{cfg.Races.startingRaces,cfg.Races.randomRaces,
                    cfg.Races.reincarnationRaces,cfg.Races.reincarnationRandomRaces,
                    cfg.Races.reincarnationRacesMastered,cfg.Races.reincarnationRandomRacesMastered})
                if(list!=null&&!list.contains(id)) list.add(id);
        }catch(Throwable ignored){}
    }
}
