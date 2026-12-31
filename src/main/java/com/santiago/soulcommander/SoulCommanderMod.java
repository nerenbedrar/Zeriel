package com.santiago.soulcommander;

import com.mojang.logging.LogUtils;
import com.santiago.soulcommander.effect.PurifyingTouchEffect;
import com.santiago.soulcommander.network.SoulPayloads;
import com.santiago.soulcommander.server.SoulManager;
import dev.architectury.registry.registries.RegistrySupplier;
import io.github.manasmods.manascore.skill.api.ManasSkill;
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

/** Soul Commander (Santiago/Aquarius v0.3.8) integrated into Mas Tensura
 * 1.6.8 as its own unique narutsaka_tensura:soul_commander. Not a separate
 * mod: es.narutsaka.tensura.Skills registers the skill declaratively and
 * NarutsakaTensura calls init() for config/effect/payloads/client/events. */
public class SoulCommanderMod {
    public static final String MODID = "narutsaka_tensura";
    public static final Logger LOGGER = LogUtils.getLogger();

    /** Set by Skills.init() when registering soul_commander. */
    public static RegistrySupplier<ManasSkill> SOUL_COMMANDER;

    public static final net.neoforged.neoforge.registries.DeferredRegister<MobEffect> EFFECTS =
            net.neoforged.neoforge.registries.DeferredRegister.create(Registries.MOB_EFFECT, MODID);
    public static final DeferredHolder<MobEffect, PurifyingTouchEffect> PURIFYING_TOUCH =
            EFFECTS.register("purifying_touch", PurifyingTouchEffect::new);

    public static void init(IEventBus modBus, ModContainer container) {
        container.registerConfig(ModConfig.Type.COMMON, SoulConfig.SPEC);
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
        LOGGER.info("Soul Commander v0.3.8 integrated: unique skill narutsaka_tensura:soul_commander");
    }

    private static void registerPayloads(RegisterPayloadHandlersEvent event) {
        // 1.6.10: optional, same reason as the command-screen channels:
        // never kick a client over a missing channel on the server.
        PayloadRegistrar registrar = event.registrar("4").optional();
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
        registrar.playToClient(SoulPayloads.AlcmionSync.TYPE, SoulPayloads.AlcmionSync.CODEC,
                (payload, context) -> {
                    if (FMLEnvironment.dist == Dist.CLIENT) {
                        context.enqueueWork(() -> {
                            try {
                                Class.forName("com.santiago.soulcommander.client.SoulClient")
                                        .getMethod("onAlcmionSync", SoulPayloads.AlcmionSync.class)
                                        .invoke(null, payload);
                            } catch (ReflectiveOperationException e) {
                                LOGGER.error("Failed to sync Alcmion form", e);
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
        registrar.playToServer(SoulPayloads.ToggleAngelicFlight.TYPE,
                SoulPayloads.ToggleAngelicFlight.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                        SoulManager.toggleAngelicFlight(player);
                    }
                }));
        registrar.playToServer(SoulPayloads.ConvertAmount.TYPE, SoulPayloads.ConvertAmount.CODEC,
                (payload, context) -> context.enqueueWork(() -> {
                    if (context.player() instanceof net.minecraft.server.level.ServerPlayer player) {
                        SoulManager.onConvertAmountWheel(player, payload.wheelSteps());
                    }
                }));
    }
}
