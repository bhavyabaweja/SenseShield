package com.senseshield.ai;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

import java.util.Random;

/**
 * JVM unit tests for the pure (non-Android) parts of SensoryRiskPredictor:
 * the rule-based fallback model, band thresholds and tile-glow logic.
 *
 * Feature vector order (all 0–1):
 *   [0] hour/23  [1] weekend  [2..7] noise, light, crowd, texture, smell, change exposure
 *   [8] freq 1h  [9] freq 3h  [10] avg intensity  [11] overall sensitivity
 */
public class SensoryRiskPredictorTest {

    private static final float EPS = 1e-4f;

    /** Builds a feature vector for a given hour with everything else zero. */
    private static float[] features(int hour) {
        float[] f = new float[12];
        f[0] = hour / 23.0f;
        return f;
    }

    private static float score(float[] f) {
        return SensoryRiskPredictor.runRuleBasedModel(f).score;
    }

    // ── Rule-based model ──────────────────────────────────────────────────────

    @Test
    public void noExposureAndNoSensitivity_scoresZero() {
        // Hour 12 has a neutral time weight (0.50), so no time adjustment.
        SensoryRiskPredictor.RiskResult r =
                SensoryRiskPredictor.runRuleBasedModel(features(12));
        assertEquals(0f, r.score, EPS);
        assertEquals(SensoryRiskPredictor.BAND_LOW, r.band);
    }

    @Test
    public void sensitivityFloor_neverShowsZeroForSensitiveUser() {
        float[] f = features(12);
        f[11] = 1.0f;                       // maximum overall sensitivity
        assertEquals(0.12f, score(f), EPS); // floor = 0.12 × sensitivity
    }

    @Test
    public void eventFrequency_contributesLinearlyUntilCap() {
        float[] low = features(12);
        low[9] = 0.1f;                      // 2 events in 3h (/20)
        float[] mid = features(12);
        mid[9] = 0.3f;                      // 6 events in 3h

        assertEquals(0.35f * 0.2f, score(low), EPS);
        assertEquals(0.35f * 0.6f, score(mid), EPS);

        float[] capped = features(12);
        capped[9] = 1.0f;                   // 20 events — frequency term caps at 1.0
        assertEquals(0.35f, score(capped), EPS);
    }

    @Test
    public void multiTriggerSynergy_raisesScoreForSameExposure() {
        float[] one = features(12);
        one[2] = 0.5f;

        float[] three = features(12);
        three[2] = 0.5f;
        three[3] = 0.5f;
        three[4] = 0.5f;

        // Average exposure is the same (0.5); only the synergy multiplier differs.
        assertEquals(0.4f * 0.5f * 1.0f, score(one),   EPS);
        assertEquals(0.4f * 0.5f * 1.4f, score(three), EPS);
        assertTrue(score(three) > score(one));
    }

    @Test
    public void synergyTiers_matchActiveTriggerCount() {
        // 2 → ×1.2, 3 → ×1.4, 4+ → ×1.6
        float[] two = features(12);
        two[2] = 0.5f; two[3] = 0.5f;
        float[] four = features(12);
        four[2] = 0.5f; four[3] = 0.5f; four[4] = 0.5f; four[5] = 0.5f;

        assertEquals(0.4f * 0.5f * 1.2f, score(two),  EPS);
        assertEquals(0.4f * 0.5f * 1.6f, score(four), EPS);
    }

    @Test
    public void exposureBelowActiveThreshold_isNotCountedAsTrigger() {
        float[] f = features(12);
        f[2] = 0.05f;                       // exactly at threshold → not "active"
        assertEquals(0f, score(f), EPS);
    }

    @Test
    public void timeOfDay_peakHoursScoreHigherThanNight() {
        float[] morning = features(8);      // weight 0.85
        morning[2] = 0.5f;
        float[] night = features(2);        // weight 0.20
        night[2] = 0.5f;

        assertEquals(0.20f + 0.07f, score(morning), EPS);
        assertEquals(0.20f - 0.06f, score(night),   EPS);
        assertTrue(score(morning) > score(night));
    }

    @Test
    public void severeScenario_clampsToOneAndIsCritical() {
        float[] f = features(15);           // afternoon fatigue peak
        f[2] = 1f; f[3] = 1f; f[4] = 1f;    // three maxed triggers
        f[9] = 0.5f;                        // 10 events in 3h
        f[10] = 1f;                         // maximum intensity
        f[11] = 1f;

        SensoryRiskPredictor.RiskResult r = SensoryRiskPredictor.runRuleBasedModel(f);
        assertEquals(1.0f, r.score, EPS);
        assertEquals(SensoryRiskPredictor.BAND_CRITICAL, r.band);
    }

    @Test
    public void score_isAlwaysWithinZeroToOne() {
        Random rnd = new Random(42);
        for (int i = 0; i < 2000; i++) {
            float[] f = new float[12];
            for (int j = 0; j < f.length; j++) f[j] = rnd.nextFloat();
            f[1] = rnd.nextBoolean() ? 1f : 0f;
            float s = score(f);
            assertTrue("score out of range: " + s, s >= 0f && s <= 1f);
        }
    }

    // ── Band thresholds ───────────────────────────────────────────────────────

    @Test
    public void scoreToBand_respectsThresholdBoundaries() {
        assertEquals(SensoryRiskPredictor.BAND_LOW,      SensoryRiskPredictor.scoreToBand(0.0f));
        assertEquals(SensoryRiskPredictor.BAND_LOW,      SensoryRiskPredictor.scoreToBand(0.349f));
        assertEquals(SensoryRiskPredictor.BAND_MODERATE, SensoryRiskPredictor.scoreToBand(0.35f));
        assertEquals(SensoryRiskPredictor.BAND_MODERATE, SensoryRiskPredictor.scoreToBand(0.599f));
        assertEquals(SensoryRiskPredictor.BAND_HIGH,     SensoryRiskPredictor.scoreToBand(0.60f));
        assertEquals(SensoryRiskPredictor.BAND_HIGH,     SensoryRiskPredictor.scoreToBand(0.799f));
        assertEquals(SensoryRiskPredictor.BAND_CRITICAL, SensoryRiskPredictor.scoreToBand(0.80f));
        assertEquals(SensoryRiskPredictor.BAND_CRITICAL, SensoryRiskPredictor.scoreToBand(1.0f));
    }

    // ── Quick Settings tile ───────────────────────────────────────────────────

    @Test
    public void tileGlows_onlyForHighAndCritical() {
        assertFalse(SensoryRiskPredictor.isElevatedBand(SensoryRiskPredictor.BAND_LOW));
        assertFalse(SensoryRiskPredictor.isElevatedBand(SensoryRiskPredictor.BAND_MODERATE));
        assertTrue(SensoryRiskPredictor.isElevatedBand(SensoryRiskPredictor.BAND_HIGH));
        assertTrue(SensoryRiskPredictor.isElevatedBand(SensoryRiskPredictor.BAND_CRITICAL));
    }

    // ── Labels / colours ──────────────────────────────────────────────────────

    @Test
    public void riskResult_carriesLabelAdviceAndColorForItsBand() {
        String[] labels = {"Low", "Moderate", "High", "Critical"};
        for (int band = 0; band <= 3; band++) {
            SensoryRiskPredictor.RiskResult r = new SensoryRiskPredictor.RiskResult(0.5f, band);
            assertEquals(labels[band], r.label);
            assertEquals(labels[band], SensoryRiskPredictor.labelForBand(band));
            assertEquals(SensoryRiskPredictor.colorForBand(band), r.color);
            assertTrue(r.color.matches("#[0-9A-F]{6}"));
            assertFalse(r.advice.isEmpty());
        }
    }
}
