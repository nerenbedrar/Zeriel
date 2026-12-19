package es.narutsaka.tensura;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.fml.common.Mod;
@Mod(NarutsakaTensura.MODID)
public class NarutsakaTensura {
    public static final String MODID = "narutsaka_tensura";
    public NarutsakaTensura(IEventBus bus) {
        Skills.init();
        Races.init();
        Items.ITEMS.register(bus);
        Events.register();
    }
}
