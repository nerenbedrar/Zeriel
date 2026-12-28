package es.narutsaka.tensura;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
import net.neoforged.fml.event.lifecycle.FMLCommonSetupEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
@Mod(NarutsakaTensura.MODID)
public class NarutsakaTensura {
    public static final String MODID = "narutsaka_tensura";
    public NarutsakaTensura(IEventBus bus, net.neoforged.fml.ModContainer container) {
        Skills.init();
        Races.init();
        es.narutsaka.tensura.entity.ModEntities.ENTITIES.register(bus);
        bus.addListener(es.narutsaka.tensura.entity.ModEntities::registerAttributes);
        if (net.neoforged.fml.loading.FMLEnvironment.dist == net.neoforged.api.distmarker.Dist.CLIENT) {
            try {
                Class.forName("es.narutsaka.tensura.client.KuroClient")
                    .getMethod("register", IEventBus.class).invoke(null, bus);
            } catch (ReflectiveOperationException ignored) {}
        }
        bus.addListener(NarutsakaTensura::registerPayloads);
        Items.ITEMS.register(bus);
        Items.TABS.register(bus);
        Events.register();
        // Soul Commander (Santiago/Aquarius): config, efecto, paquetes,
        // cliente (capa angelica + rueda Convert) y eventos propios.
        com.santiago.soulcommander.SoulCommanderMod.init(bus,container);
        bus.addListener((FMLCommonSetupEvent ev)->ev.enqueueWork(Races::addToSelector));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent ev)->Races.addToSelector());
    }
    /** Interfaz de comandos Nikola/Math (1.6.7), protocolo propio "1". */
    private static void registerPayloads(
            net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent event){
        var registrar=event.registrar("1");
        registrar.playToClient(es.narutsaka.tensura.network.CommandPayloads.OpenScreen.TYPE,
            es.narutsaka.tensura.network.CommandPayloads.OpenScreen.CODEC,(payload,ctx)->{
                if(net.neoforged.fml.loading.FMLEnvironment.dist
                        ==net.neoforged.api.distmarker.Dist.CLIENT){
                    try{ Class.forName("es.narutsaka.tensura.client.CommandClient")
                        .getMethod("open",es.narutsaka.tensura.network.CommandPayloads.OpenScreen.class)
                        .invoke(null,payload);
                    }catch(ReflectiveOperationException ignored){}
                }
            });
        registrar.playToServer(es.narutsaka.tensura.network.CommandPayloads.RunCommand.TYPE,
            es.narutsaka.tensura.network.CommandPayloads.RunCommand.CODEC,(payload,ctx)->
                ctx.enqueueWork(()->{
                    if(ctx.player() instanceof net.minecraft.server.level.ServerPlayer sp)
                        Behaviors.runCommandScreen(sp,payload.kind(),payload.command());
                }));
    }
}
