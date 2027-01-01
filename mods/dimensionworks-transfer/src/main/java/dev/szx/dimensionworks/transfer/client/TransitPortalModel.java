package dev.szx.dimensionworks.transfer.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import dev.szx.dimensionworks.transfer.WDTransfer;
import dev.szx.dimensionworks.transfer.flight.TransitPortalVisualEntity;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;
import net.minecraft.client.model.geom.builders.CubeListBuilder;
import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.model.geom.builders.MeshDefinition;
import net.minecraft.client.model.geom.builders.PartDefinition;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.resources.ResourceLocation;

/** Runtime adaptation of the editable Blockbench transit portal model. */
final class TransitPortalModel extends EntityModel<TransitPortalVisualEntity> {
    static final float VISUAL_SCALE = 1.2f;
    static final float OUTER_FRAME_RADIUS_MODEL_UNITS = 180;
    static final float APERTURE_RADIUS_BLOCKS = 60 / 16.0f;
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/entity/transit_portal.png");
    static final ModelLayerLocation LAYER = new ModelLayerLocation(
        ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "transit_portal"), "main");

    private final ModelPart stator;
    private final ModelPart rotor;
    private final ModelPart iris;
    private final ModelPart conduits;

    TransitPortalModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        stator = root.getChild("stator");
        rotor = root.getChild("rotor");
        iris = root.getChild("iris");
        conduits = root.getChild("conduits");
    }

    static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition stator = root.addOrReplaceChild("stator", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition rotor = root.addOrReplaceChild("rotor", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition iris = root.addOrReplaceChild("iris", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition conduits = root.addOrReplaceChild("conduits", CubeListBuilder.create(), PartPose.ZERO);

        // Forged graphite stator, outer calibration track, and the fixed inner guide.
        addRing(stator, "outer_armour", 18, 150, 52, 34, 38, 0, 0, 0, 0);
        addRing(stator, "calibration_rail", 20, 170, 50, 9, 16, 2, 0.5, 192, 0);
        addRing(stator, "inner_rail", 16, 124, 50, 14, 18, 1, 0, 0, 128);
        for (int i = 0; i < 6; i++) {
            double angle = Math.PI * 2 * i / 6.0;
            double x = 150 * Math.cos(angle);
            double y = 150 * Math.sin(angle);
            addCube(stator, "radial_lock_arm_" + i,
                137 * Math.cos(angle), 137 * Math.sin(angle), 0,
                44, 18, 28, angle, 0, 256);
            addCube(stator, "logistics_lock_" + i, x, y, 0,
                42, 46, 40, angle + Math.PI / 2, 144, 128);
            addCube(stator, "lock_brass_insert_" + i, x, y, -21.5,
                36, 30, 3, angle + Math.PI / 2, 192, 0);
            addCube(stator, "lock_ceramic_inset_" + i, x, y, -23.5,
                22, 14, 2, angle + Math.PI / 2, 336, 0);
        }

        // Independently animated payload rotor and inner iris leave a clear 60-unit bore.
        addRing(rotor, "rotor_arc", 14, 100, 50, 24, 30, -5, 0, 160, 256);
        for (int i = 0; i < 7; i++) {
            double angle = Math.PI * 2 * (i + 0.5) / 7.0;
            addCube(rotor, "rotor_tooth_" + i,
                99 * Math.cos(angle), 99 * Math.sin(angle), -5,
                18, 27, 12, angle + Math.PI / 2, 160, 256);
        }
        addRing(iris, "iris_arc", 12, 72, 38, 12, 18, -3, 0, 320, 256);

        // Six ceramic energy nodes and bus bars align with the logistics lock seats.
        for (int i = 0; i < 6; i++) {
            double angle = Math.PI * 2 * i / 6.0;
            addCube(conduits, "field_node_" + i,
                150 * Math.cos(angle), 150 * Math.sin(angle), -23,
                14, 16, 8, angle + Math.PI / 2, 0, 384);
            addCube(conduits, "bus_bar_" + i,
                137 * Math.cos(angle), 137 * Math.sin(angle), -20,
                20, 5, 6, angle, 80, 384);
        }
        addRing(conduits, "bore_field_arc", 24, 65, 10, 4, 5, -7, 0, 0, 384);

        return LayerDefinition.create(mesh, 512, 512);
    }

    private static void addRing(PartDefinition parent, String prefix, int segments,
                                double radius, double length, double thickness, double depth,
                                double z, double phase, int textureU, int textureV) {
        for (int i = 0; i < segments; i++) {
            double angle = Math.PI * 2 * (i + phase) / segments;
            addCube(parent, prefix + "_" + i,
                radius * Math.cos(angle), radius * Math.sin(angle), z,
                length, thickness, depth, angle + Math.PI / 2, textureU, textureV);
        }
    }

    private static void addCube(PartDefinition parent, String name, double x, double y, double z,
                                double length, double thickness, double depth, double rotation,
                                int textureU, int textureV) {
        parent.addOrReplaceChild(name,
            CubeListBuilder.create().texOffs(textureU, textureV).addBox(
                (float) (-length / 2), (float) (-thickness / 2), (float) (-depth / 2),
                (float) length, (float) thickness, (float) depth),
            PartPose.offsetAndRotation((float) x, (float) y, (float) z, 0, 0, (float) rotation));
    }

    void animate(long elapsedMillis) {
        rotor.zRot = -elapsedMillis * 0.00031f;
        iris.zRot = elapsedMillis * 0.00072f;
    }

    void renderStator(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        renderStator(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    void renderStator(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay, int color) {
        stator.render(pose, vertices, packedLight, packedOverlay, color);
    }

    void renderRotor(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        renderRotor(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    void renderRotor(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay, int color) {
        rotor.render(pose, vertices, packedLight, packedOverlay, color);
    }

    void renderIris(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        renderIris(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    void renderIris(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay, int color) {
        iris.render(pose, vertices, packedLight, packedOverlay, color);
    }

    void renderConduits(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        conduits.render(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    void renderConduitGlow(PoseStack pose, VertexConsumer vertices, int packedLight,
                           int packedOverlay, long elapsedMillis) {
        for (int i = 0; i < 6; i++) {
            float wave = (float) (0.5 + 0.5 * Math.sin(elapsedMillis * 0.0035 - i * 0.82));
            int alpha = (int) (52 + 136 * wave);
            int color = net.minecraft.util.FastColor.ARGB32.color(alpha, 142, 223, 213);
            conduits.getChild("field_node_" + i).render(pose, vertices, packedLight, packedOverlay, color);
            conduits.getChild("bus_bar_" + i).render(pose, vertices, packedLight, packedOverlay, color);
        }
        for (int i = 0; i < 24; i++) {
            float wave = (float) (0.5 + 0.5 * Math.sin(elapsedMillis * 0.004 - i * 0.38));
            int alpha = (int) (88 + 156 * wave);
            int color = net.minecraft.util.FastColor.ARGB32.color(alpha, 97, 229, 221);
            conduits.getChild("bore_field_arc_" + i).render(pose, vertices, packedLight, packedOverlay, color);
        }
    }

    @Override
    public void setupAnim(TransitPortalVisualEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {}

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer vertices,
                               int packedLight, int packedOverlay, int color) {
        renderStator(pose, vertices, packedLight, packedOverlay);
        renderRotor(pose, vertices, packedLight, packedOverlay);
        renderIris(pose, vertices, packedLight, packedOverlay);
        renderConduits(pose, vertices, packedLight, packedOverlay);
    }
}
