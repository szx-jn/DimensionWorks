package dev.szx.dimensionworks.magicegg.client;

import java.util.function.LongSupplier;

/** 单次注入动画，以单调时钟平滑渲染，只有客户端 tick 能完成并释放。 */
final class InjectionSequence {
    static final int INJECTION_MILLIS = 1200;
    static final int BURST_MILLIS = 250;
    static final int TOTAL_MILLIS = INJECTION_MILLIS + BURST_MILLIS;
    private static final float FLIGHT_PROGRESS = 0.32f;
    private static final float PULSE_PROGRESS = 0.18f;

    enum Stage { IDLE, INJECTION, BURST, COMPLETE, CANCELLED }

    private final LongSupplier nanoTime;
    private Stage stage = Stage.IDLE;
    private long startedAt;

    InjectionSequence() {
        this(System::nanoTime);
    }

    InjectionSequence(LongSupplier nanoTime) {
        this.nanoTime = nanoTime;
    }

    boolean start() {
        if (stage != Stage.IDLE) return false;
        startedAt = nanoTime.getAsLong();
        stage = Stage.INJECTION;
        return true;
    }

    /** 直接跨过卡顿期间已结束的阶段，且仅在首次完成时返回 true。 */
    boolean tick() {
        if (stage != Stage.INJECTION && stage != Stage.BURST) return false;
        long elapsed = elapsedNanos();
        if (elapsed >= TOTAL_MILLIS * 1_000_000L) {
            stage = Stage.COMPLETE;
            return true;
        }
        if (elapsed >= INJECTION_MILLIS * 1_000_000L) stage = Stage.BURST;
        return false;
    }

    void cancel() {
        if (stage != Stage.COMPLETE) stage = Stage.CANCELLED;
    }

    /** 视觉阶段可按帧变化；读取不能完成或重启动画。 */
    Stage stage() {
        if (stage == Stage.INJECTION && elapsedNanos() >= INJECTION_MILLIS * 1_000_000L) {
            return Stage.BURST;
        }
        return stage;
    }

    float progress() {
        if (stage == Stage.IDLE || stage == Stage.CANCELLED) return 0.0f;
        if (stage == Stage.COMPLETE) return 1.0f;
        long elapsed = elapsedNanos();
        long injectionNanos = INJECTION_MILLIS * 1_000_000L;
        long burstNanos = BURST_MILLIS * 1_000_000L;
        return elapsed < injectionNanos ? clamp((float) (elapsed / (double) injectionNanos))
                : clamp((float) ((elapsed - injectionNanos) / (double) burstNanos));
    }

    /** 每张卡片均有独立的出发/抵达时间；数量不会延长总时长。 */
    static float cardProgress(float progress, int index, int count) {
        float start = arrivalProgress(index, count) - FLIGHT_PROGRESS;
        return clamp((progress - start) / FLIGHT_PROGRESS);
    }

    /** 抵达后短促回弹；取最大脉冲而非累加，防止大量效果导致皮蛋无限膨胀。 */
    static float absorptionPulse(float progress, int count) {
        float pulse = 0.0f;
        for (int index = 0; index < count; index++) {
            float age = (progress - arrivalProgress(index, count)) / PULSE_PROGRESS;
            if (age > 0.0f && age < 1.0f) {
                pulse = Math.max(pulse, (float) Math.sin(Math.PI * age));
            }
        }
        return pulse;
    }

    private static float arrivalProgress(int index, int count) {
        return count <= 1 ? 0.62f : 0.38f + 0.44f * index / (count - 1);
    }

    private long elapsedNanos() {
        return Math.max(0L, nanoTime.getAsLong() - startedAt);
    }

    private static float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }
}
