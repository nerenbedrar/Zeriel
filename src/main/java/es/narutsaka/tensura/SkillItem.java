package es.narutsaka.tensura;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResultHolder;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
/** Ítem para darse una skill: click derecho la aprende. */
public class SkillItem extends Item {
    public final String skillId;
    public SkillItem(String skillId){ super(new Item.Properties().stacksTo(1)); this.skillId=skillId; }
    @Override public void appendHoverText(ItemStack stack,Item.TooltipContext ctx,
            java.util.List<Component> lines,net.minecraft.world.item.TooltipFlag flag){
        // Descripción entera, envuelta en líneas cortas para que no se corte en pantalla
        String desc=net.minecraft.network.chat.Component.translatable(
            "narutsaka_tensura.skill."+skillId+".description").getString();
        for(String part:desc.split("\n")){
            StringBuilder line=new StringBuilder();
            for(String w:part.split(" ")){
                if(line.length()+w.length()+1>42){ lines.add(Component.literal(line.toString())); line=new StringBuilder(); }
                if(line.length()>0) line.append(' ');
                line.append(w);
            }
            if(line.length()>0) lines.add(Component.literal(line.toString()));
        }
        lines.add(Component.translatable("narutsaka_tensura.item.use"));
    }
    @Override public InteractionResultHolder<ItemStack> use(Level level,Player player,InteractionHand hand){
        ItemStack stack=player.getItemInHand(hand);
        if(!level.isClientSide){
            var skill=SkillAPI.getSkillRegistry().get(ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,skillId));
            if(skill!=null && SkillAPI.getSkillsFrom(player).learnSkill(skill)){
                player.displayClientMessage(Component.literal("Skill aprendida: "+skillId),true);
                if(!player.isCreative()) stack.shrink(1);
            } else player.displayClientMessage(Component.literal("Ya tienes esta skill"),true);
        }
        return InteractionResultHolder.sidedSuccess(stack,level.isClientSide);
    }
}
