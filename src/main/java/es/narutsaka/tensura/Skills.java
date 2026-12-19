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
        reg("neren",3,true,8000,500,200,100);
        reg("nishio",1,false,6000,1500);
        reg("honekushi",2,true,9000,800,300);
        reg("sura",2,false,7000,400,600);
        reg("nikola",1,false,10000,1000);
        reg("francisco",2,false,5000,700,400);
        reg("tsuki",1,true,12000,0);
        reg("uraume",4,false,8000,300,300,900,1200);
        reg("iraklis",6,true,15000,1500,600,500,800,600,3000);
        reg("michael",2,true,9000,500,400);
        reg("math",2,false,7000,300,0);
        reg("kurt",1,true,5000,0);
        reg("tanaka",2,false,6000,350,1000);
        reg("nuke",2,false,8000,600,200);
        reg("ness",1,false,9000,2000);
        reg("aki",2,false,6000,50,800);
        reg("james",2,true,5000,400,700);
        reg("masachika",1,false,7000,900);
        reg("bin",2,true,6000,400,500);
    }
}
