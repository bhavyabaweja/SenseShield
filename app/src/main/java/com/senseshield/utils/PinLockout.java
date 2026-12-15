package com.senseshield.utils;

import android.content.Context;
import android.content.SharedPreferences;
import android.os.SystemClock;

/**
 * PinLockout.java
 * Throttles caregiver-PIN guessing. After {@value #FREE_ATTEMPTS} consecutive wrong
 * PINs the dashboard locks for 30 seconds, and each further wrong PIN doubles the
 * wait (30s, 1m, 2m, 4m, 8m) up to {@value #MAX_LOCK_MS} ms (15 minutes).
 *
 * State is persisted, so closing or force-stopping the app does not reset it.
 * The countdown uses the monotonic clock (SystemClock.elapsedRealtime), so changing
 * the phone's date/time does not shorten a lockout. A reboot resets the monotonic
 * clock; in that case the saved wall-clock time is used instead.
 *
 * A correct PIN clears the counter.
 */
public final class PinLockout {

    public static final int  FREE_ATTEMPTS = 5;
    public static final long BASE_LOCK_MS  = 30_000L;
    public static final long MAX_LOCK_MS   = 15 * 60_000L;

    private static final String PREFS = "pin_lockout";

    private PinLockout() {}

    // ─── Pure policy (unit-tested) ───────────────────────────────────────────

    /** How long to lock after {@code failedAttempts} consecutive wrong PINs (0 = no lock). */
    public static long lockDurationMs(int failedAttempts) {
        if (failedAttempts < FREE_ATTEMPTS) return 0L;
        int doublings = failedAttempts - FREE_ATTEMPTS;
        if (doublings >= 5) return MAX_LOCK_MS;                  // avoids overflow, 30s*2^5 > cap
        return Math.min(BASE_LOCK_MS << doublings, MAX_LOCK_MS);
    }

    /**
     * Milliseconds of lockout still left. Uses the monotonic clock when the device has
     * not rebooted since the lock started, otherwise the wall clock.
     */
    public static long remainingMs(long durationMs, long startElapsed, long startWall,
                                   long nowElapsed, long nowWall) {
        if (durationMs <= 0) return 0L;
        long elapsedSince = (nowElapsed >= startElapsed)
                ? nowElapsed - startElapsed      // same boot: immune to clock changes
                : nowWall - startWall;           // rebooted: best available estimate
        long remaining = durationMs - elapsedSince;
        if (remaining < 0) return 0L;
        return Math.min(remaining, durationMs);  // never longer than the lock itself
    }

    // ─── Persistence ─────────────────────────────────────────────────────────

    private static SharedPreferences prefs(Context c) {
        return c.getApplicationContext().getSharedPreferences(PREFS, Context.MODE_PRIVATE);
    }

    private static String key(String name, int userId) { return name + "_" + userId; }

    /** Milliseconds the user must still wait before trying again (0 = may try now). */
    public static long remainingLockMs(Context context, int userId) {
        SharedPreferences p = prefs(context);
        return remainingMs(
                p.getLong(key("duration", userId), 0L),
                p.getLong(key("start_elapsed", userId), 0L),
                p.getLong(key("start_wall", userId), 0L),
                SystemClock.elapsedRealtime(),
                System.currentTimeMillis());
    }

    /** Records a wrong PIN. Returns the lockout now in force in ms (0 if none yet). */
    public static long recordFailure(Context context, int userId) {
        SharedPreferences p = prefs(context);
        int failed = p.getInt(key("failed", userId), 0) + 1;
        long duration = lockDurationMs(failed);
        p.edit()
                .putInt(key("failed", userId), failed)
                .putLong(key("duration", userId), duration)
                .putLong(key("start_elapsed", userId), SystemClock.elapsedRealtime())
                .putLong(key("start_wall", userId), System.currentTimeMillis())
                .apply();
        return duration;
    }

    /** Clears the counter after a correct PIN. */
    public static void reset(Context context, int userId) {
        prefs(context).edit()
                .remove(key("failed", userId))
                .remove(key("duration", userId))
                .remove(key("start_elapsed", userId))
                .remove(key("start_wall", userId))
                .apply();
    }

    /** "45 seconds", "2 minutes" — for the lock message. */
    public static String formatWait(long ms) {
        long seconds = (ms + 999) / 1000;
        if (seconds < 60) return seconds + (seconds == 1 ? " second" : " seconds");
        long minutes = (seconds + 59) / 60;
        return minutes + (minutes == 1 ? " minute" : " minutes");
    }
}
