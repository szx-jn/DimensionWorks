package dev.szx.dimensionworks.transfer.client;

/** Perspective calculations for filling the viewport with the portal aperture. */
final class PortalApertureProjection {
    private static final double VIEWPORT_COVERAGE_MARGIN = 0.72;

    private PortalApertureProjection() {}

    static double cameraDistance(double apertureRadius, double verticalFovDegrees, double aspectRatio) {
        double halfDiagonalFactor = Math.tan(Math.toRadians(verticalFovDegrees / 2))
            * Math.hypot(1, aspectRatio);
        return apertureRadius * VIEWPORT_COVERAGE_MARGIN / halfDiagonalFactor;
    }

    static double fullFrameDistance(double frameRadius, double verticalFovDegrees, double aspectRatio) {
        double limitingViewportFactor = Math.tan(Math.toRadians(verticalFovDegrees / 2))
            * Math.min(1, aspectRatio);
        return frameRadius * 1.2 / limitingViewportFactor;
    }

    static double textureScaleX(double apertureRadius, double cameraDistance,
                                double verticalFovDegrees, double aspectRatio) {
        return cameraDistance * Math.tan(Math.toRadians(verticalFovDegrees / 2)) * aspectRatio
            / apertureRadius;
    }

    static double textureScaleY(double apertureRadius, double cameraDistance, double verticalFovDegrees) {
        return cameraDistance * Math.tan(Math.toRadians(verticalFovDegrees / 2)) / apertureRadius;
    }

    static boolean coversViewport(double apertureRadius, double cameraDistance,
                                  double verticalFovDegrees, double aspectRatio) {
        double viewportHalfDiagonal = cameraDistance * Math.tan(Math.toRadians(verticalFovDegrees / 2))
            * Math.hypot(1, aspectRatio);
        return viewportHalfDiagonal < apertureRadius;
    }

    static boolean fitsFrame(double frameRadius, double cameraDistance,
                             double verticalFovDegrees, double aspectRatio) {
        double limitingViewportRadius = cameraDistance * Math.tan(Math.toRadians(verticalFovDegrees / 2))
            * Math.min(1, aspectRatio);
        return frameRadius < limitingViewportRadius;
    }
}
