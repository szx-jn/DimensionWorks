package dev.szx.dimensionworks.transfer.client;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

class PortalApertureProjectionTest {
    @Test
    void cameraFitKeepsTheApertureBeyondEveryViewportCorner() {
        double radius = 8.0;
        for (double fov : new double[] {70, 100, 110}) {
            for (double aspect : new double[] {4.0 / 3.0, 16.0 / 9.0, 21.0 / 9.0}) {
                double distance = PortalApertureProjection.cameraDistance(radius, fov, aspect);
                assertTrue(PortalApertureProjection.coversViewport(radius, distance, fov, aspect));
            }
        }
    }

    @Test
    void apertureMapsTheWholeScreenToTheSharedBackgroundAtTheFitDistance() {
        double radius = 8.0;
        double fov = 70;
        double aspect = 16.0 / 9.0;
        double distance = PortalApertureProjection.cameraDistance(radius, fov, aspect);
        double tanHalfFov = Math.tan(Math.toRadians(fov / 2));

        assertEquals(1, PortalApertureProjection.textureScaleX(radius, distance, fov, aspect)
            * radius / (distance * tanHalfFov * aspect), 1.0e-12);
        assertEquals(1, PortalApertureProjection.textureScaleY(radius, distance, fov)
            * radius / (distance * tanHalfFov), 1.0e-12);
    }

    @Test
    void obliqueShowcaseStandOffKeepsTheCircularFrameInsideTheViewport() {
        double radius = TransitPortalModel.OUTER_FRAME_RADIUS_MODEL_UNITS / 16.0
            * TransitPortalModel.VISUAL_SCALE * 1.025;
        for (double fov : new double[] {70, 100, 110}) {
            for (double aspect : new double[] {4.0 / 3.0, 16.0 / 9.0, 21.0 / 9.0}) {
                double standOff = PortalApertureProjection.fullFrameDistance(radius, fov, aspect) * 0.96;
                double planeDistance = standOff * 0.97;
                assertTrue(PortalApertureProjection.fitsFrame(radius, planeDistance, fov, aspect));
            }
        }
    }
}
