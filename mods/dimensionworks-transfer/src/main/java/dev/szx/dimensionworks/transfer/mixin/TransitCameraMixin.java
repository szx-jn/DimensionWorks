package dev.szx.dimensionworks.transfer.mixin;

import dev.szx.dimensionworks.transfer.client.TransitSequence;
import net.minecraft.client.Camera;
import net.minecraft.world.phys.Vec3;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(Camera.class)
public abstract class TransitCameraMixin {
    @Shadow protected abstract void setPosition(double x, double y, double z);
    @Shadow protected abstract void setRotation(float yaw, float pitch);
    @Shadow public abstract Vec3 getPosition();
    @Shadow public abstract float getYRot();

    @Inject(method = "setup", at = @At("TAIL"))
    private void dimensionworks$followParcelBeam(net.minecraft.world.level.BlockGetter level,
                                                  net.minecraft.world.entity.Entity entity,
                                                  boolean detached, boolean mirrored, float partialTick,
                                                  CallbackInfo callback) {
        var opening = dev.szx.dimensionworks.transfer.client.StationOpening.camera();
        if (opening != null) {
            Vec3 pos = opening.absolutePosition();
            setPosition(pos.x, pos.y, pos.z);
            setRotation(opening.yaw(), opening.pitch());
            return;
        }
        var parcelFrame = dev.szx.dimensionworks.transfer.client.ParcelThrowClient.cameraFrame();
        if (parcelFrame != null) {
            Vec3 pos = parcelFrame.absolutePosition();
            setPosition(pos.x, pos.y, pos.z);
            setRotation(parcelFrame.yaw(), parcelFrame.pitch());
            return;
        }
        var selfDeliveryFrame = dev.szx.dimensionworks.transfer.client.SelfDeliveryClient.cameraFrame();
        if (selfDeliveryFrame != null) {
            Vec3 pos = selfDeliveryFrame.absolutePosition();
            setPosition(pos.x, pos.y, pos.z);
            setRotation(selfDeliveryFrame.yaw(), selfDeliveryFrame.pitch());
            return;
        }
        TransitSequence.CameraFrame frame = TransitSequence.cameraFrame(partialTick);
        if (frame == null) return;
        if (frame.absolute()) {
            Vec3 pos = frame.absolutePosition();
            if (TransitSequence.landingActive()) {
                pos = TransitSequence.clipLandingCamera(pos, level, entity);
            }
            setPosition(pos.x, pos.y, pos.z);
        }
        float yaw = Float.isNaN(frame.yaw()) ? getYRot() : frame.yaw();
        setRotation(yaw, frame.pitch());
    }
}
