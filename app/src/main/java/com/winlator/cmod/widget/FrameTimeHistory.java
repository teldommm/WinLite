package com.winlator.cmod.widget;

/** Recent X11 frame intervals for the Modern HUD's ms readout. */
final class FrameTimeHistory {
    private static final long STALL_NS = 1_000_000_000L;
    private static final long AVERAGE_WINDOW_NS = 2_000_000_000L;
    private static final int FRAME_HISTORY_CAPACITY = 5_000;

    private final int[] frameIntervalsNs = new int[FRAME_HISTORY_CAPACITY];
    private int intervalIndex, intervalCount;
    private long lastNs;

    synchronized void add(long timeNs) {
        long elapsedNs = timeNs - lastNs;
        if (lastNs == 0 || elapsedNs < 0 || elapsedNs >= STALL_NS) {
            reset();
        } else if (elapsedNs > 0) {
            frameIntervalsNs[intervalIndex] = (int) elapsedNs;
            intervalIndex = (intervalIndex + 1) % FRAME_HISTORY_CAPACITY;
            intervalCount = Math.min(intervalCount + 1, FRAME_HISTORY_CAPACITY);
        }
        lastNs = timeNs;
    }

    synchronized double averageFrameTimeMs(long nowNs) {
        if (intervalCount == 0 || nowNs - lastNs >= STALL_NS) return 0;

        long sumNs = 0;
        int count = 0;
        int index = intervalIndex;
        // Use the newest complete intervals covering roughly two seconds.
        while (count < intervalCount && sumNs < AVERAGE_WINDOW_NS) {
            if (index == 0) index = FRAME_HISTORY_CAPACITY;
            sumNs += frameIntervalsNs[--index];
            count++;
        }
        return sumNs / (count * 1_000_000.0);
    }

    synchronized void reset() {
        lastNs = 0;
        intervalIndex = 0;
        intervalCount = 0;
    }
}
