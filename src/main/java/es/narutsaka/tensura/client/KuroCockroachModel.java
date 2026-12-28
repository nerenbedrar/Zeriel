package es.narutsaka.tensura.client;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import es.narutsaka.tensura.entity.KuroCockroachEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.util.Mth;
/**
 * Modelo tipo Enderman (alto, brazos/piernas largos) en marron, con dos
 * elitros marrones en la espalda. Altura total del modelo: 48px = 3 bloques
 * (piernas 28 + torso 12 + cabeza 8), sin escala extra.
 */
public class KuroCockroachModel extends EntityModel<KuroCockroachEntity> {
    private final ModelPart head, torso, armL, armR, legL, legR, elytraL, elytraR, antennaL, antennaR;
    public KuroCockroachModel(ModelPart root) {
        this.head = root.getChild("head");
        this.torso = root.getChild("torso");
        this.armL = root.getChild("arm_l");
        this.armR = root.getChild("arm_r");
        this.legL = root.getChild("leg_l");
        this.legR = root.getChild("leg_r");
        this.elytraL = root.getChild("elytra_l");
        this.elytraR = root.getChild("elytra_r");
        this.antennaL = root.getChild("antenna_l");
        this.antennaR = root.getChild("antenna_r");
    }
    public static LayerDefinition createLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        // Cabeza 8x8x8 arriba del todo (y -48..-40)
        root.addOrReplaceChild("head",
            CubeListBuilder.create().texOffs(0, 0).addBox(-4, -8, -4, 8, 8, 8),
            PartPose.offset(0, -40, 0));
        // Antenas de cucaracha
        root.addOrReplaceChild("antenna_l",
            CubeListBuilder.create().texOffs(32, 0).addBox(0, -10, 0, 1, 10, 1),
            PartPose.offsetAndRotation(-2, -47, -3, -0.5f, 0, 0.35f));
        root.addOrReplaceChild("antenna_r",
            CubeListBuilder.create().texOffs(32, 0).addBox(0, -10, 0, 1, 10, 1),
            PartPose.offsetAndRotation(1, -47, -3, -0.5f, 0, -0.35f));
        // Torso 8x12x4 (y -40..-28)
        root.addOrReplaceChild("torso",
            CubeListBuilder.create().texOffs(0, 16).addBox(-4, 0, -2, 8, 12, 4),
            PartPose.offset(0, -40, 0));
        // Brazos largos tipo Enderman 2x26x2 desde los hombros
        root.addOrReplaceChild("arm_l",
            CubeListBuilder.create().texOffs(24, 16).addBox(-1, -2, -1, 2, 26, 2),
            PartPose.offset(-5, -38, 0));
        root.addOrReplaceChild("arm_r",
            CubeListBuilder.create().texOffs(24, 16).addBox(-1, -2, -1, 2, 26, 2),
            PartPose.offset(5, -38, 0));
        // Piernas 2x28x2 (y -28..0, suelo)
        root.addOrReplaceChild("leg_l",
            CubeListBuilder.create().texOffs(24, 44).addBox(-1, 0, -1, 2, 28, 2),
            PartPose.offset(-2, -28, 0));
        root.addOrReplaceChild("leg_r",
            CubeListBuilder.create().texOffs(24, 44).addBox(-1, 0, -1, 2, 28, 2),
            PartPose.offset(2, -28, 0));
        // Elitros marrones: dos laminas en la espalda (z+), abiertas en V
        root.addOrReplaceChild("elytra_l",
            CubeListBuilder.create().texOffs(0, 32).addBox(-7, 0, 0, 7, 22, 1),
            PartPose.offsetAndRotation(0, -39, 2, 0.12f, 0, 0.20f));
        root.addOrReplaceChild("elytra_r",
            CubeListBuilder.create().texOffs(0, 32).addBox(0, 0, 0, 7, 22, 1),
            PartPose.offsetAndRotation(0, -39, 2, 0.12f, 0, -0.20f));
        return LayerDefinition.create(mesh, 64, 64);
    }
    @Override public void setupAnim(KuroCockroachEntity e, float limbSwing,
            float limbSwingAmount, float ageInTicks, float netHeadYaw, float headPitch) {
        this.head.yRot = netHeadYaw * Mth.DEG_TO_RAD;
        this.head.xRot = headPitch * Mth.DEG_TO_RAD;
        float swing = Mth.cos(limbSwing * 0.6662f) * 1.4f * limbSwingAmount;
        this.legL.xRot = swing;
        this.legR.xRot = -swing;
        this.armL.xRot = -swing * 0.7f;
        this.armR.xRot = swing * 0.7f;
        // Elitros con un leve aleteo al andar
        float flap = Mth.sin(ageInTicks * 0.3f) * 0.05f + limbSwingAmount * 0.15f;
        this.elytraL.zRot = 0.20f + flap;
        this.elytraR.zRot = -0.20f - flap;
    }
    @Override public void renderToBuffer(PoseStack pose, VertexConsumer buf,
            int light, int overlay, int color) {
        head.render(pose, buf, light, overlay, color);
        torso.render(pose, buf, light, overlay, color);
        armL.render(pose, buf, light, overlay, color);
        armR.render(pose, buf, light, overlay, color);
        legL.render(pose, buf, light, overlay, color);
        legR.render(pose, buf, light, overlay, color);
        elytraL.render(pose, buf, light, overlay, color);
        elytraR.render(pose, buf, light, overlay, color);
        antennaL.render(pose, buf, light, overlay, color);
        antennaR.render(pose, buf, light, overlay, color);
    }
}
