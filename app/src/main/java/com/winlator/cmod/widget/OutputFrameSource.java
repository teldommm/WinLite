package com.winlator.cmod.widget;

/**
 * The renderer's output, including generated frames, for the HUD's FPS reading during WFG.
 */
public interface OutputFrameSource {
    /**
     * Snapshot after the latest game batch was queued: total queued frames, queued WFG frames,
     * and the timestamp on the {@link System#nanoTime()} clock. False without WFG or a renderer.
     */
    boolean readFrameCounts(long[] out);
}
