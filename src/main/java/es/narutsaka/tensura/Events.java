package es.narutsaka.tensura;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import java.util.*;
public class Events {
    static boolean has(LivingEntity e,String id){
        return SkillAPI.getSkillsFrom(e).getSkill(
            ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id)).isPresent();
    }
    static boolean toggled(LivingEntity e,String id){
        return SkillAPI.getSkillsFrom(e).getSkill(
            ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id))
            .map(i->i.isToggled()).orElse(false);
    }
    public static void register(){
        // Kurt espinas X + Tsuki adaptación 1% por golpe + Bin shield espinas
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post ev)->{
            LivingEntity victim=ev.getEntity();
            if(ev.getSource().getEntity() instanceof LivingEntity atk){
                if(toggled(victim,"kurt")) atk.hurt(victim.damageSources().thorns(victim),ev.getNewDamage()*0.5f+5);
                if(has(victim,"bin")) atk.hurt(victim.damageSources().thorns(victim),10);
            }
            if(toggled(victim,"tsuki"))
                SkillAPI.getSkillsFrom(victim).getLearnedSkills().forEach(i->i.addMasteryPoint(victim,10)); // 1% de 1000
        });
        // Nishio: equipar disco (click derecho con disco) aprende; morir rompe disco y olvida
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickItem ev)->{
            ItemStack s=ev.getItemStack();
            if(s.is(Items.SKILL_DISC.get())&&!ev.getLevel().isClientSide){
                for(String id:Items.discSkills(s)){
                    var skill=SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id));
                    if(skill!=null) SkillAPI.getSkillsFrom(ev.getEntity()).learnSkill(skill);
                }
                NarutsakaSkill.msg(ev.getEntity(),"Skills del disco equipadas");
            }
            // Honekushi lanza de huesos: 350 daño al objetivo apuntado
            if(s.is(Items.BONE_LANCE.get())&&!ev.getLevel().isClientSide){
                LivingEntity t=NarutsakaSkill.target(ev.getEntity(),6);
                if(t!=null) t.hurt(ev.getEntity().damageSources().mobAttack(ev.getEntity()),350);
            }
            // Uraume bola de hielo + Sura: click con Sura cerca de hielo packed explota diámetro 15
            if(has(ev.getEntity(),"sura")&&!ev.getLevel().isClientSide){
                var pos=NarutsakaSkill.blockTarget(ev.getEntity(),20).getBlockPos();
                if(ev.getLevel().getBlockState(pos).is(net.minecraft.world.level.block.Blocks.PACKED_ICE))
                    ev.getLevel().explode(ev.getEntity(),pos.getX(),pos.getY(),pos.getZ(),7.5f,
                        net.minecraft.world.level.Level.ExplosionInteraction.MOB);
            }
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent ev)->{
            if(ev.getEntity() instanceof Player p){
                for(ItemStack s:p.getInventory().items) if(s.is(Items.SKILL_DISC.get())){
                    for(String id:Items.discSkills(s)){
                        var skill=SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id));
                        if(skill!=null) SkillAPI.getSkillsFrom(p).forgetSkill(skill);
                    }
                    s.setCount(0);
                }
            }
        });
        // Nikola comandos y Math respuesta por chat con !
        NeoForge.EVENT_BUS.addListener((ServerChatEvent ev)->{
            String m=ev.getMessage().getString().trim();
            Player p=ev.getPlayer();
            if(m.startsWith("!math ")){
                String ans=Behaviors.mathAnswer.remove(p.getUUID());
                if(ans!=null&&ans.equals(m.substring(6).trim())){
                    SkillAPI.getSkillsFrom(p).getSkill(ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"math"))
                    .ifPresent(inst->{ int n=inst.getOrCreateTag().getInt("copy_count");
                        for(int k=0;k<n;k++){ String id=inst.getOrCreateTag().getString("copy_"+k);
                            var sk=SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id));
                            if(sk!=null) SkillAPI.getSkillsFrom(p).learnSkill(sk); }
                        NarutsakaSkill.msg(p,"Math correcto: skills copiadas activas"); });
                } else NarutsakaSkill.msg(p,"Math incorrecto");
                ev.setCanceled(true);
            } else if(m.startsWith("!")&&has(p,"nikola")){
                String cmd=m.substring(1);
                if(cmd.startsWith("tp ")||cmd.startsWith("summon ")||cmd.startsWith("give "))
                    p.getServer().getCommands().performPrefixedCommand(
                        p.createCommandSourceStack().withPermission(2),cmd);
                ev.setCanceled(true);
            }
        });
        // Masachika: controlado sigue y ataca objetivo del dueño
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.PlayerTickEvent.Post ev)->{
            Player p=ev.getEntity(); if(p.level().isClientSide||p.tickCount%20!=0) return;
            UUID u=Behaviors.controlled.get(p.getUUID()); if(u==null) return;
            Entity c=((net.minecraft.server.level.ServerLevel)p.level()).getEntity(u);
            if(c instanceof Mob mob){ mob.getNavigation().moveTo(p,1.0);
                LivingEntity t=NarutsakaSkill.target(p,24); if(t!=null) mob.setTarget(t); }
        });
    }
}
