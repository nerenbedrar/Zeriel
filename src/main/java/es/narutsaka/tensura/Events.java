package es.narutsaka.tensura;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import io.github.manasmods.tensura.util.EnergyHelper;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.ServerChatEvent;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.arguments.StringArgumentType;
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
    // Ultimo golpe a punos a una arana: victima -> jugador (y cuando).
    // El contador de evolucion no depende solo de la fuente de muerte, que
    // en Tensura a veces no acredita al jugador (nota: no funcionaba).
    static final java.util.Map<java.util.UUID,java.util.UUID> antFistHit=new java.util.HashMap<>();
    static final java.util.Map<java.util.UUID,Long> antFistHitAt=new java.util.HashMap<>();
    /** Nota 18: la evolucion a Cucaracha ahora es matando aranas o aranas
        de cueva a punos (las Giant Ants seguian sin contar). Incluye las
        aranas de Tensura black_spider/knight_spider. */
    static boolean isSpiderForKuro(LivingEntity t){
        var id=BuiltInRegistries.ENTITY_TYPE.getKey(t.getType());
        String path=id==null?"":id.getPath();
        return path.equals("spider")||path.equals("cave_spider")
            ||path.equals("black_spider")||path.equals("knight_spider");
    }
    static boolean has(LivingEntity e,String id){
        return SkillAPI.getSkillsFrom(e).getSkill(
            ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id)).isPresent();
    }
    static boolean toggled(LivingEntity e,String id){
        return SkillAPI.getSkillsFrom(e).getSkill(
            ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,id))
            .map(i->i.isToggled()).orElse(false);
    }
    // Ultimate secreta Zeriel: 64 bloques de cada uno destruidos en un cactus.
    static final java.util.Map<String,String> ZERIEL_OFFERING=new java.util.LinkedHashMap<>();
    static {
        ZERIEL_OFFERING.put("redstone_block","redstone");
        ZERIEL_OFFERING.put("amethyst_block","amatista");
        ZERIEL_OFFERING.put("lapis_block","lapislazuli");
        ZERIEL_OFFERING.put("diamond_block","diamante");
        ZERIEL_OFFERING.put("gold_block","oro");
        ZERIEL_OFFERING.put("netherite_block","netherita");
        ZERIEL_OFFERING.put("iron_block","hierro");
        ZERIEL_OFFERING.put("emerald_block","esmeralda");
        ZERIEL_OFFERING.put("coal_block","carbon");
        ZERIEL_OFFERING.put("copper_block","cobre");
        ZERIEL_OFFERING.put("oxidized_copper","cobre totalmente oxidado");
    }
    /** Cuenta bloques de la ofrenda que tocan un cactus (vanilla los destruye
        acto seguido: el item solo aguanta unos ticks dentro del cactus, no hay
        evento de dano a items). Cada entidad-item cuenta una sola vez. */
    static void zerielCactusScan(Player scanner){
        if(has(scanner,"zeriel")) return;
        if(scanner.getPersistentData().getInt("zeriel_offer_complete")==1) return;
        var box=scanner.getBoundingBox().inflate(24);
        for(ItemEntity item:scanner.level().getEntitiesOfClass(ItemEntity.class,box)){
            if(item.getPersistentData().getBoolean("zeriel_counted")) continue;
            var id=BuiltInRegistries.ITEM.getKey(item.getItem().getItem());
            if(id==null||!id.getNamespace().equals("minecraft")) continue;
            String label=ZERIEL_OFFERING.get(id.getPath());
            if(label==null) continue;
            if(!scanner.level().getBlockState(item.blockPosition()).is(Blocks.CACTUS)) continue;
            item.getPersistentData().putBoolean("zeriel_counted",true);
            // Credito a quien tiro el item si esta en el nivel; si no, a quien escanea.
            Player owner=scanner;
            if(item.getOwner() instanceof Player op) owner=op;
            if(has(owner,"zeriel")||owner.getPersistentData().getInt("zeriel_offer_complete")==1) continue;
            String key="zeriel_offer_"+id.getPath();
            int before=owner.getPersistentData().getInt(key);
            int now=Math.min(64,before+item.getItem().getCount());
            if(now==before) continue;
            owner.getPersistentData().putInt(key,now);
            boolean complete=true;
            for(String k:ZERIEL_OFFERING.keySet())
                if(owner.getPersistentData().getInt("zeriel_offer_"+k)<64){ complete=false; break; }
            if(complete){
                owner.getPersistentData().putInt("zeriel_offer_complete",1);
                NarutsakaSkill.msg(owner,"Algo te observa... Mata a cualquier mob.");
            } else {
                NarutsakaSkill.msg(owner,"Ofrenda al cactus: "+label+" "+now+"/64");
            }
        }
    }

    /** Activa toggles poseidos: all=todas, defensas=solo anulaciones/resistencias
        (si alguna esta apagada enciende todas, si no apaga todas), skill=una sola. */
    static int toggleCmd(Player p,String skill,boolean defensas){
        var list=new java.util.ArrayList<>(SkillAPI.getSkillsFrom(p).getLearnedSkills());
        list.removeIf(i->!i.canBeToggled(p));
        if(defensas) list.removeIf(i->{ String path=i.getSkillId()==null?"":i.getSkillId().getPath();
            return !(path.contains("nullification")||path.contains("resistance")); });
        if(skill!=null) list.removeIf(i->i.getSkillId()==null
            ||!(i.getSkillId().getPath().equals(skill)||i.getSkillId().toString().equals(skill)));
        if(list.isEmpty()){ NarutsakaSkill.msg(p,"Sin skills con toggle para eso"); return 0; }
        boolean turnOn=!defensas||list.stream().anyMatch(i->!i.isToggled());
        int n=0;
        for(var i:list){ if(i.isToggled()!=turnOn){ i.setToggled(turnOn);
            try{ if(turnOn) i.onToggleOn(p); else i.onToggleOff(p); }catch(Throwable ignored){}
            n++; } }
        NarutsakaSkill.msg(p,(turnOn?"Toggles activados: ":"Toggles desactivados: ")+n+"/"+list.size());
        return n;
    }
    public static void register(){
        // Math fiable: comando /mathuse <resultado> (el chat !math sigue como respaldo)
        NeoForge.EVENT_BUS.addListener((RegisterCommandsEvent ev)->{
            ev.getDispatcher().register(Commands.literal("mathuse")
                .then(Commands.argument("resultado",IntegerArgumentType.integer())
                    .executes(ctx->{ Behaviors.mathAnswerCheck(ctx.getSource().getPlayerOrException(),
                        String.valueOf(IntegerArgumentType.getInteger(ctx,"resultado"))); return 1; })));
            // Comandos toggle (Izan 2027-01-01, con Aquarius): /toggleskill all,
            // /toggleskill <skill> y /toggleskill defensas (anulaciones+resistencias).
            ev.getDispatcher().register(Commands.literal("toggleskill")
                .then(Commands.literal("all").executes(ctx->toggleCmd(ctx.getSource().getPlayerOrException(),null,false)))
                .then(Commands.literal("defensas").executes(ctx->toggleCmd(ctx.getSource().getPlayerOrException(),null,true)))
                .then(Commands.argument("skill",StringArgumentType.word())
                    .executes(ctx->toggleCmd(ctx.getSource().getPlayerOrException(),
                        StringArgumentType.getString(ctx,"skill"),false))));
        });
        // Kurt espinas X + Tsuki adaptación 1% por golpe + Bin shield espinas
        NeoForge.EVENT_BUS.addListener((LivingDamageEvent.Post ev)->{
            LivingEntity victim=ev.getEntity();
            if(isSpiderForKuro(victim)&&ev.getSource().getEntity() instanceof Player fist
                    &&fist.getMainHandItem().isEmpty()&&!fist.level().isClientSide){
                antFistHit.put(victim.getUUID(),fist.getUUID());
                antFistHitAt.put(victim.getUUID(),fist.level().getGameTime());
            }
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
            Behaviors.zerielSilenced.remove(ev.getEntity().getUUID());
            ev.getEntity().getPersistentData().putBoolean("zeriel_silenced",false);
            // Masachika: lo que matan tus controlados te da el 10% de su EP
            if(ev.getSource().getEntity() instanceof LivingEntity killerMob
                    &&!killerMob.level().isClientSide){
                java.util.UUID ownerId=Behaviors.controllerOf(killerMob.getUUID());
                if(ownerId!=null&&killerMob.level() instanceof net.minecraft.server.level.ServerLevel sl
                        &&sl.getEntity(ownerId) instanceof Player owner){
                    double gain=EnergyHelper.getEPGain(owner,ev.getEntity())*0.10;
                    if(gain<=0) gain=EnergyHelper.getMaxEP(ev.getEntity())*0.10;
                    if(gain>0){ EnergyHelper.increaseMaxEP(owner,gain);
                        NarutsakaSkill.msg(owner,"Brainhair: tu controlado ha matado a "
                            +ev.getEntity().getName().getString()+" (+"+(long)gain+" EP, 10%)"); }
                }
            }
            // Contadores de evolucion Kuro (notas): aranas a punos, Rimuru, Warden
            if(!ev.getEntity().level().isClientSide){
                var deadId=BuiltInRegistries.ENTITY_TYPE.getKey(ev.getEntity().getType());
                String path=deadId==null?"":deadId.getPath();
                String name=ev.getEntity().getName().getString().toLowerCase();
                // Arana a punos: cuenta si la fuente de muerte eres tu con
                // la mano principal vacia, o si tu ultimo golpe a punos fue
                // hace menos de 10s aunque Tensura acredite la muerte a otra cosa.
                Player killer=ev.getSource().getEntity() instanceof Player kp?kp:null;
                if(isSpiderForKuro(ev.getEntity())){
                    java.util.UUID fistId=antFistHit.remove(ev.getEntity().getUUID());
                    Long fistAt=antFistHitAt.remove(ev.getEntity().getUUID());
                    Player fistPlayer=null;
                    if(fistId!=null&&fistAt!=null
                            &&ev.getEntity().level().getGameTime()-fistAt<=200
                            &&ev.getEntity().level() instanceof net.minecraft.server.level.ServerLevel sl2
                            &&sl2.getEntity(fistId) instanceof Player fp) fistPlayer=fp;
                    Player counter=(killer!=null&&killer.getMainHandItem().isEmpty())?killer:fistPlayer;
                    if(counter!=null){
                        // Se conserva el progreso antiguo de Giant Ants si lo habia.
                        int n=Math.max(counter.getPersistentData().getInt("narutsaka_spider_fists"),
                            counter.getPersistentData().getInt("narutsaka_giant_ant_fists"))+1;
                        counter.getPersistentData().putInt("narutsaka_spider_fists",n);
                        // Silencio al matar aranas (1.6.13): contador y logica iguales, sin texto.
                    }
                }
                if(killer!=null){
                // Ultimate secreta Zeriel: ofrenda completa + matar cualquier mob = desbloqueo automatico
                if(!(ev.getEntity() instanceof Player)
                        &&killer.getPersistentData().getInt("zeriel_offer_complete")==1
                        &&!has(killer,"zeriel")){
                    var zs=SkillAPI.getSkillRegistry().get(
                        ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"zeriel"));
                    if(zs!=null){ SkillAPI.getSkillsFrom(killer).learnSkill(zs);
                        NarutsakaSkill.msg(killer,"Ultimate Skill Zeriel desbloqueada"); }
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
            // Zeriel (1.6.7): el fulminado no puede hacer dano hasta morir
            Entity atkEnt=ev.getSource().getEntity();
            Entity dirEnt=ev.getSource().getDirectEntity();
            if((atkEnt!=null&&(Behaviors.zerielSilenced.contains(atkEnt.getUUID())
                    ||atkEnt.getPersistentData().getBoolean("zeriel_silenced")))
                ||(dirEnt!=null&&dirEnt!=atkEnt
                    &&(Behaviors.zerielSilenced.contains(dirEnt.getUUID())
                    ||dirEnt.getPersistentData().getBoolean("zeriel_silenced")))){
                ev.setCanceled(true); return;
            }
            if(ev.getSource().getEntity() instanceof LivingEntity atk
                &&(ev.getEntity().getUUID().equals(Behaviors.controllerOf(atk.getUUID()))
                    // entre controlados del mismo Masachika no se pueden pegar
                    ||Behaviors.sameController(atk.getUUID(),ev.getEntity().getUUID())))
                ev.setCanceled(true);
            // Ace: objetivo aceitado recibe +50% de dano 5s
            float mult=Behaviors.oilDamageMultiplier(ev.getEntity());
            if(mult!=1f) ev.setAmount(ev.getAmount()*mult);
        });
        // Aki balas de hierro, Ace aceite + Black Flame, Grate devuelve proyectiles
        NeoForge.EVENT_BUS.addListener((ProjectileImpactEvent ev)->{
            Projectile proj=ev.getProjectile();
            if(proj.level().isClientSide) return;
            // Aki: minibloque de hierro
            Entity akiHit=ev.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult ehr
                ?ehr.getEntity():null;
            if(Behaviors.akiBulletImpact(proj,akiHit)){ ev.setCanceled(true); return; }
            // Ace: Black Flame prende el aceite (tambien cualquier proyectil en llamas)
            String projPath=BuiltInRegistries.ENTITY_TYPE.getKey(proj.getType())==null?""
                :BuiltInRegistries.ENTITY_TYPE.getKey(proj.getType()).getPath();
            if(projPath.contains("black_flame")||proj.getClass().getSimpleName().contains("BlackFlame")
                    ||proj.isOnFire()){
                LivingEntity src=proj.getOwner() instanceof LivingEntity le?le:null;
                Behaviors.igniteOilNear(proj.level(),proj.blockPosition(),3,src);
            }
            if(ev.getRayTraceResult() instanceof net.minecraft.world.phys.EntityHitResult hit
                    &&hit.getEntity() instanceof LivingEntity victim&&toggled(victim,"grate")){
                if(Behaviors.grateReflect(victim,proj)) ev.setCanceled(true);
            }
        });
        // Ace: la zona de aceite se prende con mechero o carga ignea (nota 24:
        // fuego de cualquier tipo; el resto se detecta en tickOil/proyectiles)
        NeoForge.EVENT_BUS.addListener((PlayerInteractEvent.RightClickBlock ev)->{
            if(ev.getLevel().isClientSide) return;
            if(!ev.getItemStack().is(net.minecraft.world.item.Items.FLINT_AND_STEEL)
                &&!ev.getItemStack().is(net.minecraft.world.item.Items.FIRE_CHARGE)) return;
            var pos=ev.getPos();
            int lit=Behaviors.igniteOilNear(ev.getLevel(),pos,2,ev.getEntity());
            if(lit==0) lit=Behaviors.igniteOilNear(ev.getLevel(),pos.above(),2,ev.getEntity());
            if(lit>0){
                ev.getItemStack().hurtAndBreak(1,ev.getEntity(),
                    ev.getHand()==net.minecraft.world.InteractionHand.MAIN_HAND
                        ?net.minecraft.world.entity.EquipmentSlot.MAINHAND
                        :net.minecraft.world.entity.EquipmentSlot.OFFHAND);
                ev.setCanceled(true);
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
            zerielCactusScan(p);
            if(p.tickCount%5!=0) return;
            java.util.Set<UUID> mine=Behaviors.controlled.get(p.getUUID());
            if(mine==null||mine.isEmpty()) return;
            mine.removeIf(u->{
                Entity c=((net.minecraft.server.level.ServerLevel)p.level()).getEntity(u);
                return !(c instanceof Mob mob)||!mob.isAlive();
            });
            for(UUID u:new java.util.ArrayList<>(mine)){
                Entity c=((net.minecraft.server.level.ServerLevel)p.level()).getEntity(u);
                if(!(c instanceof Mob mob)) continue;
                Behaviors.pacifyTowardsOwner(mob,p.getUUID());
                // entre controlados no se pegan: fuera objetivo si es de los tuyos
                if(mob.getTarget()!=null&&Behaviors.sameController(mob.getUUID(),mob.getTarget().getUUID()))
                    mob.setTarget(null);
                if(p.tickCount%20==0){ mob.getNavigation().moveTo(p,1.0);
                    LivingEntity t=NarutsakaSkill.target(p,24);
                    if(t!=null&&t!=p&&t!=mob
                            &&!Behaviors.sameController(mob.getUUID(),t.getUUID()))
                        mob.setTarget(t); }
            }
        });
    }
}
