package es.narutsaka.tensura;
import com.mojang.datafixers.util.Pair;
import dev.architectury.registry.registries.RegistrySupplier;
import io.github.manasmods.manascore.race.api.ManasRace;
import io.github.manasmods.manascore.race.api.ManasRace.Difficulty;
import io.github.manasmods.manascore.race.api.ManasRaceInstance;
import io.github.manasmods.manascore.race.api.RaceAPI;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.race.TensuraRace;
import io.github.manasmods.tensura.race.template.EvolutionRequirement;
import io.github.manasmods.tensura.storage.Alignment;
import io.github.manasmods.tensura.storage.TensuraStorages;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.biome.Biomes;
import java.util.*;
/**
 * Razas de Narutsaka.
 * - Kuro y sus evoluciones de las notas: Cucaracha -> Blattodea -> Cucaracha Divina.
 * - Orochi (vacia, sin stats propios): se parte en Dragon y Rey Demonio, ambas
 *   evolucionan a Rey Dragon Demoniaco y de ahi a Gran Rey Demonio Draconico.
 * - Arana (vacia): Ookamigumo -> Reina Arana.
 * Solo las razas base (kuro, orochi, arana) van al selector; el resto son evoluciones.
 * Reputacion (-5/-18/-100/+300): no hay un contador unico de reputacion en Tensura
 * (solo enanos/villanos vanilla), asi que se documenta en la descripcion y se aproxima
 * con el comportamiento: neutrales hostiles en Cucaracha/Blattodea y Heroe de la
 * Aldea permanente en Cucaracha Divina.
 */
public class Races {
    public static final Map<String,RegistrySupplier<? extends ManasRace>> ALL=new LinkedHashMap<>();
    public static RegistrySupplier<? extends ManasRace> KURO;
    public static final String[] BASE_RACES={"kuro","orochi","arana"};
    public static final String[] ALL_RACES={"kuro","cucaracha","blattodea","cucaracha_divina",
        "orochi","orochi_dragon","orochi_rey_demonio","orochi_rey_dragon_demoniaco",
        "orochi_gran_rey_demonio_draconico","arana","ookamigumo","reina_arana"};
    static final String[] NULLIFICATIONS={"abnormal_condition_nullification","cold_nullification",
        "corrosion_nullification","darkness_attack_nullification","earth_attack_nullification",
        "electricity_nullification","flame_attack_nullification","gravity_attack_nullification",
        "heat_nullification","holy_attack_nullification","light_attack_nullification","magic_nullification",
        "pain_nullification","paralysis_nullification","physical_attack_nullification","pierce_nullification",
        "poison_nullification","spatial_attack_nullification","spiritual_attack_nullification",
        "thermal_fluctuation_nullification","water_attack_nullification","wind_attack_nullification"};
    static final String[] RESISTANCES={"abnormal_condition_resistance","cold_resistance","corrosion_resistance",
        "darkness_attack_resistance","earth_attack_resistance","electricity_resistance","flame_resistance",
        "gravity_resistance","heat_resistance","holy_attack_resistance","light_attack_resistance","magic_resistance",
        "pain_resistance","paralysis_resistance","physical_attack_resistance","pierce_resistance","poison_resistance",
        "spatial_attack_resistance","spiritual_attack_resistance","thermal_fluctuation_resistance",
        "water_attack_resistance","wind_attack_resistance"};

    public static String raceId(LivingEntity e){
        try{ return RaceAPI.getRaceFrom(e).getRace().map(i->i.getRaceId().getPath()).orElse(""); }
        catch(Throwable t){ return ""; }
    }
    public static boolean isRace(LivingEntity e,String... ids){
        String r=raceId(e); for(String id:ids) if(id.equals(r)) return true; return false;
    }
    static ManasSkill tensuraSkill(String id){
        return SkillAPI.getSkillRegistry().get(ResourceLocation.fromNamespaceAndPath("tensura",id));
    }
    static boolean hasSkill(LivingEntity e,String ns,String id){
        return SkillAPI.getSkillsFrom(e).getSkill(ResourceLocation.fromNamespaceAndPath(ns,id)).isPresent();
    }
    static boolean toggled(LivingEntity e,String ns,String id){
        return SkillAPI.getSkillsFrom(e).getSkill(ResourceLocation.fromNamespaceAndPath(ns,id))
            .map(i->i.isToggled()).orElse(false);
    }
    /** Aprende una skill de Tensura si existe y no la tiene ya. */
    public static void grant(LivingEntity e,String tensuraId){
        ManasSkill s=tensuraSkill(tensuraId);
        if(s!=null) SkillAPI.getSkillsFrom(e).learnSkill(s);
    }
    public static void grantNarutsaka(LivingEntity e,String id){
        ManasSkill s=SkillAPI.getSkillRegistry().get(ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id));
        if(s!=null) SkillAPI.getSkillsFrom(e).learnSkill(s);
    }

    // ---------- Requisitos de evolucion propios (notas de Izan) ----------
    /** Contador persistente en el jugador (muertes concretas, daemon essence comidas...). */
    static class CounterRequirement extends EvolutionRequirement {
        final String label,key; final int needed;
        CounterRequirement(String label,String key,int needed){ this.label=label; this.key=key; this.needed=needed; }
        @Override public float getProgress(ManasRaceInstance i,LivingEntity e){
            int n=e.getPersistentData().getInt(key);
            return Math.min(1f,(float)n/Math.max(1,needed));
        }
        @Override public Component getRequirementComponent(ManasRaceInstance i,LivingEntity e){
            int n=e.getPersistentData().getInt(key);
            return Component.literal(label+" ("+Math.min(n,needed)+"/"+needed+")");
        }
    }
    static class AncientCityRequirement extends EvolutionRequirement {
        @Override public float getProgress(ManasRaceInstance i,LivingEntity e){
            // Aproximacion: bioma Deep Dark (donde estan las ancient cities).
            return e.level().getBiome(e.blockPosition()).is(Biomes.DEEP_DARK)?1f:0f;
        }
        @Override public Component getRequirementComponent(ManasRaceInstance i,LivingEntity e){
            return Component.literal("Estar en una ancient city (Deep Dark)");
        }
    }
    static class NetheriteArmorRequirement extends EvolutionRequirement {
        @Override public float getProgress(ManasRaceInstance i,LivingEntity e){
            int n=0;
            for(EquipmentSlot slot:new EquipmentSlot[]{EquipmentSlot.HEAD,EquipmentSlot.CHEST,EquipmentSlot.LEGS,EquipmentSlot.FEET}){
                var id=BuiltInRegistries.ITEM.getKey(e.getItemBySlot(slot).getItem());
                if(id!=null&&id.getPath().contains("netherite")) n++;
            }
            return n/4f;
        }
        @Override public Component getRequirementComponent(ManasRaceInstance i,LivingEntity e){
            return Component.literal("Armadura completa de netherite");
        }
    }
    static class DemonLordRequirement extends EvolutionRequirement {
        @Override public float getProgress(ManasRaceInstance i,LivingEntity e){
            try{ return TensuraStorages.getExistenceFrom(e).isTrueDemonLord()?1f:0f; }
            catch(Throwable t){ return 0f; }
        }
        @Override public Component getRequirementComponent(ManasRaceInstance i,LivingEntity e){
            return Component.literal("Ser Rey Demonio verdadero");
        }
    }

    public static class NarutsakaRace extends TensuraRace {
        public final String id;
        final String[] next,prev; final String def;
        final double health,attack,armor,scale,rangeMin,rangeMax;
        NarutsakaRace(String id,Difficulty diff,String[] next,String[] prev,String def,
                double health,double attack,double armor,double scale,double rangeMin,double rangeMax){
            super(diff); this.id=id; this.next=next; this.prev=prev; this.def=def;
            this.health=health; this.attack=attack; this.armor=armor; this.scale=scale;
            this.rangeMin=rangeMin; this.rangeMax=rangeMax;
        }
        @Override public Pair<Double,Double> getBaseAuraRange(){ return Pair.of(rangeMin,rangeMax); }
        @Override public Pair<Double,Double> getBaseMagiculeRange(){ return Pair.of(rangeMin,rangeMax); }
        @Override public ResourceLocation getRaceIcon(){
            return ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"textures/race/"+id+".png");
        }
        List<ManasRace> resolve(String[] ids){
            List<ManasRace> out=new ArrayList<>();
            for(String r:ids){ var s=ALL.get(r); if(s!=null&&s.get()!=null) out.add(s.get()); }
            return out;
        }
        @Override public List<ManasRace> getNextEvolutions(ManasRaceInstance i,LivingEntity e){ return resolve(next); }
        @Override public List<ManasRace> getPreviousEvolutions(ManasRaceInstance i,LivingEntity e){ return resolve(prev); }
        @Override public ManasRace getDefaultEvolution(ManasRaceInstance i,LivingEntity e){
            if(def==null) return null; var s=ALL.get(def); return s==null?null:s.get();
        }
        @Override public ManasRace getAwakeningEvolution(ManasRaceInstance i,LivingEntity e){ return null; }
        @Override public ManasRace getHarvestFestivalEvolution(ManasRaceInstance i,LivingEntity e){ return null; }
        /** Requisitos para evolucionar A esta raza (los define la raza destino, como en Tensura). */
        @Override public Map<EvolutionRequirement,Float> getEvolutionRequirements(ManasRaceInstance i,LivingEntity e){
            Map<EvolutionRequirement,Float> m=new LinkedHashMap<>();
            switch(id){
                case "cucaracha" -> {
                    m.put(new EvolutionRequirement.EPRequirement(50000),1f);
                    m.put(new CounterRequirement("Matar aranas o aranas de cueva a punos","narutsaka_spider_fists",15),1f);
                }
                case "blattodea" -> {
                    m.put(new EvolutionRequirement.EPRequirement(200000),1f);
                    m.put(new CounterRequirement("Haber matado a Rimuru","narutsaka_killed_rimuru",1),1f);
                    m.put(new AncientCityRequirement(),1f);
                }
                case "cucaracha_divina" -> {
                    m.put(new EvolutionRequirement.EPRequirement(3000000),1f);
                    m.put(new DemonLordRequirement(),1f);
                    m.put(new EvolutionRequirement.NamedRequirement(),1f);
                    m.put(new NetheriteArmorRequirement(),1f);
                    m.put(new CounterRequirement("Comer Daemon Essence","narutsaka_daemon_essence_eaten",2),1f);
                    m.put(new CounterRequirement("Haber matado al Warden","narutsaka_killed_warden",1),1f);
                }
                default -> { /* Orochi/Arana y evoluciones: sin requisitos todavia (vacias) */ }
            }
            return m;
        }
        @Override public float getEvolutionProgress(ManasRaceInstance i,LivingEntity e,ManasRace evolution){
            if(evolution instanceof NarutsakaRace target){
                var reqs=target.getEvolutionRequirements(i,e);
                if(reqs.isEmpty()) return 1f;
                float min=1f;
                for(var req:reqs.keySet()) min=Math.min(min,Math.max(0f,Math.min(1f,req.getProgress(i,e))));
                return min;
            }
            return super.getEvolutionProgress(i,e,evolution);
        }
        @Override public List<ManasSkill> getIntrinsicSkills(ManasRaceInstance i,LivingEntity e){
            List<ManasSkill> out=new ArrayList<>();
            for(String s:intrinsicIds()){ ManasSkill sk=tensuraSkill(s); if(sk!=null) out.add(sk); }
            return out;
        }
        String[] intrinsicIds(){
            return switch(id){
                case "cucaracha" -> new String[]{"abnormal_condition_nullification","darkness_attack_nullification",
                    "pain_resistance","coercion","beast_transformation"};
                case "blattodea" -> new String[]{"poison_nullification","pain_nullification","corrosion"};
                case "cucaracha_divina" -> {
                    List<String> all=new ArrayList<>(Arrays.asList(RESISTANCES));
                    all.addAll(Arrays.asList(NULLIFICATIONS)); all.add("paralysing_breath");
                    yield all.toArray(new String[0]);
                }
                default -> new String[0];
            };
        }
        @Override public void onRaceSet(ManasRaceInstance i,LivingEntity e){
            super.onRaceSet(i,e);
            if(health>0){ set(e,Attributes.MAX_HEALTH,health); e.setHealth((float)Math.min(e.getHealth(),health)); }
            if(attack>0) set(e,Attributes.ATTACK_DAMAGE,attack);
            if(armor>0) set(e,Attributes.ARMOR,armor);
            if(scale>0) set(e,Attributes.SCALE,scale);
            for(String s:intrinsicIds()) grant(e,s);
            switch(id){
                case "cucaracha" -> {
                    // x2 EP una sola vez (guardado en datos persistentes)
                    if(!e.getPersistentData().getBoolean("narutsaka_cucaracha_ep_x2")){
                        e.getPersistentData().putBoolean("narutsaka_cucaracha_ep_x2",true);
                        try{ EnergyHelper.setBaseMaxEP(e,EnergyHelper.getBaseMaxEP(e)*2); }catch(Throwable ignored){}
                    }
                }
                case "blattodea" -> {
                    // Te vuelve un Majin; si tienes Chosen One activado se reemplaza
                    // por la Ultimate Skill Kuro (solo se consigue asi).
                    try{ TensuraStorages.getExistenceFrom(e).setAlignment(Alignment.MAJIN); }catch(Throwable ignored){}
                    if(hasSkill(e,"tensura","chosen_one")&&toggled(e,"tensura","chosen_one")){
                        ManasSkill chosen=tensuraSkill("chosen_one");
                        if(chosen!=null) SkillAPI.getSkillsFrom(e).forgetSkill(chosen);
                        grantNarutsaka(e,"kuro_ultimate");
                        NarutsakaSkill.msg(e,"Chosen One se ha convertido en la Ultimate Skill Kuro");
                    }
                }
                case "cucaracha_divina" -> {
                    if(e instanceof Player p) p.addEffect(new net.minecraft.world.effect.MobEffectInstance(
                        net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE,20*60*60,0,false,false,true));
                }
                default -> {}
            }
        }
        static void set(LivingEntity e,net.minecraft.core.Holder<Attribute> a,double v){
            AttributeInstance in=e.getAttribute(a); if(in!=null) in.setBaseValue(v);
        }
    }

    static void reg(String id,Difficulty diff,String[] next,String[] prev,String def,
            double health,double attack,double armor,double scale,double lo,double hi){
        var r=RaceAPI.getRaceRegistry().register(
            ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id),
            ()->new NarutsakaRace(id,diff,next,prev,def,health,attack,armor,scale,lo,hi));
        ALL.put(id,r);
    }
    public static void init(){
        // Kuro: 3 bloques, reputacion -5, x5.97 dano, 35 vida, 15 defensa, 2 brazos extra (sin visual)
        reg("kuro",Difficulty.INTERMEDIATE,new String[]{"cucaracha"},new String[0],"cucaracha",
            35,5.97,15,3.0/1.8,5000,9000);
        // Cucaracha: 150 vida, x80 dano, x2 EP, -18 reputacion, neutrales hostiles
        reg("cucaracha",Difficulty.HARD,new String[]{"blattodea"},new String[]{"kuro"},"blattodea",
            150,80,15,3.0/1.8,25000,50000);
        // Blattodea: 391 vida, x87 dano, -100 reputacion, vuelo, veneno al golpear
        reg("blattodea",Difficulty.EXTREME,new String[]{"cucaracha_divina"},new String[]{"cucaracha"},"cucaracha_divina",
            391,87,15,3.0/1.8,100000,200000);
        // Cucaracha Divina (Kuro Urushi): 1600 vida, x222 dano, +300 reputacion, heroe de la aldea
        reg("cucaracha_divina",Difficulty.EXTREME,new String[0],new String[]{"blattodea"},null,
            1600,222,15,3.0/1.8,1500000,3000000);
        // Orochi y evoluciones: VACIAS (sin stats propios, rango base placeholder 5000-9000)
        reg("orochi",Difficulty.INTERMEDIATE,
            new String[]{"orochi_dragon","orochi_rey_demonio"},new String[0],null,0,0,0,0,5000,9000);
        reg("orochi_dragon",Difficulty.HARD,
            new String[]{"orochi_rey_dragon_demoniaco"},new String[]{"orochi"},"orochi_rey_dragon_demoniaco",
            0,0,0,0,5000,9000);
        reg("orochi_rey_demonio",Difficulty.HARD,
            new String[]{"orochi_rey_dragon_demoniaco"},new String[]{"orochi"},"orochi_rey_dragon_demoniaco",
            0,0,0,0,5000,9000);
        reg("orochi_rey_dragon_demoniaco",Difficulty.EXTREME,
            new String[]{"orochi_gran_rey_demonio_draconico"},
            new String[]{"orochi_dragon","orochi_rey_demonio"},"orochi_gran_rey_demonio_draconico",
            0,0,0,0,5000,9000);
        reg("orochi_gran_rey_demonio_draconico",Difficulty.EXTREME,new String[0],
            new String[]{"orochi_rey_dragon_demoniaco"},null,0,0,0,0,5000,9000);
        // Arana y evoluciones: VACIAS
        reg("arana",Difficulty.INTERMEDIATE,new String[]{"ookamigumo"},new String[0],"ookamigumo",
            0,0,0,0,5000,9000);
        reg("ookamigumo",Difficulty.HARD,new String[]{"reina_arana"},new String[]{"arana"},"reina_arana",
            0,0,0,0,5000,9000);
        reg("reina_arana",Difficulty.EXTREME,new String[0],new String[]{"ookamigumo"},null,
            0,0,0,0,5000,9000);
        KURO=ALL.get("kuro");
    }
    /** El selector de raza lee las listas de ReincarnationConfig, no el registro:
        hay que meter las razas base ahi o no se pueden seleccionar.
        Las evoluciones NO van al selector. */
    public static void addToSelector(){
        try{
            var cfg=io.github.manasmods.manascore.config.ConfigRegistry
                .getConfig(io.github.manasmods.tensura.config.ReincarnationConfig.class);
            if(cfg==null) return;
            // Pool natural (empezar mundo/reencarnacion, skill/race/character reset
            // scrolls y libro de uniques leen startingSkills/secondSkills): solo
            // Unique CON efectos. Las vacias se BORRAN de las listas aunque una
            // config guardada de versiones anteriores ya las trajera metidas;
            // solo se consiguen por comandos o con su objeto. Ultimate fuera.
            if(cfg.Skills!=null){
                for(String n:Skills.EMPTY){ String sid=NarutsakaTensura.MODID+":"+n;
                    if(cfg.Skills.startingSkills!=null) cfg.Skills.startingSkills.remove(sid);
                    if(cfg.Skills.secondSkills!=null) cfg.Skills.secondSkills.remove(sid);
                }
                for(String n:Skills.POOL_UNIQUE){ String sid=NarutsakaTensura.MODID+":"+n;
                    if(cfg.Skills.startingSkills!=null&&!cfg.Skills.startingSkills.contains(sid))
                        cfg.Skills.startingSkills.add(sid);
                    if(cfg.Skills.secondSkills!=null&&!cfg.Skills.secondSkills.contains(sid))
                        cfg.Skills.secondSkills.add(sid);
                }
            }
            if(cfg.Races==null) return;
            for(String base:BASE_RACES){
                String id=NarutsakaTensura.MODID+":"+base;
                // Eleccion si, random no para Orochi (Izan, 1.6.12):
                // fuera de listas aleatorias, dentro de las de eleccion.
                for(var list:new java.util.List[]{cfg.Races.startingRaces,
                        cfg.Races.reincarnationRaces,cfg.Races.reincarnationRacesMastered})
                    if(list!=null&&!list.contains(id)) list.add(id);
                if(!base.equals("orochi"))
                    for(var list:new java.util.List[]{cfg.Races.randomRaces,
                            cfg.Races.reincarnationRandomRaces,cfg.Races.reincarnationRandomRacesMastered})
                        if(list!=null&&!list.contains(id)) list.add(id);
            }
            // Orochi y Ookamigumo nunca aleatorias al empezar/reset
            // (Izan, 1.6.12): borrarlas de listas random aunque una
            // config guardada las trajera; Ookamigumo sigue siendo
            // evolucion de Arana y Orochi elegible/comando.
            for(String n:new String[]{"orochi","ookamigumo"}){
                String id=NarutsakaTensura.MODID+":"+n;
                for(var list:new java.util.List[]{cfg.Races.randomRaces,
                        cfg.Races.reincarnationRandomRaces,cfg.Races.reincarnationRandomRacesMastered})
                    if(list!=null) list.remove(id);
            }
        }catch(Throwable ignored){}
    }
}
