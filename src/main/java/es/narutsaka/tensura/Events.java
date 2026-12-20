package es.narutsaka.tensura;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import net.minecraft.commands.Commands;
import net.neoforged.neoforge.event.entity.living.*;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.projectile.Projectile;
import net.neoforged.neoforge.event.entity.ProjectileImpactEvent;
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
        // Math fiable: comando /mathuse <resultado> (el chat !math sigue como respaldo)
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent ev)->{
            ev.getDispatcher().register(Commands.literal("mathuse")
                .then(Commands.argument("resultado",IntegerArgumentType.integer())
                    .executes(ctx->{ Behaviors.mathAnswerCheck(ctx.getSource().getPlayerOrException(),
                        String.valueOf(IntegerArgumentType.getInteger(ctx,"resultado"))); return 1; })));
        });
        // Kurt espinas X + Tsuki adaptación 1% por golpe + Bin shield espinas
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post ev)->{
            LivingEntity victim=ev.getEntity();
            if(ev.getSource().getEntity() instanceof LivingEntity atk){
                if(toggled(victim,"kurt")) atk.hurt(victim.damageSources().thorns(victim),ev.getNewDamage()*0.5f+5);
                if(has(victim,"bin")) atk.hurt(victim.damageSources().thorns(victim),10);
                // Blattodea: veneno al golpear
                if(Races.isRace(atk,"blattodea","cucaracha_divina"))
                    victim.addEffect(new MobEffectInstance(MobEffects.POISON,100,2));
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
            if(has(ev.getEntity(),"sura")&&!ev.getLevel().isClientSide)
                Behaviors.explodeIceBallNear(ev.getEntity());
        });
        NeoForge.EVENT_BUS.addListener((LivingDeathEvent ev)->{
            // Contadores de evolucion Kuro (notas): Giant Ants a punos, Rimuru, Warden
            if(ev.getSource().getEntity() instanceof Player killer&&!killer.level().isClientSide){
                var deadId=BuiltInRegistries.ENTITY_TYPE.getKey(ev.getEntity().getType());
                String path=deadId==null?"":deadId.getPath();
                String name=ev.getEntity().getName().getString().toLowerCase();
                if(path.equals("giant_ant")&&killer.getMainHandItem().isEmpty()){
                    int n=killer.getPersistentData().getInt("narutsaka_giant_ant_fists")+1;
                    killer.getPersistentData().putInt("narutsaka_giant_ant_fists",n);
                    NarutsakaSkill.msg(killer,"Giant Ants a punos: "+n+"/15 (evolucion Cucaracha)");
                }
                if(path.contains("rimuru")||name.contains("rimuru")){
                    killer.getPersistentData().putInt("narutsaka_killed_rimuru",1);
                    NarutsakaSkill.msg(killer,"Has matado a Rimuru (evolucion Blattodea)");
                }
                if(path.equals("warden")){
                    killer.getPersistentData().putInt("narutsaka_killed_warden",1);
                    NarutsakaSkill.msg(killer,"Has matado al Warden (evolucion Cucaracha Divina)");
                }
            }
            Behaviors.ariDeathRefund(ev.getEntity());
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
            if(m.toLowerCase().startsWith("!math ")||m.toLowerCase().startsWith("math ")){
                Behaviors.mathAnswerCheck(p,m.substring(m.indexOf(' ')+1));
                ev.setCanceled(true);
            } else if(Behaviors.mathAnswer.containsKey(p.getUUID())&&m.matches("-?\\d+")){
                // con ejercicio activo, escribir solo el número también vale
                Behaviors.mathAnswerCheck(p,m);
                ev.setCanceled(true);
            } else if(m.startsWith("!")&&has(p,"nikola")){
                String cmd=m.substring(1);
                if(cmd.startsWith("tp ")||cmd.startsWith("summon ")||cmd.startsWith("give "))
                    p.getServer().getCommands().performPrefixedCommand(
                        p.createCommandSourceStack().withPermission(2),cmd);
                ev.setCanceled(true);
            }
        });
        // Masachika: el controlado/amigo nunca puede dañar a quien usa Brainhair,
        // ni en melee ni con proyectiles u otras fuentes cuyo atacante sea él.
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent ev)->{
            if(ev.getSource().getEntity() instanceof LivingEntity atk
                &&ev.getEntity().getUUID().equals(Behaviors.controllerOf(atk.getUUID())))
                ev.setCanceled(true);
            // Ace: objetivo aceitado recibe +50% de dano 5s
            float mult=Behaviors.oilDamageMultiplier(ev.getEntity());
            if(mult!=1f) ev.setAmount(ev.getAmount()*mult);
        });
        // Grate toggle: para cualquier proyectil que te vaya a dar y lo devuelve mas fuerte
        NeoForge.EVENT_BUS.addListener((ProjectileImpactEvent ev)->{
            Projectile proj=ev.getProjectile();
            if(proj.level().isClientSide) return;
            if(ev.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit
                    &&hit.getEntity() instanceof LivingEntity victim&&toggled(victim,"grate")){
                if(Behaviors.grateReflect(victim,proj)) ev.setCanceled(true);
            }
        });
        // Daemon Essence comida: contador para evolucion Cucaracha Divina
        NeoForge.EVENT_BUS.addListener((LivingEntityUseItemEvent.Finish ev)->{
            if(ev.getEntity() instanceof Player p&&!p.level().isClientSide){
                var id=BuiltInRegistries.ITEM.getKey(ev.getItem().getItem());
                if(id!=null&&id.toString().equals("tensura:daemon_essence")){
                    int n=p.getPersistentData().getInt("narutsaka_daemon_essence_eaten")+1;
                    p.getPersistentData().putInt("narutsaka_daemon_essence_eaten",n);
                    NarutsakaSkill.msg(p,"Daemon Essence comidas: "+n+"/2 (evolucion Cucaracha Divina)");
                }
            }
        });
        // Masachika: controlado sigue y ataca objetivo del dueño (nunca al dueño)
        NeoForge.EVENT_BUS.addListener((net.neoforged.neoforge.event.tick.PlayerTickEvent.Post ev)->{
            Player p=ev.getEntity(); if(p.level().isClientSide) return;
            Behaviors.raceTick(p);
            if(p.tickCount%5!=0) return;
            UUID u=Behaviors.controlled.get(p.getUUID()); if(u==null) return;
            Entity c=((net.minecraft.server.level.ServerLevel)p.level()).getEntity(u);
            if(c instanceof Mob mob){ Behaviors.pacifyTowardsOwner(mob,p.getUUID());
                if(p.tickCount%20==0){ mob.getNavigation().moveTo(p,1.0);
                    LivingEntity t=NarutsakaSkill.target(p,24);
                    if(t!=null&&t!=p&&t!=mob) mob.setTarget(t); } }
        });
    }
}
