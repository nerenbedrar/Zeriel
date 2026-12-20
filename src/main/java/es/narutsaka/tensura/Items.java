package es.narutsaka.tensura;
import net.minecraft.core.component.DataComponents;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.CustomData;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.CreativeModeTab;
import java.util.*;
public class Items {
    public static final DeferredRegister.Items ITEMS = DeferredRegister.createItems(NarutsakaTensura.MODID);
    public static final DeferredItem<Item> SKILL_DISC = ITEMS.registerSimpleItem("skill_disc", new Item.Properties().stacksTo(1));
    public static final java.util.Map<String,DeferredItem<Item>> SKILL_ITEMS=new java.util.LinkedHashMap<>();
    static {
        // Item para darse cada skill (click derecho). Ultimate Kuro sin item a proposito:
        // solo se consigue evolucionando a Blattodea con Chosen One activado (nota de Izan).
        for(String id:Skills.UNIQUE_IDS)
            SKILL_ITEMS.put(id,ITEMS.register(id+"_skill",()->new SkillItem(id)));
        for(String id:Skills.EMPTY_ULTIMATE)
            SKILL_ITEMS.put(id,ITEMS.register(id+"_skill",()->new SkillItem(id)));
    }
    public static final DeferredItem<Item> BONE_LANCE = ITEMS.registerSimpleItem("bone_lance", new Item.Properties().stacksTo(1).durability(500));
    public static final DeferredRegister<CreativeModeTab> TABS =
        DeferredRegister.create(Registries.CREATIVE_MODE_TAB,NarutsakaTensura.MODID);
    public static final net.neoforged.neoforge.registries.DeferredHolder<CreativeModeTab,CreativeModeTab> TAB =
        TABS.register("narutsaka",()->CreativeModeTab.builder()
            .title(Component.translatable("itemGroup.narutsaka_tensura"))
            .icon(()->new ItemStack(SKILL_ITEMS.get("neren").get()))
            .displayItems((params,out)->{ SKILL_ITEMS.values().forEach(i->out.accept(i.get()));
                out.accept(SKILL_DISC.get()); out.accept(BONE_LANCE.get()); })
            .build());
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
