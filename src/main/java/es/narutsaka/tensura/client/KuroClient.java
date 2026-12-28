package es.narutsaka.tensura.client;
import com.mojang.blaze3d.vertex.PoseStack;
import es.narutsaka.tensura.NarutsakaTensura;
import es.narutsaka.tensura.entity.KuroCockroachEntity;
import es.narutsaka.tensura.entity.ModEntities;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
/** Registro cliente de la cucaracha Kuro (solo dist CLIENT, via reflexion). */
public class KuroClient {
    public static void register(IEventBus bus) {
        bus.addListener((EntityRenderersEvent.RegisterRenderers ev) ->
            ev.registerEntityRenderer(ModEntities.KURO_COCKROACH.get(), KuroRenderer::new));
    }
    static class KuroRenderer extends MobRenderer<KuroCockroachEntity, KuroCockroachModel> {
        private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            NarutsakaTensura.MODID, "textures/entity/kuro_cockroach.png");
        KuroRenderer(EntityRendererProvider.Context ctx) {
            super(ctx, new KuroCockroachModel(KuroCockroachModel.createLayer().bakeRoot()), 0.6f);
        }
        @Override public ResourceLocation getTextureLocation(KuroCockroachEntity e) { return TEXTURE; }
        @Override protected void scale(KuroCockroachEntity e, PoseStack pose, float partial) {
            // El modelo ya mide 48px (3 bloques); sin escala extra.
            pose.scale(1.0f, 1.0f, 1.0f);
        }
    }
}
