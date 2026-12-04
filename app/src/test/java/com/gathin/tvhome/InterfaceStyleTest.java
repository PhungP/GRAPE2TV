package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class InterfaceStyleTest {
    @Test
    public void knownStyleIsKept() {
        assertEquals(InterfaceStyle.BOTTOM_DOCK, InterfaceStyle.normalize("bottom_dock"));
        assertEquals(InterfaceStyle.CURRENT, InterfaceStyle.normalize("current"));
    }

    @Test
    public void anythingElseFallsBackToCurrent() {
        assertEquals(InterfaceStyle.CURRENT, InterfaceStyle.normalize(null));
        assertEquals(InterfaceStyle.CURRENT, InterfaceStyle.normalize(""));
        assertEquals(InterfaceStyle.CURRENT, InterfaceStyle.normalize("xperia"));
    }

    @Test
    public void dimStepsIncludeOffAndDefault() {
        assertEquals(0, InterfaceStyle.DIM_SECONDS[0]);
        assertEquals(InterfaceStyle.DIM_DEFAULT, ScreenMargins.next(InterfaceStyle.DIM_SECONDS, 30));
    }
}
