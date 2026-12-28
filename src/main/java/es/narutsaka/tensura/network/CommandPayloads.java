package es.narutsaka.tensura.network;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import es.narutsaka.tensura.NarutsakaTensura;
/** Interfaz de comandos Nikola/Math (1.6.7). */
public final class CommandPayloads {
    private CommandPayloads(){}
    /** Server -> cliente: abre la interfaz. presets separados por \n. */
    public record OpenScreen(String kind,String title,String info,String presets)
            implements CustomPacketPayload {
        public static final Type<OpenScreen> TYPE=new Type<>(
            ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"open_command_screen"));
        public static final StreamCodec<RegistryFriendlyByteBuf,OpenScreen> CODEC=
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8,OpenScreen::kind,
                ByteBufCodecs.STRING_UTF8,OpenScreen::title,
                ByteBufCodecs.STRING_UTF8,OpenScreen::info,
                ByteBufCodecs.STRING_UTF8,OpenScreen::presets,OpenScreen::new);
        public Type<? extends CustomPacketPayload> type(){ return TYPE; }
    }
    /** Cliente -> servidor: manda un comando/respuesta desde la interfaz. */
    public record RunCommand(String kind,String command) implements CustomPacketPayload {
        public static final Type<RunCommand> TYPE=new Type<>(
            ResourceLocation.fromNamespaceAndPath(NarutsakaTensura.MODID,"run_command"));
        public static final StreamCodec<RegistryFriendlyByteBuf,RunCommand> CODEC=
            StreamCodec.composite(ByteBufCodecs.STRING_UTF8,RunCommand::kind,
                ByteBufCodecs.STRING_UTF8,RunCommand::command,RunCommand::new);
        public Type<? extends CustomPacketPayload> type(){ return TYPE; }
    }
}
