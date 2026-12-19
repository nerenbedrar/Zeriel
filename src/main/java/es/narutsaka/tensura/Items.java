package es.narutsaka.tensura;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import java.util.*;
public class Items {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NarutsakaTensura.MODID);
    public static final DeferredItem<Item> SKILL_DISC = ITEMS.registerSimpleItem("skill_disc", new Item.Properties().stacksTo(1));
    public static final java.util.Map<String,DeferredItem<Item>> SKILL_ITEMS=new java.util.LinkedHashMap<>();
    static {
        for(String id:new String[]{"neren","nishio","honekushi","sura","nikola","francisco","tsuki","uraume","iraklis","michael","math","kurt","tanaka","nuke","ness","aki","james","masachika","bin"})
            SKILL_ITEMS.put(id,ITEMS.register(id+"_skill",()->new SkillItem(id)));
    }
    public static final DeferredItem<Item> BONE_LANCE = ITEMS.registerSimpleItem("bone_lance", new Item.Properties().stacksTo(1).durability(500));
    public static List<String> discSkills(ItemStack s){
        CustomData d=s.get(DataComponents.CUSTOM_DATA); if(d==null) return List.of();
        CompoundTag t=d.copyTag(); List<String> out=new ArrayList<>();
        for(String k:t.getAllKeys()) if(k.startsWith("skill_")) out.add(t.getString(k));
        return out;
    }
    public static void setDiscSkills(ItemStack s,List<String> skills){
        CompoundTag t=new CompoundTag(); int i=0;
        for(String sk:skills) t.putString("skill_"+(i++),sk);
        s.set(DataComponents.CUSTOM_DATA, CustomData.of(t));
    }
}
