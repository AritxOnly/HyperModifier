package com.aritxonly.myhypermodifier;

/** Display-paced sampling interval for floating navigation backdrops. */
public final class BackdropCaptureCadence {
    public static final String KEY = "navigation_backdrop_refresh_rate";
    public static final int FOLLOW_DISPLAY = -1;

    private BackdropCaptureCadence() {}

    public static int normalize(int rate) {
        switch (rate) {
            case FOLLOW_DISPLAY: case 15: case 30: case 60: case 90: case 120:
                return rate;
            default:
                return FOLLOW_DISPLAY;
        }
    }

    public static long captureIntervalMs(int rate, float displayHz) {
        long displayMs = intervalMs(displayHz);
        return rate == FOLLOW_DISPLAY ? displayMs : Math.max(displayMs, 1000L / rate);
    }

    public static long surfaceDelayMs(int rate, float displayHz, long elapsedMs) {
        // Choreographer already waits for the next vsync at the display rate.
        if (displayHz <= 120f && (rate == FOLLOW_DISPLAY || rate >= displayHz)) return 0L;
        return Math.max(0L, captureIntervalMs(rate, displayHz) - elapsedMs);
    }

    public static long intervalMs(float refreshRate) {
        float validRate = Float.isFinite(refreshRate) && refreshRate > 0f ? refreshRate : 60f;
        return Math.max(4L, (long) (1_000f / Math.min(validRate, 120f)));
    }
}
