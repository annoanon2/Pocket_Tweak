package dev.nova.deck;

import static org.junit.Assert.*;

import org.junit.Test;

public class WeatherCodesTest {
    @Test public void describesCommonCodes(){
        assertEquals("Clear",WeatherCodes.describe(0));
        assertEquals("Partly cloudy",WeatherCodes.describe(2));
        assertEquals("Rain",WeatherCodes.describe(63));
        assertEquals("Thunderstorm",WeatherCodes.describe(95));
        assertEquals("Weather",WeatherCodes.describe(12345));
    }
    @Test public void groupsCodesIntoGlyphs(){
        assertEquals(WeatherCodes.CLEAR,WeatherCodes.glyph(1));
        assertEquals(WeatherCodes.FOG,WeatherCodes.glyph(48));
        assertEquals(WeatherCodes.RAIN,WeatherCodes.glyph(81));
        assertEquals(WeatherCodes.SNOW,WeatherCodes.glyph(86));
        assertEquals(WeatherCodes.STORM,WeatherCodes.glyph(99));
        assertEquals("Berlin",HomeWidgets.shortPlace("Berlin, Land Berlin, Germany"));
    }
}
