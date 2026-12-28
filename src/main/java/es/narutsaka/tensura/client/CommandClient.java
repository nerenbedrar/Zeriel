package es.narutsaka.tensura.client;
import es.narutsaka.tensura.network.CommandPayloads;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.PacketDistributor;
/** Interfaz especial de comandos de Nikola y Math: salen comandos
    predefinidos, un clic y se mandan; tambien caja para escribir el tuyo. */
public final class CommandClient {
    private CommandClient(){}
    public static void open(CommandPayloads.OpenScreen p){
        Minecraft.getInstance().setScreen(new CommandScreen(p));
    }
    static class CommandScreen extends Screen {
        private final CommandPayloads.OpenScreen data;
        private EditBox box;
        CommandScreen(CommandPayloads.OpenScreen d){ super(Component.literal(d.title())); data=d; }
        protected void init(){
            int cx=width/2;
            box=new EditBox(font,cx-150,54,300,20,
                Component.literal(data.kind().equals("math")?"Resultado":"Comando"));
            box.setMaxLength(256);
            addRenderableWidget(box);
            setInitialFocus(box);
            addRenderableWidget(Button.builder(Component.literal("Mandar"),b->send(box.getValue()))
                .bounds(cx-150,78,145,20).build());
            addRenderableWidget(Button.builder(Component.literal("Cerrar"),b->onClose())
                .bounds(cx+5,78,145,20).build());
            String[] presets=data.presets().isBlank()?new String[0]:data.presets().split("\n");
            int y=106;
            for(String preset:presets){
                if(y>height-24) break;
                String label=preset.length()>52?preset.substring(0,52):preset;
                addRenderableWidget(Button.builder(Component.literal(label),b->send(preset))
                    .bounds(cx-150,y,300,20).build());
                y+=23;
            }
        }
        private void send(String cmd){
            if(cmd==null||cmd.isBlank()) return;
            PacketDistributor.sendToServer(new CommandPayloads.RunCommand(data.kind(),cmd.trim()));
            onClose();
        }
        public boolean keyPressed(int key,int scan,int mods){
            if(key==257||key==335){ send(box.getValue()); return true; } // Enter
            return super.keyPressed(key,scan,mods);
        }
        public void render(GuiGraphics g,int mx,int my,float pt){
            super.render(g,mx,my,pt);
            g.drawCenteredString(font,title,width/2,16,0xFFFFFF);
            String[] lines=data.info().split("\n");
            for(int i=0;i<lines.length;i++)
                g.drawCenteredString(font,lines[i],width/2,30+i*11,0xA0FFA0);
        }
        public boolean isPauseScreen(){ return false; }
    }
}
