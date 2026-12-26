package com.gathin.tvhome;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertFalse;
import static org.junit.Assert.assertNotEquals;
import static org.junit.Assert.assertTrue;

import org.junit.Test;

public class ParentalPolicyTest {
    private static final int SEVEN_PM = 19 * 60, NINE_PM = 21 * 60;

    @Test
    public void hoursIncludeTheStartAndNotTheEnd() {
        assertTrue(ParentalPolicy.inHours(SEVEN_PM, SEVEN_PM, NINE_PM));
        assertFalse(ParentalPolicy.inHours(NINE_PM, SEVEN_PM, NINE_PM));
        assertTrue(ParentalPolicy.inHours(0, -1, -1));
    }

    @Test
    public void hoursMayWrapPastMidnight() {
        assertTrue(ParentalPolicy.inHours(30, 22 * 60, 60));
        assertFalse(ParentalPolicy.inHours(12 * 60, 22 * 60, 60));
    }

    @Test
    public void eitherLimitLocks() {
        assertEquals(ParentalPolicy.Verdict.ALLOWED, ParentalPolicy.check(SEVEN_PM, 59 * 60, 60, -1, -1, 0));
        assertEquals(ParentalPolicy.Verdict.NO_TIME_LEFT, ParentalPolicy.check(SEVEN_PM, 60 * 60, 60, -1, -1, 0));
        assertEquals(ParentalPolicy.Verdict.OUTSIDE_HOURS, ParentalPolicy.check(NINE_PM, 0, 60, SEVEN_PM, NINE_PM, 0));
    }

    @Test
    public void addedTimePassesBothLimits() {
        assertEquals(ParentalPolicy.Verdict.ALLOWED, ParentalPolicy.check(NINE_PM, 60 * 60, 60, SEVEN_PM, NINE_PM, 1));
    }

    @Test
    public void remainingIsTheNearerLimit() {
        assertEquals(10 * 60, ParentalPolicy.remainingSec(NINE_PM - 10, 0, 60, SEVEN_PM, NINE_PM, 0));
        assertEquals(5 * 60, ParentalPolicy.remainingSec(SEVEN_PM, 55 * 60, 60, SEVEN_PM, NINE_PM, 0));
        assertEquals(Long.MAX_VALUE, ParentalPolicy.remainingSec(SEVEN_PM, 0, 0, -1, -1, 0));
        assertEquals(900, ParentalPolicy.remainingSec(NINE_PM, 60 * 60, 60, SEVEN_PM, NINE_PM, 900));
    }

    @Test
    public void pinHashDependsOnSaltAndPin() {
        assertEquals(ParentalStore.hash("a", "1234"), ParentalStore.hash("a", "1234"));
        assertNotEquals(ParentalStore.hash("a", "1234"), ParentalStore.hash("b", "1234"));
        assertNotEquals(ParentalStore.hash("a", "1234"), ParentalStore.hash("a", "1235"));
    }
}
