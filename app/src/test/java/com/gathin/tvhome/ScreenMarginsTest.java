package com.gathin.tvhome;

import org.junit.Test;

import static org.junit.Assert.assertEquals;

public class ScreenMarginsTest {
    @Test
    public void cyclesAndWraps() {
        assertEquals(8, ScreenMargins.next(ScreenMargins.TOP, 0));
        assertEquals(0, ScreenMargins.next(ScreenMargins.TOP, 40));
    }

    @Test
    public void unknownValueStartsOver() {
        assertEquals(ScreenMargins.BOTTOM[0], ScreenMargins.next(ScreenMargins.BOTTOM, 7));
    }

    @Test
    public void defaultsAreListed() {
        assertEquals(ScreenMargins.TOP_DEFAULT, ScreenMargins.next(ScreenMargins.TOP, 0));
        assertEquals(ScreenMargins.SIDE_DEFAULT, ScreenMargins.next(ScreenMargins.SIDE, 100));
    }
}
