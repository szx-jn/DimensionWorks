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
    static final ResourceLocation TEXTURE = ResourceLocation.fromNamespaceAndPath(
        WDTransfer.MOD_ID, "textures/entity/transit_portal.png");
    static final ModelLayerLocation LAYER = new ModelLayerLocation(
        ResourceLocation.fromNamespaceAndPath(WDTransfer.MOD_ID, "transit_portal"), "main");

    private final ModelPart aperture;
    private final ModelPart stator;
    private final ModelPart rotor;
    private final ModelPart iris;
    private final ModelPart conduits;

    TransitPortalModel(ModelPart root) {
        super(RenderType::entityCutoutNoCull);
        aperture = root.getChild("aperture");
        stator = root.getChild("stator");
        rotor = root.getChild("rotor");
        iris = root.getChild("iris");
        conduits = root.getChild("conduits");
    }

    static LayerDefinition createBodyLayer() {
        MeshDefinition mesh = new MeshDefinition();
        PartDefinition root = mesh.getRoot();
        PartDefinition aperture = root.addOrReplaceChild("aperture", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition stator = root.addOrReplaceChild("stator", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition rotor = root.addOrReplaceChild("rotor", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition iris = root.addOrReplaceChild("iris", CubeListBuilder.create(), PartPose.ZERO);
        PartDefinition conduits = root.addOrReplaceChild("conduits", CubeListBuilder.create(), PartPose.ZERO);

        // The Blockbench surface uses box UV so both sides show the same round rift aperture.
        aperture.addOrReplaceChild("rift_surface",
            CubeListBuilder.create().texOffs(0, 0).addBox(-110, -110, -1, 220, 220, 2), PartPose.ZERO);

        // Fixed outer structure: 20 armored arcs, a 16-piece inner rail, radial braces, and service housings.
        addRing(stator, "outer_arc", 20, 146, 49, 20, 24, 0, 0, 256, 0);
        addRing(stator, "inner_rail", 16, 121, 50, 9, 16, 1, 0.5, 64, 320);
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2 * i / 8.0;
            addCube(stator, "radial_brace_" + i,
                133 * Math.cos(angle), 133 * Math.sin(angle), 0,
                32, 8, 14, angle, 0, 384);
            double housingAngle = Math.PI * 2 * (i + 0.5) / 8.0;
            addCube(stator, "service_housing_" + i,
                143 * Math.cos(housingAngle), 143 * Math.sin(housingAngle), 0,
                30, 24, 26, housingAngle + Math.PI / 2, 96, 256);
        }

        // Two independently animated rings surround a clear center for the player's light orb.
        addRing(rotor, "rotor_arc", 16, 105, 44, 11, 13, -4, 0.5, 128, 384);
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2 * i / 8.0;
            addCube(rotor, "rotor_tooth_" + i,
                99 * Math.cos(angle), 99 * Math.sin(angle), -5,
                14, 25, 9, angle + Math.PI / 2, 256, 256);
        }
        addRing(iris, "iris_arc", 12, 70, 39, 9, 11, -3, 0.5, 64, 384);

        // Eight emissive field nodes and their short bus bars carry the cyan accent color.
        for (int i = 0; i < 8; i++) {
            double angle = Math.PI * 2 * i / 8.0;
            addCube(conduits, "field_node_" + i,
                132 * Math.cos(angle), 132 * Math.sin(angle), -2,
                20, 22, 15, angle + Math.PI / 2, 256, 320);
            addCube(conduits, "bus_bar_" + i,
                118 * Math.cos(angle), 118 * Math.sin(angle), -2,
                16, 4, 7, angle, 320, 320);
        }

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
        rotor.zRot = elapsedMillis * 0.00038f;
        iris.zRot = -elapsedMillis * 0.00072f;
        aperture.zRot = elapsedMillis * 0.00012f;
    }

    void renderStator(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        stator.render(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    void renderRotor(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        rotor.render(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    void renderIris(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        iris.render(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    void renderConduits(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        conduits.render(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    void renderAperture(PoseStack pose, VertexConsumer vertices, int packedLight, int packedOverlay) {
        aperture.render(pose, vertices, packedLight, packedOverlay, 0xFFFFFFFF);
    }

    @Override
    public void setupAnim(TransitPortalVisualEntity entity, float limbSwing, float limbSwingAmount,
                          float ageInTicks, float netHeadYaw, float headPitch) {}

    @Override
    public void renderToBuffer(PoseStack pose, VertexConsumer vertices,
                               int packedLight, int packedOverlay, int color) {
        renderAperture(pose, vertices, packedLight, packedOverlay);
        renderStator(pose, vertices, packedLight, packedOverlay);
        renderRotor(pose, vertices, packedLight, packedOverlay);
        renderIris(pose, vertices, packedLight, packedOverlay);
        renderConduits(pose, vertices, packedLight, packedOverlay);
    }
}
