package com.gathin.tvhome;

import org.json.JSONObject;
import org.junit.Test;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertTrue;

/** The launcher has a single look, Liquid Glass; its tile radius and theme overlay. */
public class UiStyleTest {

    @Test
    public void defaultIsLiquidGlass() {
        assertEquals(UiStyle.LIQUID_GLASS, UiStyle.DEFAULT);
    }

    @Test
    public void tilesAreRounderThanStock() {
        assertTrue(UiStyle.radiusScaleFor(UiStyle.DEFAULT) > 1f);
    }
}
