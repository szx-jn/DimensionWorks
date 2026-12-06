package dev.szx.dimensionworks.transfer.client;

import net.minecraft.client.model.PlayerModel;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.geom.PartPose;

public final class ParcelThrowRig {
    private ParcelThrowRig() {}

    static void apply(PlayerModel<?> model, ParcelThrowMotion.Pose pose) {
        setUpper(model.body, pose, 0, pose.waist());
        setUpper(model.head, pose, 0, pose.waist());
        setUpper(model.leftArm, pose, pose.shoulderY(), pose.handAngle());
        setUpper(model.rightArm, pose, pose.shoulderY(), pose.handAngle());
        model.leftLeg.resetPose();
        model.rightLeg.resetPose();
        model.jacket.copyFrom(model.body);
        model.hat.copyFrom(model.head);
        model.leftSleeve.copyFrom(model.leftArm);
        model.rightSleeve.copyFrom(model.rightArm);
        model.leftPants.copyFrom(model.leftLeg);
        model.rightPants.copyFrom(model.rightLeg);
    }

    private static void setUpper(ModelPart part, ParcelThrowMotion.Pose pose, double y, double pitch) {
        var pivot = pose.upperBody(y);
        part.setPos(part.getInitialPose().x, (float) pivot.y, (float) pivot.z);
        part.setRotation((float) Math.toRadians(pitch), 0, 0);
    }

    public static void withRestoredPose(PlayerModel<?> model, Runnable render) {
        ModelPart[] parts = {model.body, model.head, model.leftArm, model.rightArm, model.leftLeg, model.rightLeg,
            model.jacket, model.hat, model.leftSleeve, model.rightSleeve, model.leftPants, model.rightPants};
        SavedPart[] previous = new SavedPart[parts.length];
        for (int i = 0; i < parts.length; i++) previous[i] = new SavedPart(parts[i]);
        try {
            render.run();
        } finally {
            for (var part : previous) part.restore();
        }
    }

    private record SavedPart(ModelPart model, PartPose pose, float xScale, float yScale, float zScale) {
        SavedPart(ModelPart part) {
            this(part, part.storePose(), part.xScale, part.yScale, part.zScale);
        }

        void restore() {
            model.loadPose(pose);
            model.xScale = xScale;
            model.yScale = yScale;
            model.zScale = zScale;
        }
    }
}
