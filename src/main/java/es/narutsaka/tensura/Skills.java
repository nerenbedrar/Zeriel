package es.narutsaka.tensura;
import dev.architectury.registry.registries.RegistrySupplier;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.ability.skill.Skill;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import java.util.function.Supplier;
public class Skills {
    public static final Map<String,RegistrySupplier<ManasSkill>> ALL=new LinkedHashMap<>();
    public static final String[] OLD_UNIQUE={"neren","nishio","honekushi","sura","nikola","francisco","tsuki","uraume",
        "iraklis","michael","math","kurt","tanaka","nuke","ness","aki","james","masachika","bin"};
    /** Unique nuevas SIN efectos todavia: registro, item, textura y descripcion placeholder.
        Izan pondra que hacen en las notas del espacio narutsaka-tensura. */
    public static final String[] EMPTY_UNIQUE={"gremmi","hiori","juhgram","miki","murasakibara","natsuki",
        "roger","shade","sugaru","wolfgang","zack","santiago"}; // santiago: Unique vacia (Soul Commander va aparte)
    /** Unique de las notas del espacio, con efectos. */
    public static final String[] NOTE_UNIQUE={"ace","ari","drew","grate","kuni"};
    /** Ultimate nuevas SIN efectos todavia. */
    public static final String[] EMPTY_ULTIMATE={"izan","kumoko","orochi"};
    /** Todas las Unique (para items/comandos). */
    public static final String[] UNIQUE_IDS=concat(OLD_UNIQUE,EMPTY_UNIQUE,NOTE_UNIQUE,new String[]{"soul_commander"});
    /** Pool de obtencion natural (reencarnacion al empezar, skill/race/character
        reset scrolls, libro de uniques, otherworlders): SOLO Unique con efectos.
        Las vacias (EMPTY_UNIQUE) quedan fuera: solo por comandos o su objeto.
        Las Ultimate tampoco van a ese pool. (Izan, 2026-12-31) */
    public static final String[] POOL_UNIQUE=concat(OLD_UNIQUE,NOTE_UNIQUE,new String[]{"soul_commander"});
    public static final Set<String> EMPTY=new HashSet<>(Arrays.asList(concat(EMPTY_UNIQUE,EMPTY_ULTIMATE)));
    static String[] concat(String[]... parts){
        List<String> out=new ArrayList<>(); for(String[] p:parts) out.addAll(Arrays.asList(p));
        return out.toArray(new String[0]);
    }
    static RegistrySupplier<ManasSkill> reg(String id,int modes,boolean toggle,double acq,double... costs){
        return reg(id,Skill.SkillType.UNIQUE,modes,toggle,acq,costs);
    }
    static RegistrySupplier<ManasSkill> regUltimate(String id,int modes,boolean toggle,double acq,double... costs){
        return reg(id,Skill.SkillType.ULTIMATE,modes,toggle,acq,costs);
    }
    /** Registro declarativo con clase propia (Soul Commander de Santiago). */
    static RegistrySupplier<ManasSkill> regCustom(String id,Supplier<ManasSkill> s){
        var r=SkillAPI.getSkillRegistry().register(ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id),s);
        ALL.put(id,r); return r;
    }
    static RegistrySupplier<ManasSkill> reg(String id,Skill.SkillType type,int modes,boolean toggle,double acq,double... costs){
        Supplier<ManasSkill> s=()->new NarutsakaSkill(id,type,modes,toggle,acq,costs);
        var r=SkillAPI.getSkillRegistry().register(ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id),s);
        ALL.put(id,r); return r;
    }
    public static void init(){
        // Costes acordados: adquisicion 5000 magiculas, uso maximo 800 por modo.
        reg("neren",3,true,5000,500,200,100);
        reg("nishio",1,false,5000,800);
        reg("honekushi",2,true,5000,800,300);
        reg("sura",2,false,5000,400,600);
        reg("nikola",1,false,5000,0); // interfaz de comandos, sin coste abrirla
        reg("francisco",2,false,5000,700,400);
        reg("tsuki",1,true,5000,0);
        reg("uraume",4,false,5000,300,300,800,800);
        reg("iraklis",6,true,5000,800,600,500,800,600,800);
        reg("michael",2,true,5000,500,400);
        reg("math",3,false,5000,300,0,0); // Copy / Use (ejercicio) / Usar las 5 a la vez sin aprenderlas
        reg("kurt",1,true,5000,0);
        reg("tanaka",2,false,5000,350,800);
        reg("nuke",2,false,5000,600,200);
        reg("ness",1,false,5000,800);
        reg("aki",2,false,5000,50,800);
        reg("james",2,true,5000,400,700);
        reg("masachika",1,false,5000,800);
        reg("bin",2,true,5000,400,500);
        for(String id:EMPTY_UNIQUE) reg(id,1,false,5000,0);
        reg("ace",2,true,5000,300,500);
        reg("ari",1,true,5000,400);
        reg("drew",2,true,5000,300,500);
        reg("grate",1,true,5000,800);
        reg("kuni",3,false,5000,400,500,800); // virus: corrosivo/veneno/letal (1.6.12, en pool natural)
        // Soul Commander de Santiago/Aquarius v0.3.7, unique propia aparte
        // (santiago vuelve a Unique vacia). 6 modos Possess/Rewrite/Takeover/
        // Suggestion/Purifying Touch/Convert. Costes de Santiago intactos
        // (adquisicion 100000, modos 1000/5000/5000/500/10000/0) en SoulConfig.
        com.santiago.soulcommander.SoulCommanderMod.SOUL_COMMANDER =
            regCustom("soul_commander",com.santiago.soulcommander.skill.SoulCommanderSkill::new);
        for(String id:EMPTY_ULTIMATE) regUltimate(id,1,false,5000,0);
        // Ultimate Kuro (nota): solo evolucionando a Blattodea con Chosen One activado,
        // sin item en creativo a proposito; se otorga en la evolucion y reemplaza a Chosen One.
        regUltimate("kuro_ultimate",2,true,5000,400,800);
        // Ultimate secreta Zeriel (Izan, 2026-12-28): sin item, fuera de pools
        // y de la pestana creativa; solo se desbloquea con la ofrenda en cactus
        // + matar un mob (Events). Sin coste de magiculas. Toggle = creativo
        // completo + pasivos; Set1 rayo /kill 50x50, Set2 salto, Set3 curacion,
        // Set4 kit, Set5 clima/tiempo, Set6 vision+congelar, Set7 bendicion, Set8 portal.
        regUltimate("zeriel",8,true,0,0,0,0,0,0,0,0,0); // 8 sets, sin coste
    }
}
