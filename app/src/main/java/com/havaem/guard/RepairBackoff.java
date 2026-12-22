package com.havaem.guard;

/** Slows repairs down when HyperOS keeps removing the item right after it was restored. */
final class RepairBackoff {
    static final long DEBOUNCE_MS = 400L;
    static final long MAX_DELAY_MS = 5L * 60L * 1000L;
    /** Longer than MAX_DELAY_MS, so a continuing fight stays at the slowest rate. */
    static final long QUIET_MS = 2L * MAX_DELAY_MS;
    private static final int FAST_REPAIRS = 3;

    private int repairs;
    private long lastRepairAt;

    void onRepair(long now) {
        repairs = isQuiet(now) ? 1 : repairs + 1;
        lastRepairAt = now;
    }

    /** The first repairs stay fast; after that each one waits four times longer. */
    long delay(long now) {
        if (!isRepeating(now)) return DEBOUNCE_MS;
        int step = Math.min(repairs - FAST_REPAIRS + 1, 5);
        return Math.min(MAX_DELAY_MS, DEBOUNCE_MS << (2 * step));
    }

    boolean isRepeating(long now) {
        return repairs >= FAST_REPAIRS && !isQuiet(now);
    }

    private boolean isQuiet(long now) {
        return now - lastRepairAt > QUIET_MS;
    }
}
