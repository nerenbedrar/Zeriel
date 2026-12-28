package com.santiago.soulcommander;

import com.mojang.logging.LogUtils;
import com.santiago.soulcommander.effect.PurifyingTouchEffect;
import com.santiago.soulcommander.network.SoulPayloads;
import com.santiago.soulcommander.server.SoulManager;
import com.santiago.soulcommander.skill.SoulCommanderSkill;
import dev.architectury.registry.registries.DeferredRegister;
import dev.architectury.registry.registries.RegistrySupplier;
import io.github.manasmods.manascore.skill.api.ManasSkill;
import io.github.manasmods.manascore.skill.api.SkillAPI;
import net.minecraft.core.Holder;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.effect.MobEffect;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.ModContainer;
import net.neoforged.fml.config.ModConfig;
import net.neoforged.fml.loading.FMLEnvironment;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;
import net.neoforged.neoforge.registries.DeferredHolder;
import org.slf4j.Logger;

/** Soul Commander v0.3.3 de Santiago integrado en Mas Tensura (v1.6.2, sigue en v1.6.3):
 *  sin @Mod propio; lo inicializa NarutsakaTensura. Skill id
 *  narutsaka_tensura:soul_commander; santiago vuelve a Unique vacia. */
public class SoulCommanderMod {
    public static final String MODID = "narutsaka_tensura";
    public static final Logger LOGGER = LogUtils.getLogger();

    public static final DeferredRegister<ManasSkill> SKILLS =
            DeferredRegister.create(MODID, SkillAPI.getSkillRegistryKey());
    public static final RegistrySupplier<SoulCommanderSkill> SOUL_COMMANDER =
            SKILLS.register("soul_commander", SoulCommanderSkill::new);

    public static final net.neoforged.neoforge.registries.DeferredRegister<MobEffect> EFFECTS =
            net.neoforged.neoforge.registries.DeferredRegister.create(Registries.MOB_EFFECT, MODID);
    public static final DeferredHolder<MobEffect, PurifyingTouchEffect> PURIFYING_TOUCH =
            EFFECTS.register("purifying_touch", PurifyingTouchEffect::new);

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, SoulConfig.SPEC);
        SKILLS.register();
        EFFECTS.register(modBus);
        modBus.addListener(SoulCommanderMod::registerPayloads);
        if (FMLEnvironment.dist == Dist.CLIENT) {
            try {
                Class.forName("com.santiago.soulcommander.client.SoulClient")
                        .getMethod("register", IEventBus.class).invoke(null, modBus);
            } catch (ReflectiveOperationException e) {
                LOGGER.error("Failed to register Soul Commander client", e);
            }
        }
        SoulManager.registerEvents();
        LOGGER.info("Soul Commander v0.3.3 integrado en Mas Tensura: unique skill narutsaka_tensura:soul_commander");
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar("3");
        registrar.playToClient(SoulPayloads.WingsSync.TYPE, SoulPayloads.WingsSync.CODEC,
                (payload, context) -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        context.enqueueWork(() -> {
                            try {
                                Class.forName("com.santiago.soulcommander.client.SoulClient")
                                        .getMethod("onWingsSync", SoulPayloads.WingsSync.class)
                                        .invoke(null, payload);
                            } catch (ReflectiveOperationException e) {
                                LOGGER.error("Failed to sync angelic form", e);
                            }
                        });
                    }
                });
        registrar.playToClient(SoulPayloads.PossessCamera.TYPE, SoulPayloads.PossessCamera.CODEC,
                (payload, context) -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        context.enqueueWork(() -> {
                            try {
                                Class.forName("com.santiago.soulcommander.client.SoulClient")
                                        .getMethod("onPossessCamera", SoulPayloads.PossessCamera.class)
                                        .invoke(null, payload);
                            } catch (ReflectiveOperationException e) {
                                LOGGER.error("Failed to sync possess camera", e);
                            }
                        });
                    }
                });
        registrar.playToServer(SoulPayloads.ConvertAmount.TYPE, SoulPayloads.ConvertAmount.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                        SoulManager.onConvertAmountWheel(player, payload.wheelSteps());
                    }
                }));
    }
}
