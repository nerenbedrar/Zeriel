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
        Items.ITEMS.register(bus);
        Items.TABS.register(bus);
        Events.register();
        // Soul Commander (Santiago/Aquarius): config, efecto, paquetes,
        // cliente (capa angelica + rueda Convert) y eventos propios.
        com.santiago.soulcommander.SoulCommanderMod.init(bus,container);
        bus.addListener((FMLCommonSetupEvent ev)->ev.enqueueWork(Races::addToSelector));
        NeoForge.EVENT_BUS.addListener((ServerStartingEvent ev)->Races.addToSelector());
    }
}
