package es.narutsaka.tensura;
import io.github.manasmods.manascore.skill.api.*;
import io.github.manasmods.tensura.util.EnergyHelper;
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
    static final Map<UUID,UUID> controlled=new HashMap<>(); // dueño (Masachika) -> mob controlado/amigo
    /** Dueño de un mob controlado por Brainhair, o null si no está controlado. */
    static UUID controllerOf(UUID mob){ for(var en:controlled.entrySet()) if(en.getValue().equals(mob)) return en.getKey(); return null; }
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
            case "iraklis" -> { setFlight(e,on); attr(e,net.minecraft.world.entity.ai.attributes.Attributes.ARMOR,"iraklis_armor",on?30:0,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE);
                attr(e,net.minecraft.world.entity.ai.attributes.Attributes.ARMOR_TOUGHNESS,"iraklis_tough",on?15:0,net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE); }
            case "ace" -> NarutsakaSkill.msg(e,on?"Ace: la comida que sostengas se cocina sola":"Ace: cocina automatica apagada");
            case "ari" -> { if(on) tameInsects(e);
                NarutsakaSkill.msg(e,on?"Ari: insectos cercanos domesticados":"Ari: domesticacion apagada"); }
            case "drew" -> NarutsakaSkill.msg(e,on?"Drew: cultivos creciendo a lo loco a 40 bloques":"Drew: crecimiento apagado");
            case "grate" -> NarutsakaSkill.msg(e,on?"Grate: paras y devuelves proyectiles":"Grate: devolucion apagada");
            case "kuro_ultimate" -> setAllNullifications(e,on);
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
            default -> {}
        }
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
        globalCooldownUntil.put(e.getUUID(),now+15); // mínimo entre ataques de cualquier skill
        i.setCoolDown(mode-1,s.cooldownTicks(mode));
        s.addMasteryPoint(i,e);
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
                    for(UUID u:list){ Entity c=((ServerLevel)e.level()).getEntity(u);
                        if(c!=null){ Vec3 a=e.position(),b=c.position(); e.teleportTo(b.x,b.y,b.z); c.teleportTo(a.x,a.y,a.z); break; } }
                } else if(e instanceof ServerPlayer p){ // storage 540 (10 páginas de 54, ver README)
                    SimpleContainer c=storages.computeIfAbsent(p.getUUID(),k->new SimpleContainer(540));
                    p.openMenu(new net.minecraft.world.SimpleMenuProvider((id,inv,pl)->
                        net.minecraft.world.inventory.ChestMenu.sixRows(id,inv,new PageContainer(c,0)),
                        net.minecraft.network.chat.Component.literal("Interdimensional Storage 540")));
                }
            }
            case "nishio" -> { if(t!=null) stealToDisc(e,t); else NarutsakaSkill.msg(e,"Apunta a un mob con skills"); }
            case "honekushi" -> {
                if(mode==1&&e instanceof Player p){ ItemStack bone=new ItemStack(Items.BONE_LANCE.get());
                    bone.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,net.minecraft.network.chat.Component.literal("Lanza de huesos (350)"));
                    p.getInventory().add(bone); }
                else if(t!=null) t.heal(t.getMaxHealth());
            }
            case "sura" -> {
                // Interacción Sura-Uraume: gas/butano contra la bola de hielo = explosión diámetro 15.
                if(explodeIceBallNear(e)){ NarutsakaSkill.msg(e,"Sura + bola de hielo de Uraume: ¡explosión!"); break; }
                if(mode==1){ e.setDeltaMovement(e.getLookAngle().scale(1.2).add(0,0.4,0));
                    gasCloud(e,false); }
                else { gasCloud(e,true);
                    if(t!=null){ t.setRemainingFireTicks(100); t.hurt(e.damageSources().onFire(),12); } }
            }
            case "nikola" -> { if(e instanceof Player p){ setFlight(e,true);
                p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                    "Nikola: vuelo activado. Comandos: escribe en chat !tp x y z | !summon <entidad> | !give <item>"),false); } }
            case "francisco" -> {
                if(mode==1){ int n=0; for(LivingEntity a:NarutsakaSkill.around(e,16)) if(a instanceof Animal||a instanceof net.minecraft.world.entity.animal.WaterAnimal||a instanceof net.minecraft.world.entity.npc.Villager){
                    bovified.computeIfAbsent(e.getUUID(),k->new ArrayList<>()).add(a.getUUID());
                    attr(a,net.minecraft.world.entity.ai.attributes.Attributes.ATTACK_DAMAGE,"bovify",a.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED)*40,
                        net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE); n++; }
                    NarutsakaSkill.msg(e,"Bovificados: "+n); }
                else if(t!=null){ for(UUID u:bovified.getOrDefault(e.getUUID(),List.of())){
                    Entity a=((ServerLevel)e.level()).getEntity(u);
                    if(a instanceof Mob m){ m.setTarget(t); m.setDeltaMovement(t.position().subtract(m.position()).normalize().scale(1.2)); } } }
            }
            case "uraume" -> {
                if(mode==1){ beamParticles(e,ParticleTypes.SPLASH); beamParticles(e,ParticleTypes.BUBBLE);
                    if(t!=null){ t.hurt(e.damageSources().drown(),10); t.setDeltaMovement(e.getLookAngle().scale(1.5));
                        particles(t,ParticleTypes.SPLASH,60,1); } }
                else if(mode==2){ beamParticles(e,ParticleTypes.SNOWFLAKE);
                    if(t!=null){ t.hurt(e.damageSources().freeze(),18); t.setTicksFrozen(200);
                        particles(t,ParticleTypes.SNOWFLAKE,80,1); } }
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
                        if(R.nextDouble()<0.10) stealRandom(e,t); } }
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
                    else NarutsakaSkill.msg(e,"Michael: la patada solo convierte si mata"); } }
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
                    int n=0; for(var inst:skills){ if(n>=5)break; tag.putString("copy_"+n++,inst.getSkillId().toString()); }
                    tag.putInt("copy_count",n); NarutsakaSkill.msg(e,"Copiadas "+n+" skills"); } }
                else { int n=tag.getInt("copy_count");
                    if(n<=0){ NarutsakaSkill.msg(e,"Math: primero usa Copy (Set1) sobre un mob con skills"); break; }
                    int diff=n<=2?20:n<=4?60:120;
                    int a=2+R.nextInt(diff),b=2+R.nextInt(diff);
                    mathAnswer.put(e.getUUID(),String.valueOf(a+b));
                    tag.putInt("math_answer",a+b); tag.putLong("math_until",e.level().getGameTime()+6000);
                    if(e instanceof Player p) p.displayClientMessage(net.minecraft.network.chat.Component.literal(
                        "Math ("+n+" skills copiadas): "+a+" + "+b+" = ?  ->  escribe /mathuse <resultado>  (o !math <resultado> en chat)"),false); }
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
                    NarutsakaSkill.msg(e,"Contador 5 min puesto sobre "+t.getName().getString()); } }
                else { nukeMarks.keySet().forEach(u->{ Entity x=((ServerLevel)e.level()).getEntity(u);
                    if(x!=null) nukeExplode(e,x); });
                    nukeMarks.clear(); nukeNames.clear(); }
            }
            case "ness" -> { if(t!=null) nessSteal(e,t); }
            case "aki" -> {
                if(mode==1){ for(int k=0;k<5;k++) shoot(e,6,3); }
                else { // disparo potente simple: proyectil rápido de gran daño, sin instakill ni FOV
                    shoot(e,60,5);
                    beamParticles(e,ParticleTypes.CRIT);
                    NarutsakaSkill.msg(e,"Aki: disparo potente"); }
            }
            case "james" -> {
                if(mode==1){ if(t!=null){ tentacleLine(e,t);
                    t.teleportTo(e.getX()+e.getLookAngle().x*2,e.getY(),e.getZ()+e.getLookAngle().z*2);
                    t.addEffect(new MobEffectInstance(MobEffects.POISON,100,2));
                    particles(t,ParticleTypes.ITEM_SLIME,50,1); } }
                else { particles(e,ParticleTypes.ITEM_SLIME,120,4);
                    NarutsakaSkill.around(e,8).forEach(x->{ x.addEffect(new MobEffectInstance(MobEffects.POISON,200,3));
                        tentacleLine(e,x); }); }
            }
            case "masachika" -> { if(t instanceof Mob m){ controlled.put(e.getUUID(),m.getUUID());
                m.setTarget(null); m.setLastHurtByMob(null); // al hacerse amigo deja de atacarte en el acto
                if(m instanceof net.minecraft.world.entity.TamableAnimal ta&&e instanceof Player pl){ ta.setTame(true,true); ta.setOwnerUUID(pl.getUUID()); }
                NarutsakaSkill.msg(e,"Brainhair: controlas a "+m.getName().getString()+" (te sigue, ataca tu objetivo y no puede atacarte)"); } }
            case "bin" -> {
                if(mode==1) e.addEffect(new MobEffectInstance(MobEffects.DAMAGE_RESISTANCE,200,4));
                else if(t!=null) t.hurt(e.damageSources().magic(),90);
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
                    } else NarutsakaSkill.msg(e,"Ace: apunta a un enemigo"); }
                else oilFloor(e);
            }
            case "ari" -> ariSummon(e);
            case "drew" -> {
                if(mode==1){ if(t!=null&&e.distanceTo(t)<=20){ t.hurt(e.damageSources().mobAttack(e),10);
                        Vec3 pull=e.position().subtract(t.position()).normalize().scale(1.6);
                        t.setDeltaMovement(pull.x,0.45,pull.z); t.hurtMarked=true;
                        particles(t,ParticleTypes.HAPPY_VILLAGER,40,1);
                        NarutsakaSkill.msg(e,"Drew: latigo beanstalk, "+t.getName().getString()+" atraido");
                    } else NarutsakaSkill.msg(e,"Drew: apunta a un enemigo a 20 bloques o menos"); }
                else drewNutrients(e);
            }
            case "grate" -> {
                if(t!=null){ float self=e.getMaxHealth()*(0.10f+R.nextFloat()*0.10f); // 10-20% de su vida
                    e.setHealth(Math.max(1f,e.getHealth()-self));
                    float dmg=t.getMaxHealth()*(0.30f+R.nextFloat()*0.30f);          // 30-60% vida maxima objetivo
                    beamParticles(e,ParticleTypes.CRIT);
                    t.hurt(e.damageSources().mobAttack(e),dmg);
                    NarutsakaSkill.msg(e,"Grate: disparo colateral ("+(int)dmg+" de dano, te cuesta "+(int)self+" de vida)");
                } else NarutsakaSkill.msg(e,"Grate: apunta a un enemigo");
            }
            case "kuro_ultimate" -> {
                if(mode==1){ int n=pacifyHostiles(e);
                    NarutsakaSkill.msg(e,"Kuro: cucaracha amiga, "+n+" hostiles pacificados (jefes no)"); }
                else { radioactiveUntil.put(e.getUUID(),e.level().getGameTime()+200); // 10s
                    NarutsakaSkill.msg(e,"Kuro: radioactividad 10s, nube de 30 bloques"); }
            }
            default -> NarutsakaSkill.msg(e,s.id+" modo "+mode);
        }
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
    /** Respuesta de Math (comando /mathuse o chat !math): al acertar aprende las copiadas. */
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
        int n=tag.getInt("copy_count"); int learned=0;
        for(int k=0;k<n;k++){ String id=tag.getString("copy_"+k);
            if(id.isEmpty()) continue;
            var sk=SkillAPI.getSkillRegistry().get(ResourceLocation.parse(id));
            if(sk!=null){ SkillAPI.getSkillsFrom(p).learnSkill(sk); learned++; } }
        p.displayClientMessage(net.minecraft.network.chat.Component.literal(
            "Math correcto: "+learned+" skills copiadas activas y listas para usar"),false);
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
    static void stealToDisc(LivingEntity e,LivingEntity t){
        var skills=SkillAPI.getSkillsFrom(t).getLearnedSkills();
        if(skills.isEmpty()){ NarutsakaSkill.msg(e,"Ese mob no tiene skills"); return; }
        List<String> ids=new ArrayList<>();
        skills.forEach(inst->{ ids.add(inst.getSkillId().toString());
            SkillAPI.getSkillsFrom(t).forgetSkill(inst.getSkill()); });
        ItemStack disc=new ItemStack(Items.SKILL_DISC.get());
        Items.setDiscSkills(disc,ids);
        disc.set(net.minecraft.core.component.DataComponents.CUSTOM_NAME,
            net.minecraft.network.chat.Component.literal("Disco de skills ("+ids.size()+")"));
        if(e instanceof Player p) p.getInventory().add(disc); else e.spawnAtLocation(disc);
        NarutsakaSkill.msg(e,"Skills robadas al disco: "+ids.size());
    }
    static void stealRandom(LivingEntity e,LivingEntity t){
        var skills=new ArrayList<>(SkillAPI.getSkillsFrom(t).getLearnedSkills());
        if(skills.isEmpty()) return;
        var inst=skills.get(R.nextInt(skills.size()));
        SkillAPI.getSkillsFrom(e).learnSkill(inst.getSkill());
        SkillAPI.getSkillsFrom(t).forgetSkill(inst.getSkill());
        NarutsakaSkill.msg(e,"Skill robada: "+inst.getSkillId());
    }
    static void nessSteal(LivingEntity e,LivingEntity t){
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
        if(!ok){ NarutsakaSkill.msg(e,"Requisito Ness para "+t.getName().getString()+": "+req); return; }
        var stolen=new ArrayList<>(SkillAPI.getSkillsFrom(t).getLearnedSkills());
        if(stolen.isEmpty()){ NarutsakaSkill.msg(e,"Ness: "+t.getName().getString()+" no tiene skills"); return; }
        stolen.forEach(inst->{
            SkillAPI.getSkillsFrom(e).learnSkill(inst.getSkill());
            SkillAPI.getSkillsFrom(e).getSkill(inst.getSkill()).ifPresent(x->x.setMastery(1000));
            SkillAPI.getSkillsFrom(t).forgetSkill(inst.getSkill()); // robo real: el otro las pierde
        });
        NarutsakaSkill.msg(e,"Ness: robadas "+stolen.size()+" skills (mastereadas), el objetivo las ha perdido");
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
    static void oilFloor(LivingEntity e){
        // Aceite = agua colocada (sin fluido propio; la textura de pantano no se puede sin registrar fluido).
        // Arde si toca fuego/lava o si una entidad ardiendo pisa la zona (tickOil).
        int placed=0; BlockPos base=e.blockPosition();
        for(int x=-3;x<=3;x++) for(int z=-3;z<=3;z++){
            if(x*x+z*z>10) continue;
            BlockPos p=base.offset(x,0,z);
            if(e.level().getBlockState(p).isAir()&&e.level().getBlockState(p.below()).isSolid()){
                e.level().setBlockAndUpdate(p,Blocks.WATER.defaultBlockState());
                oilBlocks.put(oilKey(e.level(),p),e.level().getGameTime()+600); placed++;
            }
        }
        NarutsakaSkill.msg(e,"Ace: suelo de aceite ("+placed+" bloques, arde con fuego)");
    }
    static void tickOil(LivingEntity owner){
        long now=owner.level().getGameTime();
        oilBlocks.entrySet().removeIf(en->{
            String[] parts=en.getKey().split("\\|");
            if(parts.length!=4||!parts[0].equals(owner.level().dimension().location().toString())) return false;
            BlockPos p=new BlockPos(Integer.parseInt(parts[1]),Integer.parseInt(parts[2]),Integer.parseInt(parts[3]));
            if(p.distSqr(owner.blockPosition())>64*64) return false;
            boolean ignite=false;
            for(BlockPos q:new BlockPos[]{p.above(),p.north(),p.south(),p.east(),p.west()}){
                var st=owner.level().getBlockState(q);
                if(st.is(Blocks.FIRE)||st.is(Blocks.LAVA)||st.is(Blocks.MAGMA_BLOCK)) ignite=true;
            }
            if(!ignite) for(LivingEntity x:owner.level().getEntitiesOfClass(LivingEntity.class,
                    new net.minecraft.world.phys.AABB(p).inflate(0.5),y->y.isOnFire())) ignite=true;
            if(ignite){
                if(owner.level().getBlockState(p).is(Blocks.WATER))
                    owner.level().setBlockAndUpdate(p,Blocks.FIRE.defaultBlockState());
                owner.level().getEntitiesOfClass(LivingEntity.class,new net.minecraft.world.phys.AABB(p).inflate(1),
                    y->y!=owner&&y.isAlive()).forEach(y->{ y.setRemainingFireTicks(100);
                        y.hurt(owner.damageSources().inFire(),10); });
                return true;
            }
            if(now>=en.getValue()){
                if(owner.level().getBlockState(p).is(Blocks.WATER))
                    owner.level().setBlockAndUpdate(p,Blocks.AIR.defaultBlockState());
                return true;
            }
            return false;
        });
    }
    /** Ace: el objetivo aceitado recibe +50% de dano durante 5s. */
    public static float oilDamageMultiplier(LivingEntity victim){
        Long until=oiledUntil.get(victim.getUUID());
        return until!=null&&victim.level().getGameTime()<until?1.5f:1f;
    }
    // --- Ari ---
    static boolean isInsect(LivingEntity t){
        String path=BuiltInRegistries.ENTITY_TYPE.getKey(t.getType()).getPath();
        for(String k:new String[]{"spider","ant","silverfish","wasp","centipede","caterpillar","moth",
                "beetle","insect","scorpion","mantis","bee","fly","mosquito","termite","cockroach"})
            if(path.contains(k)) return true;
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
    static void ariSummon(LivingEntity e){
        // Gasta 2% de vida maxima (severance aproximada) y genera un insecto aleatorio domesticado;
        // si muere, recuperas ese 2% (Events -> ariDeathRefund).
        List<EntityType<?>> types=new ArrayList<>();
        for(var entry:BuiltInRegistries.ENTITY_TYPE.entrySet()){
            String path=entry.getKey().location().getPath();
            if(path.contains("spawn_egg")) continue;
            for(String k:new String[]{"spider","silverfish","giant_ant","wasp","centipede","caterpillar","moth","beetle"})
                if(path.contains(k)){ types.add(entry.getValue()); break; }
        }
        if(types.isEmpty()){ NarutsakaSkill.msg(e,"Ari: no hay insectos invocables en el pack"); return; }
        float cost=e.getMaxHealth()*0.02f;
        e.setHealth(Math.max(1f,e.getHealth()-cost));
        EntityType<?> type=types.get(R.nextInt(types.size()));
        Entity spawned=type.create(e.level());
        if(spawned instanceof Mob m){
            m.moveTo(e.getX()+1,e.getY(),e.getZ());
            if(m instanceof TamableAnimal ta&&e instanceof Player pl){ ta.setTame(true,true); ta.setOwnerUUID(pl.getUUID()); }
            e.level().addFreshEntity(m);
            ariTamed.put(m.getUUID(),e.getUUID()); ariSummoned.put(m.getUUID(),cost);
            particles(m,ParticleTypes.HEART,30,1);
            NarutsakaSkill.msg(e,"Ari: "+m.getName().getString()+" invocado (-2% vida, te la devuelve si muere)");
        }
    }
    public static void ariDeathRefund(LivingEntity dead){
        Float refund=ariSummoned.remove(dead.getUUID());
        UUID ownerId=ariTamed.remove(dead.getUUID());
        if(refund==null||ownerId==null||!(dead.level() instanceof ServerLevel sl)) return;
        Entity owner=sl.getEntity(ownerId);
        if(owner instanceof LivingEntity le&&le.isAlive()){
            le.setHealth(Math.min(le.getMaxHealth(),le.getHealth()+refund));
            NarutsakaSkill.msg(le,"Ari: tu insecto ha muerto, recuperas el 2% de vida");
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
    static void drewNutrients(LivingEntity e){
        if(!(e instanceof Player p)) return;
        List<ItemStack> taken=new ArrayList<>();
        for(int slot=0;slot<p.getInventory().getContainerSize();slot++){
            ItemStack st=p.getInventory().getItem(slot); if(st.isEmpty()) continue;
            String path=BuiltInRegistries.ITEM.getKey(st.getItem()).getPath();
            boolean consumable=st.get(DataComponents.FOOD)!=null||path.contains("essence")
                ||(path.contains("mana")&&path.contains("crystal"));
            if(consumable){ taken.add(st.copy()); p.getInventory().setItem(slot,ItemStack.EMPTY); }
        }
        if(taken.isEmpty()){ NarutsakaSkill.msg(e,"Drew: no llevas consumibles"); return; }
        taken.sort(Comparator.comparingInt(Behaviors::nutrientPriority));
        List<ItemStack> queue=drewQueue.computeIfAbsent(e.getUUID(),k->new ArrayList<>());
        int immediate=0;
        for(ItemStack st:taken){
            if(nutrientPriority(st)<2){ eatOne(p,st); immediate++; } // cristales/essence de golpe
            else queue.add(st);                                       // comida en cola segun saturacion
        }
        queue.sort((a,b)->Float.compare(saturation(b),saturation(a)));
        NarutsakaSkill.msg(e,"Drew: nutrientes en cola ("+immediate+" de golpe, "+queue.size()+" en cola)");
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
}
