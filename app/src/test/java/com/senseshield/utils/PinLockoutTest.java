package com.senseshield.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PinLockoutTest {

    private static final long SEC = 1000L;

    @Test
    public void noLockForFirstFourFailures() {
        for (int i = 0; i <= 4; i++) assertEquals(0L, PinLockout.lockDurationMs(i));
    }

    @Test
    public void lockStartsAtThirtySecondsOnFifthFailureThenDoubles() {
        assertEquals(30 * SEC,  PinLockout.lockDurationMs(5));
        assertEquals(60 * SEC,  PinLockout.lockDurationMs(6));
        assertEquals(120 * SEC, PinLockout.lockDurationMs(7));
        assertEquals(240 * SEC, PinLockout.lockDurationMs(8));
        assertEquals(480 * SEC, PinLockout.lockDurationMs(9));
    }

    @Test
    public void lockIsCappedAtFifteenMinutesEvenForHugeCounts() {
        assertEquals(PinLockout.MAX_LOCK_MS, PinLockout.lockDurationMs(10));
        assertEquals(PinLockout.MAX_LOCK_MS, PinLockout.lockDurationMs(50));
        assertEquals(PinLockout.MAX_LOCK_MS, PinLockout.lockDurationMs(Integer.MAX_VALUE));
    }

    @Test
    public void durationNeverDecreasesAsFailuresGrow() {
        long prev = 0;
        for (int i = 0; i < 100; i++) {
            long d = PinLockout.lockDurationMs(i);
            assertTrue(d >= prev);
            prev = d;
        }
    }

    // ── remainingMs ───────────────────────────────────────────────────────────

    @Test
    public void remaining_countsDownOnMonotonicClock() {
        // 30s lock started at elapsed=1000; 10s later → 20s left.
        assertEquals(20 * SEC, PinLockout.remainingMs(30 * SEC, 1000, 5000, 11_000, 9000));
    }

    @Test
    public void remaining_isZeroOnceLockExpired() {
        assertEquals(0L, PinLockout.remainingMs(30 * SEC, 1000, 5000, 40_000, 9000));
        assertEquals(0L, PinLockout.remainingMs(30 * SEC, 1000, 5000, 31_000, 9000)); // exactly over
    }

    @Test
    public void remaining_isZeroWhenThereIsNoLock() {
        assertEquals(0L, PinLockout.remainingMs(0, 0, 0, 500, 500));
    }

    @Test
    public void changingWallClockDoesNotShortenLock() {
        // Same boot: 10s really passed, but the wall clock was moved forward a day.
        long dayAhead = 24L * 60 * 60 * 1000;
        assertEquals(20 * SEC,
                PinLockout.remainingMs(30 * SEC, 1000, 5000, 11_000, 5000 + dayAhead));
    }

    @Test
    public void afterReboot_fallsBackToWallClock() {
        // Monotonic clock restarted (now < start). Wall clock says 12s have passed.
        assertEquals(18 * SEC, PinLockout.remainingMs(30 * SEC, 500_000, 100_000, 2_000, 112_000));
    }

    @Test
    public void afterReboot_wallClockMovedBack_neverExceedsOriginalLock() {
        // Wall clock set far into the past after reboot must not create a huge wait.
        assertEquals(30 * SEC, PinLockout.remainingMs(30 * SEC, 500_000, 100_000, 2_000, 0));
    }

    // ── formatWait ────────────────────────────────────────────────────────────

    @Test
    public void formatWait_roundsUpAndPluralises() {
        assertEquals("1 second",   PinLockout.formatWait(1));
        assertEquals("1 second",   PinLockout.formatWait(1000));
        assertEquals("30 seconds", PinLockout.formatWait(30_000));
        assertEquals("1 minute",   PinLockout.formatWait(60_000));
        assertEquals("2 minutes",  PinLockout.formatWait(61_000));
        assertEquals("15 minutes", PinLockout.formatWait(PinLockout.MAX_LOCK_MS));
    }
}
