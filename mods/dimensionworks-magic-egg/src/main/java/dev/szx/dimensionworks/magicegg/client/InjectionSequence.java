package dev.szx.dimensionworks.magicegg.client;

/** 注入动画的单次生命周期；渲染只读取进度，不能推进或重新开始它。 */
final class InjectionSequence {
    static final int INJECTION_TICKS = 24;
    static final int BURST_TICKS = 6;

    enum Stage { IDLE, INJECTION, BURST, COMPLETE, CANCELLED }

    private Stage stage = Stage.IDLE;
    private int ticks;

    boolean start() {
        if (stage != Stage.IDLE) return false;
        stage = Stage.INJECTION;
        return true;
    }

    /** 仅在首次完成的 tick 返回 true，调用方据此提交效果并关闭界面。 */
    boolean tick() {
        if (stage == Stage.INJECTION && ++ticks >= INJECTION_TICKS) {
            stage = Stage.BURST;
            ticks = 0;
        } else if (stage == Stage.BURST && ++ticks >= BURST_TICKS) {
            stage = Stage.COMPLETE;
            ticks = BURST_TICKS;
            return true;
        }
        return false;
    }

    void cancel() {
        if (stage != Stage.COMPLETE) stage = Stage.CANCELLED;
    }

    Stage stage() { return stage; }
    int ticks() { return ticks; }

    float progress(float partialTick) {
        return switch (stage) {
            case IDLE, CANCELLED -> 0.0f;
            case COMPLETE -> 1.0f;
            case INJECTION -> clamp((ticks + partialTick) / INJECTION_TICKS);
            case BURST -> clamp((ticks + partialTick) / BURST_TICKS);
        };
    }

    private static float clamp(float value) {
        return Math.max(0.0f, Math.min(1.0f, value));
    }
}
