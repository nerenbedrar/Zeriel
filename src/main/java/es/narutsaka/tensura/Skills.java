package es.narutsaka.tensura;
import dev.architectury.registry.registries.RegistrySupplier;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.resources.ResourceLocation;
import java.util.*;
import java.util.function.Supplier;
public class Skills {
    public static final Map<String,RegistrySupplier<ManasSkill>> ALL=new LinkedHashMap<>();
    static RegistrySupplier<ManasSkill> reg(String id,int modes,boolean toggle,double acq,double... costs){
        Supplier<ManasSkill> s=()->new NarutsakaSkill(id,modes,toggle,acq,costs);
        var r=SkillAPI.getSkillRegistry().register(ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id),s);
        ALL.put(id,r); return r;
    }
    public static void init(){
        reg("neren",3,true,5000,500,200,100);
        reg("nishio",1,false,5000,800);
        reg("honekushi",2,true,5000,800,300);
        reg("sura",2,false,5000,400,600);
        reg("nikola",1,false,5000,800);
        reg("francisco",2,false,5000,700,400);
        reg("tsuki",1,true,5000,0);
        reg("uraume",4,false,5000,300,300,800,800);
        reg("iraklis",6,true,5000,800,600,500,800,600,800);
        reg("michael",2,true,5000,500,400);
        reg("math",2,false,5000,300,0);
        reg("kurt",1,true,5000,0);
        reg("tanaka",2,false,5000,350,800);
        reg("nuke",2,false,5000,600,200);
        reg("ness",1,false,5000,800);
        reg("aki",2,false,5000,50,800);
        reg("james",2,true,5000,400,700);
        reg("masachika",1,false,5000,800);
        reg("bin",2,true,5000,400,500);
    }
}
