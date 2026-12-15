package com.senseshield.utils;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class PinHashUtilsTest {

    /** SHA-256("1234") — what older app versions stored. */
    private static final String LEGACY_1234 =
            "03ac674216f3e15c761ee1a5e255f067953623c8b388b4459e13f978d7c846f4";

    @Test
    public void hashThenVerify_acceptsCorrectPin() {
        String stored = PinHashUtils.hash("4821");
        assertTrue(PinHashUtils.verify("4821", stored));
    }

    @Test
    public void verify_rejectsWrongPin() {
        String stored = PinHashUtils.hash("4821");
        assertFalse(PinHashUtils.verify("4822", stored));
        assertFalse(PinHashUtils.verify("", stored));
        assertFalse(PinHashUtils.verify("48210", stored));
    }

    @Test
    public void samePin_producesDifferentHashesBecauseOfSalt() {
        String a = PinHashUtils.hash("1234");
        String b = PinHashUtils.hash("1234");
        assertNotEquals(a, b);
        assertTrue(PinHashUtils.verify("1234", a));
        assertTrue(PinHashUtils.verify("1234", b));
    }

    @Test
    public void storedValue_hasExpectedFormatAndNeverContainsPin() {
        String stored = PinHashUtils.hash("9157");
        String[] parts = stored.split("\\$");
        assertEquals(4, parts.length);
        assertEquals("pbkdf2sha1", parts[0]);
        assertEquals(String.valueOf(PinHashUtils.ITERATIONS), parts[1]);
        assertEquals(32, parts[2].length());   // 16-byte salt, hex
        assertEquals(40, parts[3].length());   // 160-bit hash, hex
        assertFalse(stored.contains("9157"));
    }

    @Test
    public void newHash_doesNotNeedUpgrade() {
        assertFalse(PinHashUtils.needsUpgrade(PinHashUtils.hash("1234")));
    }

    // ── Legacy (unsalted SHA-256) support ─────────────────────────────────────

    @Test
    public void legacyHash_stillVerifiesAndIsFlaggedForUpgrade() {
        assertTrue(PinHashUtils.verify("1234", LEGACY_1234));
        assertFalse(PinHashUtils.verify("1235", LEGACY_1234));
        assertTrue(PinHashUtils.needsUpgrade(LEGACY_1234));
    }

    @Test
    public void upgradingLegacyHash_keepsSamePinWorking() {
        assertTrue(PinHashUtils.verify("1234", LEGACY_1234));
        String upgraded = PinHashUtils.hash("1234");
        assertTrue(PinHashUtils.verify("1234", upgraded));
        assertFalse(PinHashUtils.needsUpgrade(upgraded));
    }

    @Test
    public void lowerIterationCount_isFlaggedForUpgrade() {
        String weak = "pbkdf2sha1$1000$00112233445566778899aabbccddeeff$"
                + "0000000000000000000000000000000000000000";
        assertTrue(PinHashUtils.needsUpgrade(weak));
    }

    // ── Bad input must fail closed, never throw or match ──────────────────────

    @Test
    public void nullEmptyAndGarbageStoredValues_neverVerify() {
        assertFalse(PinHashUtils.verify("1234", null));
        assertFalse(PinHashUtils.verify("1234", ""));
        assertFalse(PinHashUtils.verify("1234", "1234"));                 // raw PIN is not a hash
        assertFalse(PinHashUtils.verify("1234", "not-a-hash"));
        assertFalse(PinHashUtils.verify("1234", "pbkdf2sha1$abc$zz$zz")); // bad number / hex
        assertFalse(PinHashUtils.verify("1234", "pbkdf2sha1$120000$00"));  // missing part
        assertFalse(PinHashUtils.verify(null, LEGACY_1234));
    }

    @Test
    public void needsUpgrade_isFalseForEmptyOrUnknown() {
        assertFalse(PinHashUtils.needsUpgrade(null));
        assertFalse(PinHashUtils.needsUpgrade(""));
        assertFalse(PinHashUtils.needsUpgrade("something-else"));
    }
}
