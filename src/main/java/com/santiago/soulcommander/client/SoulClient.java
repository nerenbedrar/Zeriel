package com.santiago.soulcommander.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.santiago.soulcommander.SoulCommanderMod;
import com.santiago.soulcommander.network.SoulPayloads;
import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.player.AbstractClientPlayer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.entity.LivingEntityRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.player.PlayerRenderer;
import net.minecraft.resources.ResourceLocation;
import net.neoforged.bus.api.IEventBus;
import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.minecraft.world.entity.Entity;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderHandEvent;
import net.neoforged.neoforge.client.event.RenderPlayerEvent;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

/**
 * Angelic model change: wings sprouting from a back halo, horns and a halo,
 * added to the player model after purifying a Majin above the EP threshold.
 * Original box geometry + original texture.
 */
public final class SoulClient {
    private SoulClient() {}

    private static final Set<UUID> ANGELIC = ConcurrentHashMap.newKeySet();
    /** Host entity id while possessing (coexistence); -1 = own camera. */
    private static volatile int possessHostId = -1;
    private static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
            SoulCommanderMod.MODID, "textures/entity/angelic_form.png");

    public static void register(IEventBus modBus) {
        modBus.addListener(SoulClient::onAddLayers);
        NeoForge.EVENT_BUS.addListener(SoulClient::onMouseScroll);
        NeoForge.EVENT_BUS.addListener(SoulClient::onClientTick);
        NeoForge.EVENT_BUS.addListener(SoulClient::onRenderPlayer);
        NeoForge.EVENT_BUS.addListener(SoulClient::onRenderHand);
    }

    /**
     * Convert A (Santiago, 2026-12-28): shift + hold the skill (ability slot)
     * key + mouse wheel changes the selected Convert amount instead of the
     * hotbar slot. Sneak + Convert activation still inverts direction.
     * Limit: ManasCore exposes no client getter for the skill's current mode,
     * so the gesture works while holding any ability slot key; the server
     * only stores the amount and Convert uses it. The amount has no maximum.
     */
    private static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.screen != null || !mc.player.isShiftKeyDown()) return;
        double delta = event.getScrollDeltaY();
        if (delta == 0) return;
        boolean holdingSkillKey;
        try {
            holdingSkillKey = io.github.manasmods.tensura.client.TensuraKeybinds.ACTIVATE_SLOT_1.isDown()
                    || io.github.manasmods.tensura.client.TensuraKeybinds.ACTIVATE_SLOT_2.isDown()
                    || io.github.manasmods.tensura.client.TensuraKeybinds.ACTIVATE_SLOT_3.isDown();
        } catch (Throwable t) {
            return;
        }
        if (!holdingSkillKey) return;
        event.setCanceled(true);
        int steps = delta > 0 ? 1 : -1;
        PacketDistributor.sendToServer(new SoulPayloads.ConvertAmount(steps));
    }

    /**
     * Possess camera (Santiago real-client test, 2026-12-28): while
     * possessing, the camera entity is the host mob, so the view is the
     * mob's own perspective and mouse look cannot swing it around freely
     * (vanilla mouse rotates the player, not the camera entity; we also
     * re-lock the player rotation to the host every client tick). The
     * player model and first-person hand are not rendered. Limit: this is
     * vanilla camera-entity behaviour, so third-person (F5) still orbits
     * the host body and the host model itself is what you see there; the
     * exact eye height is the host's. Takeover/detach restores own camera.
     */
    public static void onPossessCamera(SoulPayloads.PossessCamera payload) {
        possessHostId = payload.active() ? payload.hostEntityId() : -1;
        if (possessHostId < 0) {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && mc.getCameraEntity() != mc.player) {
                mc.setCameraEntity(mc.player);
            }
        }
    }

    private static void onClientTick(ClientTickEvent.Post event) {
        if (possessHostId < 0) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        Entity host = mc.level.getEntity(possessHostId);
        if (host == null || !host.isAlive()) return;
        if (mc.getCameraEntity() != host) mc.setCameraEntity(host);
        // No free look: keep the wielder's rotation glued to the host's.
        mc.player.setYRot(host.getYRot());
        mc.player.setYHeadRot(host.getYHeadRot());
        mc.player.setXRot(host.getXRot());
        mc.player.setInvisible(true);
    }

    private static void onRenderPlayer(RenderPlayerEvent.Pre event) {
        if (possessHostId >= 0
                && event.getEntity() == Minecraft.getInstance().player) {
            event.setCanceled(true); // player model hidden while possessing
        }
    }

    private static void onRenderHand(RenderHandEvent event) {
        if (possessHostId >= 0) event.setCanceled(true);
    }

    public static void onWingsSync(SoulPayloads.WingsSync payload) {
        if (payload.angelic()) ANGELIC.add(payload.player());
        else ANGELIC.remove(payload.player());
    }

    private static void onAddLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            PlayerRenderer renderer = event.getSkin(skin);
            if (renderer != null) {
                renderer.addLayer(new AngelicLayer(renderer));
            }
        }
    }

    private static ModelPart buildPart() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // Back halo: ring of small boxes behind the torso.
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float x = (float) (Math.cos(a) * 7);
            float y = (float) (Math.sin(a) * 7);
            root.addOrReplaceChild("back_halo_" + i,
                    CubeListBuilder.create().texOffs(0, 0).addBox(-1, -1, 0, 2, 2, 1),
                    PartPose.offset(x, -6 + y, 4));
        }
        // Wings: three feather slabs per side, angled up/out from the back halo.
        for (int side = -1; side <= 1; side += 2) {
            for (int f = 0; f < 3; f++) {
                root.addOrReplaceChild("wing_" + side + "_" + f,
                        CubeListBuilder.create().texOffs(0, 16)
                                .addBox(0, 0, 0, 14 - f * 3, 3, 1),
                        PartPose.offsetAndRotation(side * 3, -12 + f * 4, 4,
                                0, side * -0.5f, side * (0.55f - f * 0.22f)));
            }
        }
        // Horns.
        root.addOrReplaceChild("horn_l",
                CubeListBuilder.create().texOffs(0, 32).addBox(0, 0, 0, 2, 6, 2),
                PartPose.offsetAndRotation(-4, -30, 0, 0, 0, 0.35f));
        root.addOrReplaceChild("horn_r",
                CubeListBuilder.create().texOffs(0, 32).addBox(0, 0, 0, 2, 6, 2),
                PartPose.offsetAndRotation(2, -30, 0, 0, 0, -0.35f));
        // Halo above the head.
        for (int i = 0; i < 8; i++) {
            double a = i * Math.PI / 4;
            float x = (float) (Math.cos(a) * 4);
            float z = (float) (Math.sin(a) * 4);
            root.addOrReplaceChild("halo_" + i,
                    CubeListBuilder.create().texOffs(0, 0).addBox(-1, 0, -1, 2, 1, 2),
                    PartPose.offset(x, -34, z));
        }
        return LayerDefinition.create(mesh, 64, 64).bakeRoot();
    }

    static final class AngelicLayer extends RenderLayer<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> {
        private final ModelPart part = buildPart();

        AngelicLayer(RenderLayerParent<AbstractClientPlayer, PlayerModel<AbstractClientPlayer>> parent) {
            super(parent);
        }

        @Override
        public void render(PoseStack poseStack, MultiBufferSource buffer, int packedLight,
                           AbstractClientPlayer player, float limbSwing, float limbSwingAmount,
                           float partialTick, float ageInTicks, float netHeadYaw, float headPitch) {
            if (!ANGELIC.contains(player.getUUID()) || player.isInvisible()) return;
            VertexConsumer consumer = buffer.getBuffer(RenderType.entityCutoutNoCull(TEXTURE));
            poseStack.pushPose();
            getParentModel().body.translateAndRotate(poseStack);
            part.render(poseStack, consumer, packedLight,
                    LivingEntityRenderer.getOverlayCoords(player, 0));
            poseStack.popPose();
        }
    }
}
