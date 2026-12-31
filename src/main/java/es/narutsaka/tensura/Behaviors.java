package es.narutsaka.tensura;
import io.github.manasmods.manascore.skill.api.*;
import io.github.manasmods.tensura.util.EnergyHelper;
import io.github.manasmods.tensura.damage.TensuraDamageHelper;
import io.github.manasmods.tensura.damage.TensuraDamageSource;
import io.github.manasmods.tensura.damage.TensuraDamageTypes;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.*;
import net.minecraft.world.entity.*;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.monster.Monster;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.*;
import net.minecraft.world.item.*;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.entity.NeutralMob;
import net.minecraft.world.entity.TamableAnimal;
import net.minecraft.world.entity.npc.Villager;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.level.block.BonemealableBlock;
import net.minecraft.core.component.DataComponents;
import net.minecraft.world.phys.Vec3;
import java.util.*;
/** Comportamientos. Aproximaciones jugables documentadas en README. */
public class Behaviors {
    static final Random R=new Random();
    // estado en memoria (se pierde al reiniciar servidor, documentado)
    static final Map<UUID,List<UUID>> clones=new HashMap<>(), bovified=new HashMap<>();
    static final Map<UUID,Long> nukeMarks=new HashMap<>(), cerberoUntil=new HashMap<>();
    static final Map<UUID,String> mathAnswer=new HashMap<>();
    static final Map<UUID,SimpleContainer> storages=new HashMap<>();
    static final Map<UUID,Set<UUID>> controlled=new HashMap<>(); // dueño (Masachika) -> mobs controlados/amigos
    /** Dueño de un mob controlado por Brainhair, o null si no está controlado. */
    static UUID controllerOf(UUID mob){ for(var en:controlled.entrySet()) if(en.getValue().contains(mob)) return en.getKey(); return null; }
    static boolean sameController(UUID a,UUID b){
        UUID ca=controllerOf(a); return ca!=null&&ca.equals(controllerOf(b));
    }
    // Aki: balas minibloque de hierro (proyectil -> dano) y dueno
    static final Map<UUID,Float> akiShots=new HashMap<>();
    static final Map<UUID,UUID> akiShotOwner=new HashMap<>();
    /** Un controlado/amigo de Masachika jamás tiene a su dueño como objetivo ni como agresor recordado. */
    static void pacifyTowardsOwner(Mob m,UUID owner){
        if(m.getTarget()!=null&&m.getTarget().getUUID().equals(owner)) m.setTarget(null);
        if(m.getLastHurtByMob()!=null&&m.getLastHurtByMob().getUUID().equals(owner)) m.setLastHurtByMob(null);
    }
    static final Map<UUID,String> nukeNames=new HashMap<>();
    // Centros de bolas de hielo de Uraume (dimensión + posición), para la interacción con Sura.
    static final Set<String> iceBalls=Collections.synchronizedSet(new HashSet<>());
    // Cooldowns forzados por nosotros (el de la instancia no se estaba aplicando entre ataques)
    static final Map<String,Long> cooldownUntil=new HashMap<>();
    static final Map<UUID,Long> globalCooldownUntil=new HashMap<>();
    static final Map<String,Long> toggleUntil=new HashMap<>();
    static final Map<UUID,Double> cerberoBaseEP=new HashMap<>();
    // --- Notas del espacio (Ace/Ari/Drew/Grate/Ultimate Kuro), estado en memoria ---
    static final Map<UUID,Long> oiledUntil=new HashMap<>();          // Ace: objetivo aceitado (+dano)
    static final Map<String,Long> oilBlocks=new HashMap<>();          // Ace: suelo de aceite dim|x|y|z -> caduca
    static final Map<UUID,UUID> ariTamed=new HashMap<>();             // Ari: insecto -> dueno
    static final Map<UUID,Float> ariSummoned=new HashMap<>();         // Ari: insecto invocado -> vida a devolver
    static final Map<UUID,Long> pacifiedUntil=new HashMap<>();        // Ultimate Kuro Set1
    static final Map<UUID,UUID> pacifiedOwner=new HashMap<>();
    static final Map<UUID,Long> radioactiveUntil=new HashMap<>();     // Ultimate Kuro Set2
    static final Map<UUID,List<ItemStack>> drewQueue=new HashMap<>(); // Drew: cola de nutrientes
    static final Map<UUID,List<String>> nullificationsGranted=new HashMap<>(); // Ultimate Kuro toggle
    static final Map<UUID,UUID> kuniLethal=new HashMap<>(); // Kuni: infectado -> dueño (virus letal)

    public static void toggle(NarutsakaSkill s,ManasSkillInstance i,LivingEntity e,boolean on){
        String key=e.getUUID()+":"+s.id;
        if(on&&s.toggleDurationTicks()>0){ toggleUntil.put(key,e.level().getGameTime()+s.toggleDurationTicks());
            NarutsakaSkill.msg(e,s.id+": buff activo "+(s.toggleDurationTicks()/20)+"s"); }
        else toggleUntil.remove(key);
        switch(s.id){
            case "honekushi" -> { if(on){ e.addEffect(new MobEffectInstance(MobEffects.REGENERATION,1220,4,false,false,true));
                    healReal(e); NarutsakaSkill.msg(e,"Honekushi: regeneración activa 60s"); }
                else e.removeEffect(MobEffects.REGENERATION); }
            case "neren" -> setFlight(e,on);
            case "michael" -> attr(e,net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,"michael_speed",on?7.0:0,
                    net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
            case "bin" -> { applyBinArmor(e,on);
                NarutsakaSkill.msg(e,on?"Bin: piel-armadura +60 (sin armadura puesta)":"Bin: piel-armadura desactivada"); }
            case "iraklis" -> { setFlight(e,on);
                if(e instanceof ServerPlayer sp) com.santiago.soulcommander.server.SoulManager.syncAlcmion(sp);
                attr(e,net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,"iraklis_armor",on?30:0,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
                attr(e,net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS,"iraklis_tough",on?15:0,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE); }
            case "ace" -> NarutsakaSkill.msg(e,on?"Ace: la comida que sostengas se cocina sola":"Ace: cocina automatica apagada");
            case "ari" -> { if(on) tameInsects(e);
                NarutsakaSkill.msg(e,on?"Ari: insectos cercanos domesticados":"Ari: domesticacion apagada"); }
            case "drew" -> NarutsakaSkill.msg(e,on?"Drew: cultivos creciendo a lo loco a 40 bloques":"Drew: crecimiento apagado");
            case "grate" -> NarutsakaSkill.msg(e,on?"Grate: paras y devuelves proyectiles":"Grate: devolucion apagada");
            case "kuro_ultimate" -> setAllNullifications(e,on);
            case "zeriel" -> zerielCreative(e,on);
            default -> {}
        }
    }
    /** Cura de verdad: 5% de la vida máxima por segundo (mínimo 4), sin depender solo de heal(). */
    static void healReal(LivingEntity e){
        if(e.getHealth()>=e.getMaxHealth()) return;
        float amount=Math.max(4f,e.getMaxHealth()*0.05f);
        e.setHealth(Math.min(e.getMaxHealth(),e.getHealth()+amount));
    }
    static void applyBinArmor(LivingEntity e,boolean on){
        boolean noArmor=e.getItemBySlot(EquipmentSlot.HEAD).isEmpty()&&e.getItemBySlot(EquipmentSlot.CHEST).isEmpty()
            &&e.getItemBySlot(EquipmentSlot.LEGS).isEmpty()&&e.getItemBySlot(EquipmentSlot.FEET).isEmpty();
        attr(e,net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,"bin_skin",on&&noArmor?60:0,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
        attr(e,net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS,"bin_tough",on&&noArmor?30:0,
            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
    }
    static void setFlight(LivingEntity e,boolean on){
        if(e instanceof Player p){ p.getAbilities().mayfly=on||p.isCreative(); if(!on) p.getAbilities().flying=false; p.onUpdateAbilities(); }
    }
    static void attr(LivingEntity e,net.minecraft.core.Holder<net.minecraft.world.entity.ai.attributes.Attribute> a,String name,double v,
                     net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation op){
        var in=e.getAttribute(a); if(in==null) return;
        var id=ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,name);
        in.removeModifier(id);
        if(v!=0) in.addOrReplacePermanentModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(id,v,op));
    }
    public static void tick(NarutsakaSkill s,ManasSkillInstance i,LivingEntity e){
        if(e.tickCount%20!=0) return;
        // Buffs potentes con duración: al caducar se apaga el toggle de verdad
        String tkey=e.getUUID()+":"+s.id;
        if(i.isToggled()&&toggleUntil.containsKey(tkey)&&e.level().getGameTime()>=toggleUntil.get(tkey)){
            toggleUntil.remove(tkey); i.setToggled(false); toggle(s,i,e,false);
            NarutsakaSkill.msg(e,s.id+": buff terminado");
        }
        boolean on=i.isToggled();
        switch(s.id){
            case "neren" -> { setFlight(e,true);
                if(on){ BlockPos p=e.blockPosition().below();
                    if(e.level().getBlockState(p).isAir()||e.level().getBlockState(p).is(Blocks.WATER))
                        e.level().setBlockAndUpdate(p,Blocks.FROSTED_ICE.defaultBlockState()); } }
            case "honekushi" -> { if(on){ // cura directa proporcional + efecto, cada segundo durante el toggle
                    e.addEffect(new MobEffectInstance(MobEffects.REGENERATION,60,4,false,false,true));
                    healReal(e); } }
            case "tsuki" -> { if(on) adapt(e); }
            case "kurt" -> { if(on){ e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,40,4,false,false)); } }
            case "james" -> { if(on){ e.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,40,0,false,false));
                NarutsakaSkill.around(e,3).forEach(t->t.addEffect(new MobEffectInstance(MobEffects.POISON,60,1))); } }
            case "iraklis" -> { if(on){ e.getActiveEffects().stream()
                    .filter(x->x.getEffect().value().getCategory()==MobEffectCategory.HARMFUL).toList()
                    .forEach(x->e.removeEffect(x.getEffect()));
                attr(e,net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,"iraklis_armor",30,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
                attr(e,net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,"iraklis_speed",0.33,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
                setFlight(e,true);
                if(e.isInWater()||e.isInLava()) e.setDeltaMovement(e.getDeltaMovement().x,0.08,e.getDeltaMovement().z);
            } else { attr(e,net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,"iraklis_armor",0,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
                attr(e,net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED,"iraklis_speed",0,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL); } }
            case "bin" -> applyBinArmor(e,on);
            case "sura" -> { /* gas pasivo en press */ }
            case "ace" -> { if(on) cookHeld(e); tickOil(e); }
            case "ari" -> { if(on){ tameInsects(e); ariFollow(e); } }
            case "drew" -> { if(on) drewGrow(e); drewEatQueue(e); }
            case "grate" -> { /* proyectiles en Events (ProjectileImpactEvent) */ }
            case "kuro_ultimate" -> { if(on) setAllNullifications(e,true); tickRadioactive(e); tickPacified(e); }
            case "zeriel" -> { zerielPassive(e); if(on) zerielCreative(e,true); }
            default -> {}
        }
        if(s.id.equals("kuni")) tickKuniLethal(e);
        // marcas Nuke
        if(s.id.equals("nuke")) checkNuke(e);
        if(s.id.equals("iraklis")&&cerberoUntil.getOrDefault(e.getUUID(),0L)<e.level().getGameTime()
                &&cerberoUntil.containsKey(e.getUUID())){
            cerberoUntil.remove(e.getUUID());
            Double base=cerberoBaseEP.remove(e.getUUID());
            if(base!=null&&base>0) EnergyHelper.setBaseMaxEP(e,base); // EP temporal: vuelve a su valor
            e.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,600,9));
            e.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SLOWDOWN,600,4));
            NarutsakaSkill.msg(e,"Cerbero terminó: fatiga X");
        }
    }
    static void adapt(LivingEntity e){
        // 1% por golpe se aplica en Events; aquí mastery pasiva lenta
        SkillAPI.getSkillsFrom(e).getLearnedSkills().forEach(inst->{
            if(inst.getMastery()<1000) inst.addMasteryPoint(e,0.01);
        });
    }
    static void checkNuke(LivingEntity owner){
        long now=owner.level().getGameTime();
        nukeMarks.entrySet().removeIf(en->{
            Entity t=((ServerLevel)owner.level()).getEntity(en.getKey());
            if(en.getValue()>now){
                if(t instanceof LivingEntity le){ long secs=(en.getValue()-now)/20;
                    le.setCustomName(net.minecraft.network.chat.Component.literal(
                        "\u2622 "+(secs/60)+":"+String.format("%02d",secs%60)));
                    le.setCustomNameVisible(true); le.setGlowingTag(true);
                    if(secs<=10) particles(le,ParticleTypes.FLAME,10,0.5);
                    NarutsakaSkill.msg(owner,"Nuke: "+le.getName().getString()+" explota en "+secs+"s");
                }
                return false;
            }
            if(t!=null) nukeExplode(owner,t);
            nukeNames.remove(en.getKey());
            return true;
        });
    }
    /** Explosión Nuke: 210 de daño inicial, mínimo 80% (168) en el área, nunca daña al dueño. */
    static void nukeExplode(LivingEntity owner,Entity center){
        owner.level().explode(owner,center.getX(),center.getY(),center.getZ(),6,Level.ExplosionInteraction.MOB);
        for(LivingEntity x:owner.level().getEntitiesOfClass(LivingEntity.class,
                center.getBoundingBox().inflate(12),y->y!=owner&&y.isAlive())){
            double dist=x.distanceTo(center);
            float dmg=(float)Math.max(210*0.8,210*(1-dist/60.0));
            if(x==center) dmg=210;
            x.hurt(owner.damageSources().explosion(owner,owner),dmg);
        }
        particles(center,ParticleTypes.EXPLOSION_EMITTER,3,1);
    }
    public static void press(NarutsakaSkill s,ManasSkillInstance i,LivingEntity e,int mode){
        if(mode<1) mode=1;
        // Skills vacias: no hacen nada todavia (sin coste, sin cooldown, sin mastery)
        if(Skills.EMPTY.contains(s.id)){
            NarutsakaSkill.msg(e,s.id+": sin efectos todavia, pendiente de las notas del espacio");
            return;
        }
        long now=e.level().getGameTime();
        String ckey=e.getUUID()+":"+s.id+":"+mode;
        long ready=Math.max(cooldownUntil.getOrDefault(ckey,0L),globalCooldownUntil.getOrDefault(e.getUUID(),0L));
        if(now<ready){ NarutsakaSkill.msg(e,"Cooldown: "+((ready-now)/20+1)+"s"); return; }
        if(!s.pay(e,i,mode)) return;
        cooldownUntil.put(ckey,now+s.cooldownTicks(mode));
        globalCooldownUntil.put(e.getUUID(),now+5); // minimo entre ataques de cualquier skill
        // OJO: setCoolDown(segundos, modo): la unidad es SEGUNDOS, no ticks
        // (BlackFlameSkill de Tensura pasa ballCooldown=1). Pasar ticks hacia
        // que el sniper de Aki marcara 30s+ y Ari pareciera lentisima.
        // Nuestro mapa interno si va en ticks. 0,1s (Math Set3) se muestra 0.
        i.setCoolDown(s.cooldownTicks(mode)>=20?(s.cooldownTicks(mode)+19)/20:0,mode-1);
        s.addMasteryPoint(i,e);
        boolean[] effect={true}; // si queda false: cooldown de 1s y reembolso
        LivingEntity t=NarutsakaSkill.target(e,32);
        switch(s.id){
            case "neren" -> {
                if(mode==1){ // clon usando Body Double del mod como base
                    var bd=SkillAPI.getSkillRegistry().get(ResourceLocation.fromNamespaceAndPath("tensura","body_double"));
                    Entity clone=null;
                    if(bd!=null){
                        var inst=SkillAPI.getSkillsFrom(e).getSkill(bd)
                            .orElseGet(()->bd.createDefaultInstance());
                        clone=io.github.manasmods.tensura.ability.skill.extra.BodyDoubleSkill.summonClone(
                            inst,e,e.level(),1.0,1.0,e.position().add(1,0,0));
                    }
                    if(clone==null){ var z=new net.minecraft.world.entity.monster.Zombie(e.level());
                        z.moveTo(e.getX()+1,e.getY(),e.getZ()); z.setCustomName(e.getName());
                        z.setPersistenceRequired(); e.level().addFreshEntity(z); clone=z; }
                    clones.computeIfAbsent(e.getUUID(),k->new ArrayList<>()).add(clone.getUUID());
                    particles(e,ParticleTypes.SNOWFLAKE,40,1);
                } else if(mode==2){ // cambio de cuerpo con clon
                    List<UUID> list=clones.getOrDefault(e.getUUID(),List.of());
                    boolean swapped=false;
                    for(UUID u:list){ Entity c=((ServerLevel)e.level()).getEntity(u);
                        if(c!=null){ Vec3 a=e.position(),b=c.position(); e.teleportTo(b.x,b.y,b.z); c.teleportTo(a.x,a.y,a.z); swapped=true; break; } }
                    if(!swapped){ effect[0]=false; NarutsakaSkill.msg(e,"Neren: no tienes clon para cambiar de cuerpo"); }
                } else if(e instanceof ServerPlayer p){ // storage 540 (10 páginas de 54, ver README)
                    SimpleContainer c=storages.computeIfAbsent(p.getUUID(),k->new SimpleContainer(540));
                    p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,pl)->
                        net.minecraft.world.inventory.ChestMenu.sixRows(id,inv,new PageContainer(c,0)),
                        net.minecraft.network.chat.Component.literal("Interdimensional Storage 540")));
                }
            }
            case "nishio" -> { if(t!=null) effect[0]=stealToDisc(e,t);
                else { effect[0]=false; NarutsakaSkill.msg(e,"Apunta a un mob con skills"); } }
            case "honekushi" -> {
                if(mode==1&&e instanceof Player p){ ItemStack bone=new ItemStack(Items.BONE_LANCE.get());
                    bone.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Lanza de huesos (350)"));
                    p.getInventory().add(bone); }
                else if(t!=null) t.heal(t.getMaxHealth());
                else { effect[0]=false; NarutsakaSkill.msg(e,"Honekushi: apunta a quien curar"); }
            }
            case "sura" -> {
                // Interacción Sura-Uraume: gas/butano contra la bola de hielo = explosión diámetro 15.
                if(explodeIceBallNear(e)){ NarutsakaSkill.msg(e,"Sura + bola de hielo de Uraume: ¡explosión!"); break; }
                if(mode==1){ e.setDeltaMovement(e.getLookAngle().scale(1.2).add(0,0.4,0));
                    gasCloud(e,false); }
                else { gasCloud(e,true);
                    if(t!=null){ t.setRemainingFireTicks(100); t.hurt(e.damageSources().onFire(),12); } }
            }
            case "nikola" -> { if(e instanceof ServerPlayer p){ setFlight(e,true); openNikolaScreen(p); }
                else effect[0]=false; }
            case "francisco" -> {
                if(mode==1){ int n=0; for(LivingEntity a:NarutsakaSkill.around(e,16)) if(a instanceof Animal||a instanceof net.minecraft.world.entity.animal.WaterAnimal||a instanceof net.minecraft.world.entity.npc.Villager){
                    bovified.computeIfAbsent(e.getUUID(),k->new ArrayList<>()).add(a.getUUID());
                    attr(a,net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,"bovify",a.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)*40,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE); n++; }
                    if(n==0) effect[0]=false;
                    NarutsakaSkill.msg(e,"Bovificados: "+n); }
                else if(t!=null&&!bovified.getOrDefault(e.getUUID(),List.of()).isEmpty()){
                    for(UUID u:bovified.getOrDefault(e.getUUID(),List.of())){
                    Entity a=((ServerLevel)e.level()).getEntity(u);
                    if(a instanceof Mob m){ m.setTarget(t); m.setDeltaMovement(t.position().subtract(m.position()).normalize().scale(1.2)); } } }
                else { effect[0]=false; NarutsakaSkill.msg(e,"Francisco: apunta a un enemigo con bovificados listos"); }
            }
            case "uraume" -> {
                if(mode==1){ beamParticles(e,ParticleTypes.SPLASH); beamParticles(e,ParticleTypes.BUBBLE);
                    if(t!=null){ t.hurt(e.damageSources().drown(),10); t.setDeltaMovement(e.getLookAngle().scale(1.5));
                        particles(t,ParticleTypes.SPLASH,60,1); } else effect[0]=false; }
                else if(mode==2){ beamParticles(e,ParticleTypes.SNOWFLAKE);
                    if(t!=null){ t.hurt(e.damageSources().freeze(),18); t.setTicksFrozen(200);
                        particles(t,ParticleTypes.SNOWFLAKE,80,1); } else effect[0]=false; }
                else if(mode==3){ for(int k=0;k<40;k++){ var arrow=new Arrow(e.level(),e,e.getMainHandItem(),null);
                    arrow.moveTo(e.getX()+(R.nextDouble()-0.5)*16,e.getY()+12,e.getZ()+(R.nextDouble()-0.5)*16);
                    arrow.setDeltaMovement(0,-1.5,0); arrow.setBaseDamage(8); e.level().addFreshEntity(arrow); }
                    if(e.level() instanceof ServerLevel sl) for(int k=0;k<120;k++)
                        sl.sendParticles(ParticleTypes.SNOWFLAKE,e.getX()+(R.nextDouble()-0.5)*16,e.getY()+10,e.getZ()+(R.nextDouble()-0.5)*16,1,0,-0.5,0,0.2); }
                else { var pos=NarutsakaSkill.blockTarget(e,20).getBlockPos();
                    particles(e,ParticleTypes.SNOWFLAKE,60,2);
                    for(int x=-2;x<=2;x++)for(int y=0;y<=3;y++)for(int z=-2;z<=2;z++)
                        if(x*x+z*z<=5) e.level().setBlockAndUpdate(pos.offset(x,y,z),Blocks.PACKED_ICE.defaultBlockState());
                    iceBalls.add(e.level().dimension().location()+"|"+pos.getX()+"|"+(pos.getY()+1)+"|"+pos.getZ());
                    NarutsakaSkill.msg(e,"Bola de hielo: si Sura la ataca con gas/butano explota (diámetro 15)"); }
            }
            case "iraklis" -> {
                switch(mode){
                    case 1 -> { e.addEffect(new MobEffectInstance(MobEffects.REGENERATION,400,3));
                        Entity dragon=null;
                        for(String id:new String[]{"iceandfire:fire_dragon","iceandfire:ice_dragon","iceandfire:lightning_dragon"}){
                            var type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE
                                .getOptional(ResourceLocation.parse(id));
                            if(type.isPresent()){ dragon=type.get().create(e.level()); break; }
                        }
                        if(dragon==null) dragon=new net.minecraft.world.entity.boss.enderdragon.EnderDragon(EntityType.ENDER_DRAGON,e.level());
                        dragon.moveTo(e.getX(),e.getY()+5,e.getZ()); e.level().addFreshEntity(dragon);
                        NarutsakaSkill.msg(e,"Hidra: dragón invocado"); }
                    case 2,5 -> beam(e,25);
                    case 3 -> { var pos=NarutsakaSkill.blockTarget(e,8).getBlockPos();
                        for(int x=-1;x<=1;x++)for(int y=-1;y<=1;y++)for(int z=0;z<8;z++)
                            e.level().destroyBlock(pos.offset(x,y,z).relative(e.getDirection(),z),true,e); }
                    case 4 -> { if(t!=null){ t.hurt(e.damageSources().mobAttack(e),2);
                        if(R.nextDouble()<0.10) stealRandom(e,t); } else effect[0]=false; }
                    case 6 -> { if(!cerberoBaseEP.containsKey(e.getUUID()))
                            cerberoBaseEP.put(e.getUUID(),EnergyHelper.getBaseMaxEP(e));
                        EnergyHelper.multiplyMaxEP(e,8);
                        cerberoUntil.put(e.getUUID(),e.level().getGameTime()+3600);
                        NarutsakaSkill.msg(e,"Cerbero: EP x8 temporal durante 3 min, luego fatiga X"); }
                }
            }
            case "michael" -> {
                if(mode==1){ if(t!=null){ float hp=t.getHealth();
                    boolean killed=t.hurt(e.damageSources().mobAttack(e),30)&&(!t.isAlive()||hp<=30);
                    if(hp<=30&&t.isAlive()) t.kill(); // la patada remata: se convierte en tesoro
                    if(killed||hp<=30) michaelDrops(e,t);
                    else NarutsakaSkill.msg(e,"Michael: la patada solo convierte si mata"); }
                    else { effect[0]=false; NarutsakaSkill.msg(e,"Michael: apunta a un enemigo"); } }
                else { Vec3 look=e.getLookAngle();
                    Vec3 dir=new Vec3(look.x,0,look.z).normalize(); // dash horizontal, misma Y
                    Vec3 start=e.position();
                    for(int k=1;k<=10;k++){ Vec3 p=start.add(dir.scale(k));
                        e.teleportTo(p.x,start.y,p.z); }
                    e.setDeltaMovement(e.getDeltaMovement().x,0,e.getDeltaMovement().z);
                    NarutsakaSkill.around(e,4).forEach(x->x.hurt(e.damageSources().mobAttack(e),20)); }
            }
            case "math" -> {
                CompoundTag tag=i.getOrCreateTag();
                if(mode==1){ if(t!=null){ var skills=SkillAPI.getSkillsFrom(t).getLearnedSkills();
                    int n=0; for(var inst:skills){ if(n>=5)break;
                        String sid=inst.getSkillId().toString();
                        if(sid.equals("narutsaka_tensura:math")) continue;
                        // Nota 23: Math NO copia resistencias ni anulaciones.
                        String path=inst.getSkillId().getPath();
                        if(path.contains("resistance")||path.contains("nullification")) continue;
                        tag.putString("copy_"+n++,sid); }
                    tag.putInt("copy_count",n); tag.remove("math_unlocked"); tag.remove("math_unlocked_until");
                    if(n==0){ effect[0]=false;
                        NarutsakaSkill.msg(e,"Math: ese mob no tiene skills copiables (las resistencias/anulaciones no se copian)"); }
                    else NarutsakaSkill.msg(e,"Math: usaras estas "+n+" skills: "+mathCopiedNames(tag)
                        +" (Set2 Use: ejercicio; Set3: usarlas a la vez durante 50s)");
                    } else { effect[0]=false; NarutsakaSkill.msg(e,"Math: apunta a un mob con skills"); } }
                else if(mode==2){ int n=tag.getInt("copy_count");
                    if(n<=0){ effect[0]=false; NarutsakaSkill.msg(e,"Math: primero usa Copy (Set1) sobre un mob con skills"); }
                    else { int diff=n<=2?20:n<=4?60:120;
                    int a=2+R.nextInt(diff),b=2+R.nextInt(diff);
                    mathAnswer.put(e.getUUID(),String.valueOf(a+b));
                    tag.putInt("math_answer",a+b); tag.putLong("math_until",e.level().getGameTime()+6000);
                    if(e instanceof ServerPlayer p) openMathScreen(p,tag,n,a,b); } }
                else { // Set3: usar las 5 copiadas de ataque a la vez desde el slot de Math, sin aprenderlas
                    effect[0]=mathUseAll(e,i,tag);
                }
            }
            case "tanaka" -> {
                if(mode==1) NarutsakaSkill.around(e,10).forEach(x->x.setDeltaMovement(e.getLookAngle().scale(2).add(0,0.6,0)));
                else { if(e.level() instanceof ServerLevel sl) sl.setWeatherParameters(0,6000,true,true);
                    NarutsakaSkill.around(e,24).stream().filter(x->x instanceof Monster).limit(8).forEach(x->{
                        var bolt=new LightningBolt(EntityType.LIGHTNING_BOLT,e.level());
                        bolt.moveTo(x.getX(),x.getY(),x.getZ()); e.level().addFreshEntity(bolt); }); }
            }
            case "nuke" -> {
                if(mode==1){ if(t!=null){ nukeMarks.put(t.getUUID(),e.level().getGameTime()+6000);
                    nukeNames.put(t.getUUID(),t.getName().getString());
                    t.setCustomName(net.minecraft.network.chat.Component.literal("\u2622 5:00"));
                    t.setCustomNameVisible(true); t.setGlowingTag(true);
                    NarutsakaSkill.msg(e,"Contador 5 min puesto sobre "+t.getName().getString()); }
                    else { effect[0]=false; NarutsakaSkill.msg(e,"Nuke: apunta a un enemigo"); } }
                else { if(nukeMarks.isEmpty()) effect[0]=false;
                    nukeMarks.keySet().forEach(u->{ Entity x=((ServerLevel)e.level()).getEntity(u);
                    if(x!=null) nukeExplode(e,x); });
                    nukeMarks.clear(); nukeNames.clear(); }
            }
            case "ness" -> { if(t!=null) effect[0]=nessSteal(e,t);
                else { effect[0]=false; NarutsakaSkill.msg(e,"Ness: apunta a un mob"); } }
            case "aki" -> {
                // Balas como minibloques de hierro (nota de Izan), no flechas.
                if(mode==1){ for(int k=0;k<5;k++) shootIronBullet(e,6,3.2f,k); }
                else { shootIronBullet(e,60,5.5f,0);
                    beamParticles(e,ParticleTypes.CRIT);
                    NarutsakaSkill.msg(e,"Aki: disparo potente (minibloque de hierro)"); }
            }
            case "james" -> {
                if(mode==1){ if(t!=null){ tentacleLine(e,t);
                    t.teleportTo(e.getX()+e.getLookAngle().x*2,e.getY(),e.getZ()+e.getLookAngle().z*2);
                    t.addEffect(new MobEffectInstance(MobEffects.POISON,100,2));
                    particles(t,ParticleTypes.ITEM_SLIME,50,1); }
                    else { effect[0]=false; NarutsakaSkill.msg(e,"James: apunta a un enemigo"); } }
                else { particles(e,ParticleTypes.ITEM_SLIME,120,4);
                    NarutsakaSkill.around(e,8).forEach(x->{ x.addEffect(new MobEffectInstance(MobEffects.POISON,200,3));
                        tentacleLine(e,x); }); }
            }
            case "masachika" -> { effect[0]=masachikaControl(e,t); }
            case "bin" -> {
                if(mode==1) e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,200,4));
                else if(t!=null) t.hurt(e.damageSources().magic(),90);
                else { effect[0]=false; NarutsakaSkill.msg(e,"Bin: apunta a un enemigo"); }
            }
            case "tsuki" -> { adapt(e); particles(e,ParticleTypes.ENCHANT,60,1);
                NarutsakaSkill.msg(e,"Adaptación: mastery subiendo con los golpes"); }
            case "kurt" -> { e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,200,4));
                particles(e,ParticleTypes.CRIT,40,1); NarutsakaSkill.msg(e,"Kurt: resistencia y espinas X"); }
            case "ace" -> {
                if(mode==1){ if(t!=null){ t.hurt(e.damageSources().mobAttack(e),8);
                        oiledUntil.put(t.getUUID(),e.level().getGameTime()+100); // 5s recibiendo mas dano
                        particles(t,ParticleTypes.FALLING_WATER,40,0.6);
                        NarutsakaSkill.msg(e,"Ace: "+t.getName().getString()+" aceitado 5s (recibe +50% dano)");
                    } else { effect[0]=false; NarutsakaSkill.msg(e,"Ace: apunta a un enemigo"); } }
                else effect[0]=oilFloor(e)>0;
            }
            case "ari" -> effect[0]=ariSummon(e);
            case "drew" -> {
                if(mode==1){ if(t!=null&&e.distanceTo(t)<=20){ t.hurt(e.damageSources().mobAttack(e),10);
                        Vec3 pull=e.position().subtract(t.position()).normalize().scale(1.6);
                        t.setDeltaMovement(pull.x,0.45,pull.z); t.hurtMarked=true;
                        particles(t,ParticleTypes.HAPPY_VILLAGER,40,1);
                        NarutsakaSkill.msg(e,"Drew: latigo beanstalk, "+t.getName().getString()+" atraido");
                    } else { effect[0]=false; NarutsakaSkill.msg(e,"Drew: apunta a un enemigo a 20 bloques o menos"); } }
                else effect[0]=drewNutrients(e);
            }
            case "grate" -> {
                if(t!=null){ float self=e.getMaxHealth()*(0.10f+R.nextFloat()*0.10f); // 10-20% de su vida
                    e.setHealth(Math.max(1f,e.getHealth()-self));
                    float dmg=t.getMaxHealth()*(0.30f+R.nextFloat()*0.30f);          // 30-60% vida maxima objetivo
                    beamParticles(e,ParticleTypes.CRIT);
                    t.hurt(e.damageSources().mobAttack(e),dmg);
                    NarutsakaSkill.msg(e,"Grate: disparo colateral ("+(int)dmg+" de dano, te cuesta "+(int)self+" de vida)");
                } else { effect[0]=false; NarutsakaSkill.msg(e,"Grate: apunta a un enemigo"); }
            }
            case "kuni" -> effect[0]=kuniVirus(e,t,mode);
            case "zeriel" -> effect[0]=zerielMode(e,t,mode);
            case "kuro_ultimate" -> {
                if(mode==1){ int n=pacifyHostiles(e);
                    NarutsakaSkill.msg(e,"Kuro: cucaracha amiga, "+n+" hostiles pacificados (jefes no)"); }
                else { radioactiveUntil.put(e.getUUID(),e.level().getGameTime()+200); // 10s
                    NarutsakaSkill.msg(e,"Kuro: radioactividad 10s, nube de 30 bloques"); }
            }
            default -> NarutsakaSkill.msg(e,s.id+" modo "+mode);
        }
        if(!effect[0]){
            // Sin efecto: cooldown de 1s (nota de Izan) y reembolso de magiculas.
            cooldownUntil.put(ckey,now+20);
            i.setCoolDown(1,mode-1); // 1 segundo (la unidad de setCoolDown)
            double cost=s.getMagiculeCost(e,i,mode-1);
            if(cost>0) EnergyHelper.gainMagicule(e,cost,EnergyHelper.GainType.NONE);
        }
    }
    /** Kuni (1.6.12, Izan): 3 virus. 1 Corrosivo: corroe bloques en
     *  5x5x5 alrededor del bloque apuntado (no bedrock/irrompibles).
     *  2 Veneno: veneno II 10s al objetivo y cercanos. 3 Letal: infecta
     *  al objetivo; cada segundo pierde 540 de magiculas MAXIMAS hasta
     *  llegar a 0, y entonces muere. */
    static boolean kuniVirus(LivingEntity e,LivingEntity t,int mode){
        if(mode==1){
            var pos=NarutsakaSkill.blockTarget(e,20).getBlockPos();
            int n=0;
            for(int x=-2;x<=2;x++)for(int y=-2;y<=2;y++)for(int z=-2;z<=2;z++){
                var bp=pos.offset(x,y,z); var st=e.level().getBlockState(bp);
                if(st.isAir()||st.getDestroySpeed(e.level(),bp)<0) continue;
                e.level().destroyBlock(bp,false,e); n++;
            }
            particles(e,ParticleTypes.ITEM_SLIME,80,2);
            NarutsakaSkill.msg(e,"Kuni: virus corrosivo, "+n+" bloques corroídos");
            return n>0;
        }
        if(t==null){ NarutsakaSkill.msg(e,"Kuni: apunta a un enemigo"); return false; }
        if(mode==2){
            t.addEffect(new MobEffectInstance(MobEffects.POISON,200,1));
            NarutsakaSkill.around(t,4).forEach(x->x.addEffect(new MobEffectInstance(MobEffects.POISON,200,1)));
            particles(t,ParticleTypes.ITEM_SLIME,60,1);
            NarutsakaSkill.msg(e,"Kuni: virus venenoso sobre "+t.getName().getString()+" y cercanos");
            return true;
        }
        kuniLethal.put(t.getUUID(),e.getUUID());
        t.setGlowingTag(true);
        particles(t,ParticleTypes.ITEM_SLIME,80,1);
        NarutsakaSkill.msg(e,"Kuni: virus letal en "+t.getName().getString()
            +": -540 magiculas maximas/s hasta 0");
        return true;
    }
    static void tickKuniLethal(LivingEntity owner){
        kuniLethal.entrySet().removeIf(en->{
            if(!en.getValue().equals(owner.getUUID())) return false;
            Entity x=((ServerLevel)owner.level()).getEntity(en.getKey());
            if(!(x instanceof LivingEntity le)||!le.isAlive()) return true;
            double max=EnergyHelper.getMaxMagicule(le);
            double next=Math.max(0,max-540);
            EnergyHelper.setMaxMagicule(le,next);
            var ex=io.github.manasmods.tensura.storage.TensuraStorages.getExistenceFrom(le);
            if(ex!=null&&ex.getMagicule()>next){ ex.setMagicule(next); ex.markDirty(); }
            particles(le,ParticleTypes.ITEM_SLIME,20,0.6);
            if(next<=0){
                le.hurt(owner.damageSources().magic(),Float.MAX_VALUE/4);
                if(le.isAlive()) le.kill();
                NarutsakaSkill.msg(owner,"Kuni: virus letal completo, "+le.getName().getString()+" sin magiculas");
                return true;
            }
            return false;
        });
    }
    /** Masachika Brainhair: controla al objetivo. Un jefe solo si su EP es
        como maximo 1,5 veces el tuyo. Varios controlados a la vez: no pueden
        pegarse entre ellos ni a ti, y lo que maten te da el 10% de su EP. */
    static boolean masachikaControl(LivingEntity e,LivingEntity t){
        if(!(t instanceof Mob m)){ NarutsakaSkill.msg(e,"Masachika: apunta a un mob"); return false; }
        if(isBoss(m)){
            double mine=EnergyHelper.getMaxEP(e), theirs=EnergyHelper.getMaxEP(m);
            if(theirs>mine*1.5){
                NarutsakaSkill.msg(e,"Masachika: jefe demasiado fuerte para controlarlo (su EP "
                    +(long)theirs+" > 1,5x el tuyo "+(long)mine+")");
                return false;
            }
        }
        controlled.computeIfAbsent(e.getUUID(),k->new HashSet<>()).add(m.getUUID());
        m.setTarget(null); m.setLastHurtByMob(null);
        if(m instanceof net.minecraft.world.entity.TamableAnimal ta&&e instanceof Player pl){
            ta.setTame(true,true); ta.setOwnerUUID(pl.getUUID()); }
        NarutsakaSkill.msg(e,"Brainhair: controlas a "+m.getName().getString()
            +" (te sigue, ataca tu objetivo, no puede atacarte ni a tus otros controlados; sus kills te dan 10% EP)");
        return true;
    }
    /** Math Set3: dispara a la vez el modo de ataque de las skills copiadas,
        desde el slot de Math y sin aprenderlas. Requiere haber resuelto el
        ejercicio de Set2 Use con la copia actual. */
    /** Nombres legibles de las skills copiadas por Math (nota 23: decir cuales usaras). */
    static String mathCopiedNames(CompoundTag tag){
        List<String> names=new ArrayList<>();
        int n=tag.getInt("copy_count");
        for(int k=0;k<n;k++){
            String id=tag.getString("copy_"+k); if(id.isEmpty()) continue;
            var sk=SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id));
            names.add(sk!=null?sk.getName().getString():id);
        }
        return String.join(", ",names);
    }
    static boolean mathUseAll(LivingEntity e,ManasSkillInstance mathInst,CompoundTag tag){
        int n=tag.getInt("copy_count");
        if(n<=0){ NarutsakaSkill.msg(e,"Math: primero Copy (Set1) sobre un mob con skills"); return false; }
        // Nota 23: el desbloqueo dura 50s; Set3 tiene 0,1s de cooldown en ese tiempo.
        if(!tag.getBoolean("math_unlocked")||e.level().getGameTime()>tag.getLong("math_unlocked_until")){
            tag.remove("math_unlocked");
            NarutsakaSkill.msg(e,"Math: resuelve antes el ejercicio de Set2 Use (/mathuse <resultado>); el desbloqueo dura 50s. Usaras: "+mathCopiedNames(tag));
            return false;
        }
        int fired=0;
        for(int k=0;k<n;k++){
            String id=tag.getString("copy_"+k); if(id.isEmpty()) continue;
            if(id.equals("narutsaka_tensura:math")) continue;
            var sk=SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id));
            if(sk==null) continue;
            if(sk instanceof NarutsakaSkill ns&&Skills.EMPTY.contains(ns.id)) continue;
            try{
                // Instancia temporal: se usa sin aprenderla. Modo 0 = primer
                // modo de ataque de esa skill.
                ManasSkillInstance tmp=sk.createDefaultInstance();
                tmp.onPressed(e,0,0);
                fired++;
            }catch(Throwable ignored){}
        }
        if(fired==0){ NarutsakaSkill.msg(e,"Math: ninguna copiada se puede usar asi"); return false; }
        particles(e,ParticleTypes.ENCHANT,80,2);
        long left=Math.max(0,(tag.getLong("math_unlocked_until")-e.level().getGameTime())/20);
        NarutsakaSkill.msg(e,"Math: usando a la vez ["+mathCopiedNames(tag)+"] ("+fired+" disparadas, quedan "+left+"s de desbloqueo)");
        return true;
    }
    /** Aki: bala como minibloque de hierro. Proyectil lanzable con el item
        bloque de hierro, rapido y sin gravedad; el dano se aplica al impactar
        en Events (ProjectileImpactEvent). */
    static void shootIronBullet(LivingEntity e,float dmg,float speed,int spreadIndex){
        var bullet=new net.minecraft.world.entity.projectile.Snowball(e.level(),e);
        bullet.setItem(new ItemStack(net.minecraft.world.item.Items.IRON_BLOCK));
        float yaw=e.getYRot()+(spreadIndex-2)*1.5f;
        bullet.shootFromRotation(e,e.getXRot(),yaw,0,speed,0.4f);
        bullet.setNoGravity(true);
        akiShots.put(bullet.getUUID(),dmg);
        akiShotOwner.put(bullet.getUUID(),e.getUUID());
        e.level().addFreshEntity(bullet);
        particles(e,ParticleTypes.CRIT,6,0.3);
    }
    /** Impacto de bala de Aki: aplica su dano. true si era una bala de Aki. */
    public static boolean akiBulletImpact(net.minecraft.world.entity.projectile.Projectile proj,Entity hit){
        Float dmg=akiShots.remove(proj.getUUID());
        UUID ownerId=akiShotOwner.remove(proj.getUUID());
        if(dmg==null) return false;
        if(hit instanceof LivingEntity victim&&!victim.getUUID().equals(ownerId)){
            Entity owner=ownerId==null?null:((ServerLevel)proj.level()).getEntity(ownerId);
            LivingEntity src=owner instanceof LivingEntity le?le:null;
            victim.hurt(src!=null?victim.damageSources().mobAttack(src)
                :victim.damageSources().generic(),dmg);
            particles(victim,ParticleTypes.CRIT,20,0.5);
        }
        proj.discard();
        return true;
    }
    /** Busca una bola de hielo de Uraume en la línea de mira (o cerca) y la hace explotar: diámetro 15. */
    static boolean explodeIceBallNear(LivingEntity e){
        Vec3 from=e.getEyePosition(), dir=e.getLookAngle();
        // 1) bolas registradas por Uraume
        for(String key:new ArrayList<>(iceBalls)){
            String[] parts=key.split("\\|");
            if(parts.length!=4||!parts[0].equals(e.level().dimension().location().toString())) continue;
            Vec3 c=new Vec3(Integer.parseInt(parts[1])+0.5,Integer.parseInt(parts[2])+0.5,Integer.parseInt(parts[3])+0.5);
            Vec3 rel=c.subtract(from); double along=rel.dot(dir);
            double perp=rel.subtract(dir.scale(Math.max(0,along))).length();
            if((along>0&&along<40&&perp<4)||e.position().distanceTo(c)<8){
                iceBalls.remove(key);
                e.level().explode(e,c.x,c.y,c.z,7.5f,Level.ExplosionInteraction.MOB);
                return true;
            }
        }
        // 2) respaldo: cualquier packed ice en la línea de mira (bolas de antes de reiniciar)
        var hit=NarutsakaSkill.blockTarget(e,40); BlockPos pos=hit.getBlockPos();
        if(e.level().getBlockState(pos).is(Blocks.PACKED_ICE)){
            e.level().explode(e,pos.getX()+0.5,pos.getY()+0.5,pos.getZ()+0.5,7.5f,Level.ExplosionInteraction.MOB);
            return true;
        }
        return false;
    }
    /** Respuesta de Math (comando /mathuse o chat !math): al acertar desbloquea
        las copiadas en el slot de Math, SIN aprenderlas (nota de Izan).
        Set3 las usa todas a la vez. */
    public static void mathAnswerCheck(Player p,String given){
        var opt=SkillAPI.getSkillsFrom(p).getSkill(ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"math"));
        if(opt.isEmpty()){ NarutsakaSkill.msg(p,"Math: no tienes la skill Math"); return; }
        var inst=opt.get(); CompoundTag tag=inst.getOrCreateTag();
        String expected=mathAnswer.get(p.getUUID());
        if(expected==null&&tag.contains("math_answer")) expected=String.valueOf(tag.getInt("math_answer"));
        if(expected==null){ p.displayClientMessage(net.minecraft.network.chat.Component.literal(
            "Math: no hay ejercicio activo. Usa Math Set2 (Use) primero."),false); return; }
        if(!expected.equals(given.trim())){
            p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                "Math incorrecto, inténtalo otra vez con /mathuse <resultado>"),false); return; }
        mathAnswer.remove(p.getUUID()); tag.remove("math_answer");
        int n=tag.getInt("copy_count");
        tag.putBoolean("math_unlocked",true);
        tag.putLong("math_unlocked_until",p.level().getGameTime()+1000); // 50s (nota 23)
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
            "Math correcto: usaras estas skills: "+mathCopiedNames(tag)
            +"\nDesbloqueadas 50s en el slot de Math (sin aprenderlas). Set3 las usa todas a la vez, cooldown 0,1s."),false);
    }
    static void particles(Entity e,net.minecraft.core.particles.ParticleOptions p,int n,double spread){
        if(e.level() instanceof ServerLevel sl)
            sl.sendParticles(p,e.getX(),e.getY()+1,e.getZ(),n,spread,1,spread,0.1);
    }
    static void beamParticles(LivingEntity e,net.minecraft.core.particles.ParticleOptions p){
        if(e.level() instanceof ServerLevel sl) for(int k=1;k<32;k++){
            Vec3 v=e.getEyePosition().add(e.getLookAngle().scale(k));
            sl.sendParticles(p,v.x,v.y,v.z,3,0.2,0.2,0.2,0); }
    }
    static void tentacleLine(LivingEntity e,LivingEntity t){
        if(e.level() instanceof ServerLevel sl){
            Vec3 a=e.getEyePosition(), b=t.getEyePosition();
            for(int k=0;k<=30;k++){ Vec3 v=a.lerp(b,k/30.0);
                sl.sendParticles(ParticleTypes.ITEM_SLIME,v.x,v.y+Math.sin(k)*0.2,v.z,2,0.1,0.1,0.1,0); }
        }
    }
    static void shoot(LivingEntity e,double dmg,float speed){
        var arrow=new Arrow(e.level(),e,new ItemStack(net.minecraft.world.item.Items.ARROW),null);
        arrow.shootFromRotation(e,e.getXRot(),e.getYRot(),0,speed,1); arrow.setBaseDamage(dmg);
        e.level().addFreshEntity(arrow);
    }
    static void beam(LivingEntity e,float dmg){
        LivingEntity t=NarutsakaSkill.target(e,32);
        if(e.level() instanceof ServerLevel sl) for(int k=1;k<32;k++){
            Vec3 p=e.getEyePosition().add(e.getLookAngle().scale(k));
            sl.sendParticles(ParticleTypes.END_ROD,p.x,p.y,p.z,2,0,0,0,0); }
        if(t!=null) t.hurt(e.damageSources().magic(),dmg);
    }
    static void gasCloud(LivingEntity e,boolean butane){
        var cloud=new AreaEffectCloud(e.level(),e.getX(),e.getY(),e.getZ());
        cloud.setRadius(4); cloud.setDuration(200);
        cloud.addEffect(new MobEffectInstance(butane?MobEffects.HARM:MobEffects.POISON,60,1));
        e.level().addFreshEntity(cloud);
        // explosión si hay fuego cerca
        for(BlockPos p:BlockPos.betweenClosed(e.blockPosition().offset(-4,-2,-4),e.blockPosition().offset(4,2,4)))
            if(e.level().getBlockState(p).is(Blocks.FIRE)||e.level().getBlockState(p).is(Blocks.LAVA)){
                e.level().explode(e,e.getX(),e.getY(),e.getZ(),4,Level.ExplosionInteraction.MOB); break; }
    }
    static boolean stealToDisc(LivingEntity e,LivingEntity t){
        var skills=SkillAPI.getSkillsFrom(t).getLearnedSkills();
        if(skills.isEmpty()){ NarutsakaSkill.msg(e,"Ese mob no tiene skills"); return false; }
        List<String> ids=new ArrayList<>();
        skills.forEach(inst->{ ids.add(inst.getSkillId().toString());
            SkillAPI.getSkillsFrom(t).forgetSkill(inst.getSkill()); });
        ItemStack disc=new ItemStack(Items.SKILL_DISC.get());
        Items.setDiscSkills(disc,ids);
        disc.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
            net.minecraft.network.chat.Component.literal("Disco de skills ("+ids.size()+")"));
        if(e instanceof Player p) p.getInventory().add(disc); else e.spawnAtLocation(disc);
        NarutsakaSkill.msg(e,"Skills robadas al disco: "+ids.size());
        return true;
    }
    static void stealRandom(LivingEntity e,LivingEntity t){
        var skills=new ArrayList<>(SkillAPI.getSkillsFrom(t).getLearnedSkills());
        if(skills.isEmpty()) return;
        var inst=skills.get(R.nextInt(skills.size()));
        SkillAPI.getSkillsFrom(e).learnSkill(inst.getSkill());
        SkillAPI.getSkillsFrom(t).forgetSkill(inst.getSkill());
        NarutsakaSkill.msg(e,"Skill robada: "+inst.getSkillId());
    }
    static boolean nessSteal(LivingEntity e,LivingEntity t){
        // Requisito según entidad y tipo: cambia por mob concreto y categoría.
        String type=net.minecraft.core.registries.BuiltInRegistries.ENTITY_TYPE.getKey(t.getType()).toString();
        int pick=Math.floorMod((type+t.getUUID()).hashCode(),6);
        boolean ok; String req;
        switch(pick){
            case 0 -> { ok=e.level().isNight(); req="de noche"; }
            case 1 -> { ok=!e.level().isNight(); req="de día"; }
            case 2 -> { // bloque/mineral en bruto exacto: valen solo estos, listados todos con nombre e ID
                String[] ids={"minecraft:raw_iron","minecraft:raw_copper","minecraft:raw_gold","tensura:raw_silver","tensura:magic_ore_shard"};
                ok=hasItemId(e,ids);
                req="llevar en el inventario 1 de estos minerales en bruto exactos (vale cualquiera): "+itemList(ids); }
            case 3 -> { ok=hasItem(e,st->st.is(net.minecraft.world.item.Items.DIAMOND));
                req="llevar en el inventario exactamente: "+itemList("minecraft:diamond")+" (no vale bloque de diamante ni herramientas de diamante)"; }
            case 4 -> { ok=t.getHealth()<t.getMaxHealth()/2;
                req="que "+t.getName().getString()+" esté a menos de media vida (ahora "+(int)t.getHealth()+"/"+(int)t.getMaxHealth()+", necesita bajar de "+(int)(t.getMaxHealth()/2)+")"; }
            default -> { ok=e.isInWater()||t.isInWater(); req="estar en el agua (tú o el mob)"; }
        }
        if(t instanceof Monster && pick==1){ ok=e.level().isNight(); req="de noche (es un monstruo)"; }
        if(t instanceof Animal && pick==0){ ok=!e.level().isNight(); req="de día (es un animal)"; }
        if(!ok){ NarutsakaSkill.msg(e,"Requisito Ness para "+t.getName().getString()+": "+req); return false; }
        var stolen=new ArrayList<>(SkillAPI.getSkillsFrom(t).getLearnedSkills());
        if(stolen.isEmpty()){ NarutsakaSkill.msg(e,"Ness: "+t.getName().getString()+" no tiene skills"); return false; }
        stolen.forEach(inst->{
            SkillAPI.getSkillsFrom(e).learnSkill(inst.getSkill());
            SkillAPI.getSkillsFrom(e).getSkill(inst.getSkill()).ifPresent(x->x.setMastery(1000));
            SkillAPI.getSkillsFrom(t).forgetSkill(inst.getSkill()); // robo real: el otro las pierde
        });
        NarutsakaSkill.msg(e,"Ness: robadas "+stolen.size()+" skills (mastereadas), el objetivo las ha perdido");
        return true;
    }
    static boolean hasItem(LivingEntity e,java.util.function.Predicate<ItemStack> pred){
        return e instanceof Player p&&p.getInventory().items.stream().anyMatch(pred);
    }
    /** ¿Lleva en el inventario alguno de estos ítems exactos por ID? */
    static boolean hasItemId(LivingEntity e,String... ids){
        return hasItem(e,st->{ var key=net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem());
            for(String id:ids) if(key!=null&&key.toString().equals(id)) return true; return false; });
    }
    /** Lista "Nombre exacto (mod:id), ..." solo de los ítems que existen en el pack. */
    static String itemList(String... ids){
        var out=new ArrayList<String>();
        for(String id:ids) net.minecraft.core.registries.BuiltInRegistries.ITEM
            .getOptional(ResourceLocation.parse(id))
            .ifPresent(it->out.add(new ItemStack(it).getHoverName().getString()+" ("+id+")"));
        return String.join(", ",out);
    }
    static Item itemById(String... ids){
        for(String id:ids){ var it=net.minecraft.core.registries.BuiltInRegistries.ITEM
            .getOptional(ResourceLocation.parse(id)); if(it.isPresent()) return it.get(); }
        return net.minecraft.world.item.Items.RAW_COPPER;
    }
    static void michaelDrops(LivingEntity e,LivingEntity t){
        // Probabilidades pedidas, ítems reales de Tensura (y addons si están).
        double r=R.nextDouble()*100;
        // IDs verificados en el jar de Tensura: orichalcum_ingot, magic_ore_shard (fragmento de magicore),
        // hihiirokane_ingot, pure_magisteel_ingot. Polvo de hadas no existe en Tensura: glowstone_dust.
        Item item = r<0.1?itemById("tensura:orichalcum_ingot")
            : r<8.1?itemById("tensura:magic_ore_shard","tensura:magic_ore")
            : r<8.5?itemById("tensura:hihiirokane_ingot")
            : r<10?itemById("tensura:pure_magisteel_ingot","tensura:high_magisteel_ingot","tensura:low_magisteel_ingot")
            : r<30?itemById("tensura:fairy_dust","tensura:pixie_dust","minecraft:glowstone_dust")
            : net.minecraft.world.item.Items.RAW_COPPER;
        ItemStack stack=new ItemStack(item);
        // Entrega directa para que el drop no se pierda con el cadáver, con aviso de qué ha tocado
        if(e instanceof Player pl&&pl.getInventory().add(stack))
            NarutsakaSkill.msg(e,"Michael: convertido en "+stack.getHoverName().getString());
        else { e.spawnAtLocation(stack);
            NarutsakaSkill.msg(e,"Michael: convertido en "+stack.getHoverName().getString()+" (al suelo)"); }
        particles(e,ParticleTypes.END_ROD,40,1);
    }

    // ================= Notas del espacio: Ace / Ari / Drew / Grate / Ultimate Kuro =================
    static boolean isBoss(LivingEntity t){
        String path=BuiltInRegistries.ENTITY_TYPE.getKey(t.getType()).getPath();
        return t.getMaxHealth()>=250||path.contains("boss")||path.equals("wither")
            ||path.equals("ender_dragon")||path.equals("warden");
    }
    // --- Ace ---
    static final Map<String,String> COOKED=Map.ofEntries(
        Map.entry("beef","cooked_beef"),Map.entry("porkchop","cooked_porkchop"),
        Map.entry("chicken","cooked_chicken"),Map.entry("mutton","cooked_mutton"),
        Map.entry("rabbit","cooked_rabbit"),Map.entry("cod","cooked_cod"),
        Map.entry("salmon","cooked_salmon"),Map.entry("potato","baked_potato"),
        Map.entry("kelp","dried_kelp"));
    static void cookHeld(LivingEntity e){
        for(EquipmentSlot slot:new EquipmentSlot[]{EquipmentSlot.MAINHAND,EquipmentSlot.OFFHAND}){
            ItemStack st=e.getItemBySlot(slot); if(st.isEmpty()) continue;
            var key=BuiltInRegistries.ITEM.getKey(st.getItem()); if(key==null) continue;
            String path=key.getPath(), cookedPath=COOKED.get(path);
            if(cookedPath==null&&path.startsWith("raw_")) cookedPath="cooked_"+path.substring(4);
            if(cookedPath==null) continue;
            var cooked=BuiltInRegistries.ITEM.getOptional(
                ResourceLocation.fromNamespaceAndPath(key.getNamespace(),cookedPath));
            if(cooked.isPresent()){
                ItemStack out=new ItemStack(cooked.get(),st.getCount());
                e.setItemSlot(slot,out); particles(e,ParticleTypes.FLAME,10,0.4);
            }
        }
    }
    static String oilKey(Level lvl,BlockPos p){ return lvl.dimension().location()+"|"+p.getX()+"|"+p.getY()+"|"+p.getZ(); }
    static int oilFloor(LivingEntity e){
        // Nota 24: SIN agua. Zona de aceite marcada con particulas oscuras
        // sobre el suelo durante 30s; si le pones fuego de cualquier tipo
        // (mechero, carga ignea, fuego, lava, magma, hoguera, entidad
        // ardiendo, proyectil en llamas o Black Flame) crea muchos fuegos
        // negros (fuego + humo negro denso + dano) en toda la zona.
        int placed=0; BlockPos base=e.blockPosition();
        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++){
            if(x*x+z*z>10) continue;
            BlockPos p=base.offset(x,0,z);
            if(e.level().getBlockState(p).isAir()&&e.level().getBlockState(p.below()).isSolid()){
                oilBlocks.put(oilKey(e.level(),p),e.level().getGameTime()+600); placed++;
                oilParticles(e.level(),p);
            }
        }
        if(placed>0) NarutsakaSkill.msg(e,"Ace: zona de aceite con particulas ("+placed
            +" casillas, 30s; ponle fuego de cualquier tipo y crea fuegos negros)");
        return placed;
    }
    static void oilParticles(Level level,BlockPos p){
        if(level instanceof ServerLevel sl){
            sl.sendParticles(ParticleTypes.SMOKE,p.getX()+0.5,p.getY()+0.15,p.getZ()+0.5,6,0.35,0.05,0.35,0.01);
            sl.sendParticles(ParticleTypes.ASH,p.getX()+0.5,p.getY()+0.3,p.getZ()+0.5,4,0.35,0.15,0.35,0.01);
        }
    }
    /** Fuego negro de Ace en una casilla: fuego real + humo negro denso. */
    static void blackFireAt(Level level,BlockPos p,LivingEntity source){
        if(level.getBlockState(p).isAir()&&level.getBlockState(p.below()).isSolid())
            level.setBlockAndUpdate(p,Blocks.FIRE.defaultBlockState());
        if(level instanceof ServerLevel sl){
            sl.sendParticles(ParticleTypes.LARGE_SMOKE,p.getX()+0.5,p.getY()+0.6,p.getZ()+0.5,25,0.4,0.6,0.4,0.03);
            sl.sendParticles(ParticleTypes.SMOKE,p.getX()+0.5,p.getY()+0.4,p.getZ()+0.5,25,0.4,0.4,0.4,0.02);
            sl.sendParticles(ParticleTypes.FLAME,p.getX()+0.5,p.getY()+0.4,p.getZ()+0.5,10,0.35,0.35,0.35,0.02);
        }
        level.getEntitiesOfClass(LivingEntity.class,new net.minecraft.world.phys.AABB(p).inflate(1),
            y->y!=source&&y.isAlive()).forEach(y->{ y.setRemainingFireTicks(120);
                y.hurt(source!=null?source.damageSources().inFire():y.damageSources().inFire(),15); });
    }
    /** Prende la zona de aceite de Ace cerca de un punto: TODA la zona que
        toque el radio crea fuegos negros. Devuelve casillas prendidas. */
    public static int igniteOilNear(Level level,BlockPos center,double radius,LivingEntity source){
        // Si el fuego toca una casilla, arde la zona entera conectada a ella:
        // primero se localizan las casillas alcanzadas y luego se prende todo
        // el aceite a <=7 bloques de cualquiera de ellas (la zona de Ace).
        List<BlockPos> hit=new ArrayList<>();
        for(String key:oilBlocks.keySet()){
            String[] parts=key.split("\\|");
            if(parts.length!=4||!parts[0].equals(level.dimension().location().toString())) continue;
            BlockPos p=new BlockPos(Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),Integer.parseInt(parts[3]));
            if(p.distSqr(center)<=radius*radius) hit.add(p);
        }
        if(hit.isEmpty()) return 0;
        int lit=0;
        for(String key:new ArrayList<>(oilBlocks.keySet())){
            String[] parts=key.split("\\|");
            if(parts.length!=4||!parts[0].equals(level.dimension().location().toString())) continue;
            BlockPos p=new BlockPos(Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),Integer.parseInt(parts[3]));
            boolean inZone=false;
            for(BlockPos h:hit) if(p.distSqr(h)<=49){ inZone=true; break; }
            if(!inZone) continue;
            oilBlocks.remove(key);
            blackFireAt(level,p,source); lit++;
        }
        if(lit>0&&source!=null) NarutsakaSkill.msg(source,"Ace: aceite prendido, "+lit+" fuegos negros");
        return lit;
    }
    public static boolean isOilBlock(Level level,BlockPos p){
        return oilBlocks.containsKey(oilKey(level,p));
    }
    static void tickOil(LivingEntity owner){
        long now=owner.level().getGameTime();
        // Copia: igniteOilNear modifica oilBlocks durante la iteracion.
        for(String key:new ArrayList<>(oilBlocks.keySet())){
            Long expiry=oilBlocks.get(key); if(expiry==null) continue;
            String[] parts=key.split("\\|");
            if(parts.length!=4||!parts[0].equals(owner.level().dimension().location().toString())) continue;
            BlockPos p=new BlockPos(Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),Integer.parseInt(parts[3]));
            if(p.distSqr(owner.blockPosition())>64*64) continue;
            if(now>=expiry){ oilBlocks.remove(key); continue; }
            oilParticles(owner.level(),p); // la zona se ve sin agua (nota 24)
            boolean ignite=false;
            for(BlockPos q:new BlockPos[]{p,p.above(),p.below(),p.north(),p.south(),p.east(),p.west()}){
                var st=owner.level().getBlockState(q);
                if(st.is(Blocks.FIRE)||st.is(Blocks.SOUL_FIRE)||st.is(Blocks.LAVA)
                    ||st.is(Blocks.MAGMA_BLOCK)||st.is(Blocks.CAMPFIRE)||st.is(Blocks.SOUL_CAMPFIRE)) ignite=true;
            }
            if(!ignite) for(LivingEntity x:owner.level().getEntitiesOfClass(LivingEntity.class,
                    new net.minecraft.world.phys.AABB(p).inflate(0.5),y->y.isOnFire())) ignite=true;
            if(ignite){ igniteOilNear(owner.level(),p,2,owner); }
        }
    }
    /** Ace: el objetivo aceitado recibe +50% de dano durante 5s. */
    public static float oilDamageMultiplier(LivingEntity victim){
        Long until=oiledUntil.get(victim.getUUID());
        return until!=null&&victim.level().getGameTime()<until?1.5f:1f;
    }
    // --- Ari ---
    static boolean isInsect(LivingEntity t){
        // Por tokens exactos: "ant" como substring casaba con giant/plant y
        // Ari generaba gigantes y bulbos (nota 21).
        String path=BuiltInRegistries.ENTITY_TYPE.getKey(t.getType()).getPath();
        Set<String> tokens=new HashSet<>(Arrays.asList(path.split("_")));
        for(String k:new String[]{"spider","ant","silverfish","wasp","centipede","caterpillar","moth",
                "beetle","insect","scorpion","mantis","bee","fly","mosquito","termite","cockroach","endermite"})
            if(tokens.contains(k)) return true;
        return false;
    }
    static void tameInsects(LivingEntity e){
        for(LivingEntity t:NarutsakaSkill.around(e,24)){
            if(!isInsect(t)||!(t instanceof Mob m)) continue;
            ariTamed.put(t.getUUID(),e.getUUID());
            if(m instanceof TamableAnimal ta&&e instanceof Player pl){ ta.setTame(true,true); ta.setOwnerUUID(pl.getUUID()); }
            if(m.getTarget()==e) m.setTarget(null);
        }
    }
    static void ariFollow(LivingEntity e){
        ariTamed.entrySet().removeIf(en->{
            if(!en.getValue().equals(e.getUUID())) return false;
            Entity t=((ServerLevel)e.level()).getEntity(en.getKey());
            if(!(t instanceof Mob m)||!t.isAlive()) return true;
            if(m.getTarget()==e) m.setTarget(null);
            LivingEntity target=NarutsakaSkill.target(e,24);
            if(target!=null&&target!=m&&isInsect(target)==false) m.setTarget(target);
            else if(m.distanceTo(e)>6) m.getNavigation().moveTo(e,1.2);
            return false;
        });
    }
    /** IDs exactos de insectos invocables por Ari (nota 21: nada de gigantes
        ni bulbos; el escaneo por substring del registro los colaba). */
    static final String[] ARI_INSECTS={"tensura:giant_ant","tensura:army_wasp","tensura:black_spider",
        "tensura:knight_spider","tensura:evil_centipede","tensura:hell_caterpillar",
        "tensura:hell_moth","minecraft:spider","minecraft:cave_spider","minecraft:silverfish",
        "minecraft:bee","minecraft:endermite"};
    static boolean ariSummon(LivingEntity e){
        // Nota 22: quita VIDA MAXIMA de verdad (severance): modificador de
        // atributo -2% por insecto invocado, que se retira cuando muere.
        // Antes solo bajaba la vida actual y por eso "no quitaba vida maxima".
        List<EntityType<?>> types=new ArrayList<>();
        for(String id:ARI_INSECTS)
            BuiltInRegistries.ENTITY_TYPE.getOptional(ResourceLocation.parse(id))
                .ifPresent(t->{ if(!types.contains(t)) types.add(t); });
        if(types.isEmpty()){ NarutsakaSkill.msg(e,"Ari: no hay insectos invocables en el pack"); return false; }
        float cost=e.getMaxHealth()*0.02f;
        for(int attempt=0;attempt<8;attempt++){
            EntityType<?> type=types.get(R.nextInt(types.size()));
            Entity spawned;
            try{ spawned=type.create(e.level()); }catch(Throwable ex){ continue; }
            if(spawned instanceof Mob m){
                float maxBefore=e.getMaxHealth();
                var attrInst=e.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
                if(attrInst!=null){
                    var modId=ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,
                        "ari_severance_"+m.getUUID().toString().replace("-",""));
                    attrInst.removeModifier(modId);
                    attrInst.addTransientModifier(new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                        modId,-0.02,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL));
                }
                if(e.getHealth()>e.getMaxHealth()) e.setHealth(e.getMaxHealth());
                m.moveTo(e.getX()+1,e.getY(),e.getZ());
                if(m instanceof TamableAnimal ta&&e instanceof Player pl){ ta.setTame(true,true); ta.setOwnerUUID(pl.getUUID()); }
                e.level().addFreshEntity(m);
                ariTamed.put(m.getUUID(),e.getUUID()); ariSummoned.put(m.getUUID(),cost);
                particles(m,ParticleTypes.HEART,30,1);
                NarutsakaSkill.msg(e,"Ari: "+m.getName().getString()+" invocado (vida maxima "
                    +(int)maxBefore+" -> "+(int)e.getMaxHealth()+", -2%; se recupera si muere)");
                return true;
            }
        }
        NarutsakaSkill.msg(e,"Ari: no se pudo invocar ningun insecto");
        return false;
    }
    public static void ariDeathRefund(LivingEntity dead){
        Float refund=ariSummoned.remove(dead.getUUID());
        UUID ownerId=ariTamed.remove(dead.getUUID());
        if(refund==null||ownerId==null||!(dead.level() instanceof ServerLevel sl)) return;
        Entity owner=sl.getEntity(ownerId);
        if(owner instanceof LivingEntity le&&le.isAlive()){
            var attrInst=le.getAttribute(net.minecraft.world.entity.ai.attributes.Attributes.MAX_HEALTH);
            if(attrInst!=null) attrInst.removeModifier(ResourceLocation.fromNamespaceAndPath(
                NarutsakaTensura.MODID,"ari_severance_"+dead.getUUID().toString().replace("-","")));
            NarutsakaSkill.msg(le,"Ari: tu insecto ha muerto, recuperas el 2% de vida maxima (ahora "+(int)le.getMaxHealth()+")");
        }
    }
    // --- Drew ---
    static void drewGrow(LivingEntity e){
        if(!(e.level() instanceof ServerLevel sl)) return;
        // 1000x aproximado: muestreo amplio a 40 bloques + bone meal repetido;
        // cada 8s (160 ticks) una pasada fuerte, el resto pasadas normales cada segundo.
        int samples=e.tickCount%160==0?400:120;
        int grown=0;
        for(int k=0;k<samples;k++){
            BlockPos p=e.blockPosition().offset(R.nextInt(81)-40,R.nextInt(9)-4,R.nextInt(81)-40);
            var state=sl.getBlockState(p);
            if(state.getBlock() instanceof BonemealableBlock b&&b.isValidBonemealTarget(sl,p,state)){
                for(int j=0;j<8;j++){ var st2=sl.getBlockState(p);
                    if(st2.getBlock() instanceof BonemealableBlock b2&&b2.isValidBonemealTarget(sl,p,st2))
                        b2.performBonemeal(sl,sl.getRandom(),p,st2); else break; }
                grown++;
            }
        }
        if(grown>0&&e.tickCount%160==0) particles(e,ParticleTypes.HAPPY_VILLAGER,60,4);
    }
    static int nutrientPriority(ItemStack st){
        String path=BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
        if(path.contains("mana")&&path.contains("crystal")) return 0;
        if(path.contains("essence")||path.contains("crystal")) return 1;
        return 2;
    }
    static boolean drewNutrients(LivingEntity e){
        if(!(e instanceof Player p)) return false;
        List<ItemStack> taken=new ArrayList<>();
        for(int slot=0;slot<p.getInventory().getContainerSize();slot++){
            ItemStack st=p.getInventory().getItem(slot); if(st.isEmpty()) continue;
            String path=BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
            boolean consumable=st.get(DataComponents.FOOD)!=null||path.contains("essence")
                ||(path.contains("mana")&&path.contains("crystal"));
            if(consumable){ taken.add(st.copy()); p.getInventory().setItem(slot,ItemStack.EMPTY); }
        }
        if(taken.isEmpty()){ NarutsakaSkill.msg(e,"Drew: no llevas consumibles"); return false; }
        taken.sort(Comparator.comparingInt(Behaviors::nutrientPriority));
        List<ItemStack> queue=drewQueue.computeIfAbsent(e.getUUID(),k->new ArrayList<>());
        int immediate=0;
        for(ItemStack st:taken){
            if(nutrientPriority(st)<2){ eatOne(p,st); immediate++; } // cristales/essence de golpe
            else queue.add(st);                                       // comida en cola segun saturacion
        }
        queue.sort((a,b)->Float.compare(saturation(b),saturation(a)));
        NarutsakaSkill.msg(e,"Drew: nutrientes en cola ("+immediate+" de golpe, "+queue.size()+" en cola)");
        return true;
    }
    static float saturation(ItemStack st){
        FoodProperties f=st.get(DataComponents.FOOD); return f==null?0:f.saturation();
    }
    static void eatOne(Player p,ItemStack st){
        if(st.isEmpty()) return;
        ItemStack one=st.copyWithCount(1);
        one.finishUsingItem(p.level(),p);
        st.shrink(1);
    }
    static void drewEatQueue(LivingEntity e){
        if(!(e instanceof Player p)) return;
        List<ItemStack> queue=drewQueue.get(e.getUUID());
        if(queue==null||queue.isEmpty()) return;
        queue.removeIf(ItemStack::isEmpty);
        if(!queue.isEmpty()&&p.getFoodData().getFoodLevel()<20){
            ItemStack st=queue.get(0); eatOne(p,st);
            if(st.isEmpty()) queue.remove(0);
        }
    }
    // --- Grate: proyectiles en Events ---
    /** Devuelve el proyectil mas fuerte hacia quien lo disparo. true si lo ha parado. */
    public static boolean grateReflect(LivingEntity owner,Projectile proj){
        Entity shooter=proj.getOwner();
        if(shooter==owner) return false;
        Vec3 back=proj.getDeltaMovement().scale(-1.8);
        if(shooter instanceof LivingEntity le)
            back=le.getEyePosition().subtract(proj.position()).normalize().scale(Math.max(2.0,proj.getDeltaMovement().length()*1.8));
        proj.setDeltaMovement(back); proj.hurtMarked=true; proj.setOwner(owner);
        particles(owner,ParticleTypes.CRIT,30,1);
        NarutsakaSkill.msg(owner,"Grate: proyectil parado y devuelto mas fuerte");
        return true;
    }
    // --- Ultimate Kuro ---
    static void setAllNullifications(LivingEntity e,boolean on){
        if(on){
            List<String> granted=nullificationsGranted.computeIfAbsent(e.getUUID(),k->new ArrayList<>());
            for(String id:Races.NULLIFICATIONS){
                if(!Races.hasSkill(e,"tensura",id)){ Races.grant(e,id); if(!granted.contains(id)) granted.add(id); }
                // activarlas todas a la vez
                SkillAPI.getSkillsFrom(e).getSkill(ResourceLocation.fromNamespaceAndPath("tensura",id))
                    .ifPresent(inst->{ if(inst.canBeToggled(e)) inst.setToggled(true); });
            }
        } else {
            List<String> granted=nullificationsGranted.remove(e.getUUID());
            if(granted!=null) for(String id:granted){
                ManasSkill s=Races.tensuraSkill(id);
                if(s!=null) SkillAPI.getSkillsFrom(e).forgetSkill(s);
            }
        }
        NarutsakaSkill.msg(e,on?"Kuro: todas las anulaciones activas":"Kuro: anulaciones desactivadas");
    }
    static int pacifyHostiles(LivingEntity e){
        int n=0; long until=e.level().getGameTime()+600; // 30s
        for(LivingEntity t:NarutsakaSkill.around(e,32)){
            if(!(t instanceof Mob m)||isBoss(t)) continue;
            if(t instanceof Monster||t instanceof NeutralMob){
                m.setTarget(null); m.setLastHurtByMob(null);
                pacifiedUntil.put(t.getUUID(),until); pacifiedOwner.put(t.getUUID(),e.getUUID()); n++;
            }
        }
        return n;
    }
    static void tickPacified(LivingEntity e){
        long now=e.level().getGameTime();
        pacifiedUntil.entrySet().removeIf(en->{
            if(!e.getUUID().equals(pacifiedOwner.get(en.getKey()))) return false;
            Entity t=((ServerLevel)e.level()).getEntity(en.getKey());
            if(!(t instanceof Mob m)||!t.isAlive()||now>=en.getValue()){ pacifiedOwner.remove(en.getKey()); return true; }
            if(m.getTarget()==e) m.setTarget(null);
            return false;
        });
    }
    static void tickRadioactive(LivingEntity e){
        Long until=radioactiveUntil.get(e.getUUID());
        if(until==null) return;
        if(e.level().getGameTime()>=until){ radioactiveUntil.remove(e.getUUID());
            NarutsakaSkill.msg(e,"Kuro: radioactividad terminada"); return; }
        particles(e,ParticleTypes.ITEM_SLIME,80,6);
        // mas de 300 de dano espiritual por segundo a 30 bloques (magico como aproximacion)
        for(LivingEntity t:NarutsakaSkill.around(e,30))
            if(t.isAlive()) t.hurt(e.damageSources().magic(),301);
    }
    // --- Razas: comportamiento continuo (vuelo, neutrales, heroe de la aldea) ---
    public static void raceTick(Player p){
        if(p.level().isClientSide||p.tickCount%20!=0) return;
        String race=Races.raceId(p);
        boolean flightRace=race.equals("blattodea")||race.equals("cucaracha_divina");
        if(flightRace){ p.getAbilities().mayfly=true; p.onUpdateAbilities();
            p.getPersistentData().putBoolean("narutsaka_race_flight",true); }
        else if(p.getPersistentData().getBoolean("narutsaka_race_flight")&&!p.isCreative()){
            p.getPersistentData().putBoolean("narutsaka_race_flight",false);
            p.getAbilities().mayfly=false; p.getAbilities().flying=false; p.onUpdateAbilities();
        }
        if(race.equals("cucaracha")||race.equals("blattodea")){
            // reputacion -18/-100: las entidades neutrales se vuelven hostiles
            for(LivingEntity t:NarutsakaSkill.around(p,16))
                if(t instanceof Mob m&&t instanceof NeutralMob&&!(t instanceof Villager))
                    m.setTarget(p);
        }
        if(race.equals("cucaracha_divina")){
            // +300 reputacion: heroe de la aldea permanente
            p.addEffect(new MobEffectInstance(MobEffects.HERO_OF_THE_VILLAGE,200,0,false,false,true));
            for(LivingEntity t:NarutsakaSkill.around(p,16))
                if(t instanceof Mob m&&m.getTarget()==p&&t instanceof NeutralMob) m.setTarget(null);
        }
    }

    /** Vista de 54 slots sobre el contenedor de 540. */
    static class PageContainer extends SimpleContainer {
        final SimpleContainer base; final int page;
        PageContainer(SimpleContainer b,int page){ super(54); base=b; this.page=page;
            for(int k=0;k<54;k++) setItem(k,b.getItem(page*54+k)); }
        @Override public void setChanged(){ super.setChanged();
            for(int k=0;k<54;k++) base.setItem(page*54+k,getItem(k)); }
    }

    // ---------- Ultimate secreta Zeriel ----------
    /** Toggle: creativo completo (vuelo, invulnerable, romper instantaneo,
        inventario creativo/infinito, sin hambre) guardando el modo anterior;
        al desactivar vuelve a ese modo (survival si estabas en survival),
        sin tocar inventario ni progreso. */

    // ---------- Interfaz de comandos Nikola / Math ----------
    static void openNikolaScreen(ServerPlayer p){
        String presets=String.join("\n",
            "tp ~ ~10 ~","tp 0 100 0","summon minecraft:zombie ~ ~ ~",
            "give @s minecraft:diamond 64","give @s minecraft:totem_of_undying 1",
            "time set day","weather clear","gamemode creative","gamemode survival",
            "effect give @s minecraft:night_vision 600 0","effect give @s minecraft:speed 600 2");
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,
            new es.narutsaka.tensura.network.CommandPayloads.OpenScreen("nikola",
                "Nikola: comandos","Vuelo activado. Clic en un comando y se manda,\no escribe el tuyo (tp/summon/give/time/weather/gamemode/effect).",presets));
    }
    static void openMathScreen(ServerPlayer p,CompoundTag tag,int n,int a,int b){
        int ok=a+b;
        java.util.TreeSet<Integer> opts=new java.util.TreeSet<>();
        opts.add(ok); opts.add(ok+10); opts.add(Math.max(0,ok-10));
        opts.add(ok+2); opts.add(Math.max(0,ok-2)); opts.add(a*b%1000);
        StringBuilder presets=new StringBuilder();
        for(int o:opts){ if(presets.length()>0) presets.append("\n"); presets.append(o); }
        net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(p,
            new es.narutsaka.tensura.network.CommandPayloads.OpenScreen("math",
                "Math: "+a+" + "+b+" = ?",
                "Usaras: "+mathCopiedNames(tag)+"\nClic en el resultado o escribelo. Acertar desbloquea 50s.",
                presets.toString()));
    }
    /** Comando mandado desde la interfaz. Servidor valida skill y lista blanca. */
    public static void runCommandScreen(ServerPlayer p,String kind,String command){
        if(command==null) return;
        String cmd=command.trim();
        if(cmd.startsWith("/")) cmd=cmd.substring(1).trim();
        if(cmd.isEmpty()||cmd.length()>256||cmd.contains(";")||cmd.contains("\n")) return;
        if(kind.equals("math")){
            if(Events.has(p,"math")) mathAnswerCheck(p,cmd);
            return;
        }
        if(!kind.equals("nikola")||!Events.has(p,"nikola")) return;
        String head=cmd.split("\\s+")[0].toLowerCase();
        if(!java.util.Set.of("tp","teleport","summon","give","time","weather",
                "gamemode","effect","kill","clear").contains(head)){
            NarutsakaSkill.msg(p,"Nikola: comando no permitido en la interfaz: "+head);
            return;
        }
        p.getServer().getCommands().performPrefixedCommand(
            p.createCommandSourceStack().withPermission(2),cmd);
    }
    // ---------- Zeriel: sets extra y pasivos (1.6.7, Izan autoriza todo) ----------
    static boolean zerielMode(LivingEntity e,LivingEntity t,int mode){
        switch(mode){
            case 1 -> { zerielAttack(e,t); return true; }
            case 2 -> { // Salto: teleport a donde miras (128 bloques)
                var hit=NarutsakaSkill.blockTarget(e,128);
                Vec3 dest=hit.getLocation().add(e.getLookAngle().scale(-1));
                e.teleportTo(dest.x,Math.max(dest.y,e.getY()),dest.z);
                particles(e,ParticleTypes.PORTAL,80,1);
                NarutsakaSkill.msg(e,"Zeriel: salto"); return true; }
            case 3 -> { // Curacion total + limpiar efectos daninos + hambre
                e.removeAllEffects(); e.setHealth(e.getMaxHealth());
                e.setAbsorptionAmount(20); e.clearFire(); e.setTicksFrozen(0);
                if(e instanceof Player pl){ pl.getFoodData().setFoodLevel(20);
                    pl.getFoodData().setSaturation(20); }
                particles(e,ParticleTypes.HAPPY_VILLAGER,80,1);
                NarutsakaSkill.msg(e,"Zeriel: curacion total"); return true; }
            case 4 -> { // Kit roto
                if(!(e instanceof Player pl)) return false;
                String[] kit={"minecraft:totem_of_undying","minecraft:enchanted_golden_apple",
                    "minecraft:netherite_sword","minecraft:netherite_chestplate",
                    "minecraft:elytra","minecraft:trident","minecraft:netherite_pickaxe",
                    "minecraft:golden_carrot","minecraft:ender_pearl","minecraft:firework_rocket"};
                for(String id:kit){
                    var item=BuiltInRegistries.ITEM.getOptional(ResourceLocation.parse(id));
                    if(item.isEmpty()) continue;
                    ItemStack stack=new ItemStack(item.get(),
                        id.contains("totem")||id.contains("apple")?16:64);
                    if(!pl.getInventory().add(stack)) pl.drop(stack,false);
                }
                NarutsakaSkill.msg(e,"Zeriel: kit entregado"); return true; }
            case 5 -> { // Clima/tiempo: normal dia despejado, agachado noche tormenta
                if(e.level() instanceof ServerLevel sl){
                    if(e.isShiftKeyDown()){ sl.setDayTime(18000);
                        sl.setWeatherParameters(0,6000,true,true);
                        NarutsakaSkill.msg(e,"Zeriel: noche y tormenta");
                    } else { sl.setDayTime(1000); sl.setWeatherParameters(6000,0,false,false);
                        NarutsakaSkill.msg(e,"Zeriel: dia despejado"); }
                    return true;
                } return false; }
            case 6 -> { // Vision + congelar enemigos cercanos 10s
                int n=0;
                for(LivingEntity v:NarutsakaSkill.around(e,64)){
                    v.setGlowingTag(true);
                    if(v instanceof Monster){ v.addEffect(new MobEffectInstance(
                        MobEffects.MOVEMENT_SLOWDOWN,200,9,false,false));
                        v.addEffect(new MobEffectInstance(MobEffects.WEAKNESS,200,9,false,false));
                        if(v instanceof Mob m) m.setTarget(null); n++; }
                }
                e.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,1200,0,false,false));
                NarutsakaSkill.msg(e,"Zeriel: vision total, "+n+" enemigos congelados 10s");
                return true; }
            case 7 -> { // Bendicion: tu y aliados cercanos a tope 60s + curados
                java.util.List<LivingEntity> all=new ArrayList<>(NarutsakaSkill.around(e,32));
                all.add(e);
                for(LivingEntity v:all){
                    if(v instanceof Monster) continue;
                    v.setHealth(v.getMaxHealth()); v.removeAllEffects();
                    v.addEffect(new MobEffectInstance(MobEffects.MOVEMENT_SPEED,1200,2,false,false));
                    v.addEffect(new MobEffectInstance(MobEffects.DAMAGE_BOOST,1200,2,false,false));
                    v.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,1200,2,false,false));
                    v.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,1200,0,false,false));
                    v.addEffect(new MobEffectInstance(MobEffects.REGENERATION,1200,2,false,false));
                }
                NarutsakaSkill.msg(e,"Zeriel: bendicion 60s"); return true; }
            case 8 -> { // Portal: a tu cama/spawn
                if(e instanceof ServerPlayer p){
                    var respawn=p.getRespawnPosition();
                    if(respawn!=null){ p.teleportTo(respawn.getX()+0.5,respawn.getY()+1,respawn.getZ()+0.5); }
                    else { var spawn=p.level().getSharedSpawnPos();
                        p.teleportTo(spawn.getX()+0.5,spawn.getY()+1,spawn.getZ()+0.5); }
                    particles(e,ParticleTypes.PORTAL,100,1);
                    NarutsakaSkill.msg(e,"Zeriel: portal a casa"); return true;
                } return false; }
            default -> { return false; }
        }
    }
    /** Pasivos por tener Zeriel (cada segundo): sin efectos daninos, vision
        nocturna, respirar bajo agua, inmune al fuego, hambre llena, curacion. */
    static void zerielPassive(LivingEntity e){
        e.getActiveEffects().stream()
            .filter(x->x.getEffect().value().getCategory()==MobEffectCategory.HARMFUL).toList()
            .forEach(x->e.removeEffect(x.getEffect()));
        e.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION,300,0,false,false));
        e.addEffect(new MobEffectInstance(MobEffects.WATER_BREATHING,300,0,false,false));
        e.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE,300,0,false,false));
        e.clearFire();
        if(e.getHealth()<e.getMaxHealth()) e.setHealth(e.getMaxHealth());
        if(e instanceof Player pl){ pl.getFoodData().setFoodLevel(20);
            pl.getFoodData().setSaturation(20); }
    }
    static void zerielCreative(LivingEntity e,boolean on){
        if(!(e instanceof ServerPlayer p)) return;
        var data=p.getPersistentData();
        if(on){
            if(p.gameMode.getGameModeForPlayer()!=net.minecraft.world.level.GameType.CREATIVE){
                if(!data.getBoolean("zeriel_creative_active"))
                    data.putString("zeriel_prev_gamemode",p.gameMode.getGameModeForPlayer().getName());
                p.setGameMode(net.minecraft.world.level.GameType.CREATIVE);
            }
            if(!data.getBoolean("zeriel_creative_active")){
                data.putBoolean("zeriel_creative_active",true);
                NarutsakaSkill.msg(p,"Zeriel: modo creativo completo");
            }
        } else {
            data.putBoolean("zeriel_creative_active",false);
            String prev=data.getString("zeriel_prev_gamemode");
            var mode=net.minecraft.world.level.GameType.byName(prev,net.minecraft.world.level.GameType.SURVIVAL);
            if(mode==net.minecraft.world.level.GameType.CREATIVE) mode=net.minecraft.world.level.GameType.SURVIVAL;
            p.setGameMode(mode);
            NarutsakaSkill.msg(p,"Zeriel: creativo desactivado, vuelves a "+mode.getName());
        }
    }
    /** Set1 Rayo (1.6.7, Izan): dano INFINITO fisico + espiritual a la vez,
        el MISMO a cada objetivo (no se reparte entre ellos): objetivo de
        delante (64 bloques) + TODO lo vivo en el area 50x50 alrededor
        (XZ +-25, Y -10/+20), incluidos jefes/bosses y jugadores en creativo.
        Salta regeneracion infinita y demas regeneraciones/resurrecciones
        (apaga esos toggles y quita efectos), resistencias/anulaciones
        (bypass total), invulnerabilidad y creativo. Mientras el rayo cae
        y hasta morir, el enemigo no puede hacer dano (marca
        zeriel_silenced que Events usa para cancelar su dano saliente).
        Te da TODO el EP de cada muerto, sumado. Destruye el area 50x50
        (XZ, Y -10..+20, sin bedrock/irrompibles, sin drops).
        Cooldown 33s, coste 0. */
    static final Set<UUID> zerielSilenced=Collections.synchronizedSet(new HashSet<>());
    static void zerielAttack(LivingEntity e,LivingEntity t){
        if(t==null) t=NarutsakaSkill.target(e,64);
        // Victimas: principal + todo lo vivo cercano (sin ti, sin armor stands)
        LinkedHashSet<LivingEntity> victims=new LinkedHashSet<>();
        if(t!=null&&t.isAlive()&&t!=e) victims.add(t);
        var box=e.getBoundingBox().inflate(25,20,25);
        for(LivingEntity v:e.level().getEntitiesOfClass(LivingEntity.class,box,
                x->x!=e&&x.isAlive()
                    &&!(x instanceof net.minecraft.world.entity.decoration.ArmorStand)
                    &&Math.abs(x.getX()-e.getX())<=25&&Math.abs(x.getZ()-e.getZ())<=25
                    &&x.getY()-e.getY()>=-10&&x.getY()-e.getY()<=20))
            victims.add(v);
        double totalEp=0; int killed=0;
        for(LivingEntity v:victims){
            double ep=EnergyHelper.getMaxEP(v);
            // No puede hacer dano hasta morir, desde ya
            zerielSilenced.add(v.getUUID());
            v.getPersistentData().putBoolean("zeriel_silenced",true);
            if(v instanceof Mob m) m.setTarget(null);
            var bolt=EntityType.LIGHTNING_BOLT.create(e.level());
            if(bolt!=null){ bolt.moveTo(v.getX(),v.getY(),v.getZ()); bolt.setVisualOnly(true);
                e.level().addFreshEntity(bolt); }
            if(zerielKill(e,v)){ killed++; if(ep>0) totalEp+=ep; }
        }
        if(totalEp>0) EnergyHelper.increaseMaxEP(e,totalEp);
        if(killed>0) NarutsakaSkill.msg(e,"Zeriel: "+killed+" fulminados (+"+(long)totalEp+" EP, todo su EP)");
        else NarutsakaSkill.msg(e,"Zeriel: rayo sin nadie cerca, pero el area cae igual");
        BlockPos c=e.blockPosition(); int broken=0;
        for(int x=-25;x<25;x++) for(int z=-25;z<25;z++) for(int y=-10;y<=20;y++){
            BlockPos pos=c.offset(x,y,z);
            var state=e.level().getBlockState(pos);
            if(state.isAir()||state.getDestroySpeed(e.level(),pos)<0) continue;
            if(e.level().setBlock(pos,Blocks.AIR.defaultBlockState(),3)) broken++;
        }
        particles(e,ParticleTypes.EXPLOSION_EMITTER,5,2);
        NarutsakaSkill.msg(e,"Zeriel: area 50x50 destruida ("+broken+" bloques)");
    }
    /** Mata saltando regeneracion infinita/resurreccion, resistencias,
        invulnerabilidad, bosses y creativo. true si murio o fue eliminado. */
    static boolean zerielKill(LivingEntity e,LivingEntity v){
        for(int intento=0;intento<3&&v.isAlive()&&!v.isRemoved();intento++){
            // Fuera regeneraciones/resurrecciones: apaga toggles y quita efectos
            try{
                for(var inst:new ArrayList<>(SkillAPI.getSkillsFrom(v).getLearnedSkills())){
                    String path=inst.getSkillId()==null?"":inst.getSkillId().getPath();
                    if(path.contains("regeneration")||path.contains("resurrect")
                            ||path.contains("rebirth")||path.contains("immortal")
                            ||path.contains("undying")||path.contains("revival")
                            ||path.contains("reincarnation")){
                        if(inst.isToggled()){ inst.setToggled(false);
                            try{ inst.onToggleOff(v); }catch(Throwable ignored){} }
                    }
                }
            }catch(Throwable ignored){}
            v.removeAllEffects();
            v.setAbsorptionAmount(0);
            v.setInvulnerable(false);
            if(v instanceof Player pl){ pl.getAbilities().invulnerable=false; pl.onUpdateAbilities(); }
            v.invulnerableTime=0;
            // Dano infinito fisico Y espiritual a la vez, igual para cada uno
            try{
                DamageSource fisico=e.damageSources().mobAttack(e);
                if(fisico instanceof TensuraDamageSource td){
                    td.tensura$setResistanceBypassLevel(1f);
                    td.tensura$setBarrierBypassLevel(1f);
                }
                v.hurt(fisico,Float.MAX_VALUE/4);
            }catch(Throwable ignored){}
            if(v.isAlive()){
                try{ TensuraDamageHelper.directSpiritualHurt(v,e,Float.MAX_VALUE/4,0f); }
                catch(Throwable ignored){}
            }
            if(v.isAlive()){
                try{
                    DamageSource alma=TensuraDamageTypes.getEntityDamageSource(
                        e.level(),TensuraDamageTypes.SOUL_SCATTER,e);
                    if(alma instanceof TensuraDamageSource td){
                        td.tensura$setResistanceBypassLevel(1f);
                        td.tensura$setBarrierBypassLevel(1f);
                    }
                    v.invulnerableTime=0; v.hurt(alma,Float.MAX_VALUE/4);
                }catch(Throwable ignored){}
            }
            // Como el comando /kill (referencia de Izan): generic kill completo
            // a cada objetivo, sin repartir entre mobs; salta creativo/bosses
            if(v.isAlive()){ v.invulnerableTime=0; v.hurt(v.damageSources().fellOutOfWorld(),Float.MAX_VALUE/4); }
            if(v.isAlive()){ v.invulnerableTime=0; v.kill(); }
            if(v.isAlive()){ v.setHealth(0); v.die(v.damageSources().fellOutOfWorld()); }
        }
        if(v.isAlive()&&!v.isRemoved()&&!(v instanceof Player)){
            // Boss que ni asi muere (fases/animaciones): eliminado del mundo
            v.discard();
        }
        boolean dead=!v.isAlive()||v.isRemoved();
        if(dead){ zerielSilenced.remove(v.getUUID());
            v.getPersistentData().putBoolean("zeriel_silenced",false); }
        return dead;
    }
}
