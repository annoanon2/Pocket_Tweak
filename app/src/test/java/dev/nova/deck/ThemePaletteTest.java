package dev.nova.deck;

import static org.junit.Assert.*;

import java.util.*;
import org.junit.Test;

public class ThemePaletteTest {
    @Test public void defaultThemeKeepsTheOriginalNothingColours(){
        ThemePalette p=ThemePalette.NOTHING;
        assertEquals(ThemePalette.DEFAULT_ID,p.id);
        assertEquals(0xff000000,p.background);assertEquals(0xff1a1a1a,p.surface);assertEquals(0xff222222,p.elevated);
        assertEquals(0xff2e2e2e,p.raised);assertEquals(0xff3d3d3d,p.outline);assertEquals(0xff262626,p.divider);
        assertEquals(0xffffffff,p.text);assertEquals(0xff9a9a9a,p.muted);assertEquals(0xff5e5e5e,p.dim);
        assertEquals(0xffffffff,p.active);assertEquals(0xff000000,p.onActive);assertEquals(0xff555555,p.onActiveMuted);
        assertEquals(0xffd71921,p.accent);assertEquals(0xffff4b52,p.accentText);
    }
    @Test public void derivingFromTheNothingColoursLandsOnTheSameShades(){
        ThemePalette d=ThemePalette.NOTHING.copy("custom_1","Copy");
        assertEquals(ThemePalette.NOTHING.elevated,d.elevated);assertEquals(ThemePalette.NOTHING.raised,d.raised);
        assertEquals(ThemePalette.NOTHING.outline,d.outline);assertEquals(ThemePalette.NOTHING.divider,d.divider);
        assertEquals(ThemePalette.NOTHING.muted,d.muted);assertEquals(ThemePalette.NOTHING.dim,d.dim);
        assertEquals(ThemePalette.NOTHING.onActive,d.onActive);assertEquals(ThemePalette.NOTHING.onActiveMuted,d.onActiveMuted);
        assertFalse(d.builtIn);
    }
    @Test public void contentOnActiveControlsContrastsWithTheirFill(){
        assertEquals(0xffffffff,ThemePalette.builtIn("nothing_light").onActive);
        assertEquals(0xff000000,ThemePalette.builtIn("phosphor").onActive);
        assertEquals(0xffffffff,ThemePalette.builtIn("pocket_lcd").onActive);
        assertTrue(ThemePalette.builtIn("nothing_light").light());
        assertFalse(ThemePalette.builtIn("midnight").light());
    }
    @Test public void builtInThemesHaveUniqueIdsAndTheDefaultFirst(){
        List<ThemePalette> themes=ThemePalette.builtIns();
        assertEquals(ThemePalette.NOTHING,themes.get(0));
        Set<String> ids=new HashSet<>();for(ThemePalette theme:themes){assertTrue(theme.builtIn);assertTrue(ids.add(theme.id));}
        assertTrue(themes.size()>=6);
    }
    @Test public void customThemesRoundTripThroughStorage(){
        ThemePalette theme=ThemePalette.derive("custom_7","Late | night\nrun",false,0xff010203,0xff111213,0xfff0f1f2,0xff33aa55,0xffee2211);
        List<ThemePalette> decoded=ThemePalette.decodeAll(ThemePalette.encodeAll(Arrays.asList(ThemePalette.NOTHING,theme)));
        assertEquals(1,decoded.size());
        ThemePalette back=decoded.get(0);
        assertEquals("custom_7",back.id);assertEquals("Late   night run",back.name);
        assertArrayEquals(theme.roles(),back.roles());assertFalse(back.builtIn);
    }
    @Test public void damagedOrBuiltInLinesAreIgnored(){
        assertNull(ThemePalette.decode("nothing|Fake|#000000|#000000|#FFFFFF|#FFFFFF|#FF0000"));
        assertNull(ThemePalette.decode("custom_1|Short|#000000"));
        assertNull(ThemePalette.decode("custom_1|Bad|#00000G|#000000|#FFFFFF|#FFFFFF|#FF0000"));
        assertNull(ThemePalette.decode("../x|Bad|#000000|#000000|#FFFFFF|#FFFFFF|#FF0000"));
        assertEquals(1,ThemePalette.decodeAll("custom_1|A|#000000|#111111|#FFFFFF|#FFFFFF|#FF0000\ncustom_1|Dup|#000000|#111111|#FFFFFF|#FFFFFF|#FF0000\nnot a theme").size());
    }
    @Test public void hexParsingAcceptsCommonForms(){
        assertEquals(Integer.valueOf(0xffff3fa4),ThemePalette.parseHex("#FF3FA4"));
        assertEquals(Integer.valueOf(0xffff3fa4),ThemePalette.parseHex("ff3fa4"));
        assertEquals(Integer.valueOf(0xffffaa00),ThemePalette.parseHex("#fa0"));
        assertNull(ThemePalette.parseHex("#12345"));assertNull(ThemePalette.parseHex("zzzzzz"));assertNull(ThemePalette.parseHex(null));
        assertEquals("#0A0614",ThemePalette.hex(0xff0a0614));
    }
    @Test public void editingOneRoleKeepsTheOthers(){
        ThemePalette base=ThemePalette.builtIn("synthwave").copy("custom_2","Mine");
        ThemePalette edited=base.withRole(ThemePalette.ROLE_ACCENT,0xff00ff00);
        assertEquals(0xff00ff00,edited.accent);assertEquals(base.background,edited.background);assertEquals(base.active,edited.active);
        assertEquals("custom_2",edited.id);assertEquals("Renamed",edited.withName("  Renamed ").name);assertEquals("Mine",edited.withName("   ").name);
    }
    @Test public void hsvConversionRoundTrips(){
        for(int color:new int[]{0xffff0000,0xff00ff00,0xff0000ff,0xffff3fa4,0xff29e6ff,0xff0f380f,0xff808080,0xff000000,0xffffffff}){
            float[] hsv=ThemePalette.toHsv(color);
            int back=ThemePalette.fromHsv(hsv[0],hsv[1],hsv[2]);
            for(int shift:new int[]{16,8,0})assertTrue(Math.abs(((color>>shift)&0xff)-((back>>shift)&0xff))<=1);
        }
    }
    @Test public void customIdsAreConstrained(){
        assertTrue(ThemePalette.validId("custom_12"));assertFalse(ThemePalette.validId("nothing"));assertFalse(ThemePalette.validId("custom_A"));assertFalse(ThemePalette.validId(null));
    }
    @Test public void themeStylesSurviveStorageAndOldLinesStayStandard(){
        ThemePalette glass=ThemePalette.builtIn("liquid_glass").copy("custom_9","Frost");
        assertEquals(ThemePalette.STYLE_GLASS,glass.style);
        ThemePalette back=ThemePalette.decode(glass.encode());
        assertEquals(ThemePalette.STYLE_GLASS,back.style);
        assertEquals(ThemePalette.STYLE_GLASS,back.withRole(ThemePalette.ROLE_ACCENT,0xff112233).style);
        assertEquals(ThemePalette.STYLE_STANDARD,ThemePalette.decode("custom_1|A|#000000|#111111|#FFFFFF|#FFFFFF|#FF0000").style);
        assertEquals(ThemePalette.STYLE_STANDARD,ThemePalette.decode("custom_1|A|#000000|#111111|#FFFFFF|#FFFFFF|#FF0000|weird").style);
        assertEquals(ThemePalette.STYLE_ASCII,ThemePalette.builtIn("ascii").style);
    }
    @Test public void sliderStyleFollowsTheThemeUnlessChosen(){
        assertEquals(ControlStyle.SLIDER_GLYPH,ControlStyle.resolveSliderStyle(ControlStyle.SLIDER_AUTO,ThemePalette.STYLE_STANDARD));
        assertEquals(ControlStyle.SLIDER_GLYPH,ControlStyle.resolveSliderStyle(ControlStyle.SLIDER_AUTO,ThemePalette.STYLE_GLASS));
        assertEquals(ControlStyle.SLIDER_ASCII,ControlStyle.resolveSliderStyle(null,ThemePalette.STYLE_ASCII));
        assertEquals(ControlStyle.SLIDER_LINE,ControlStyle.resolveSliderStyle(ControlStyle.SLIDER_LINE,ThemePalette.STYLE_GLASS));
    }
    @Test public void frostedGlassIsAGlassTheme(){
        ThemePalette frost=ThemePalette.builtIn("frosted_glass");
        assertEquals(ThemePalette.STYLE_FROST,frost.style);
        assertTrue(ThemePalette.glassFamily(frost.style));
        assertEquals(ThemePalette.STYLE_FROST,ThemePalette.decode(frost.copy("custom_3","Mine").encode()).style);
        assertEquals(ControlStyle.SLIDER_GLYPH,ControlStyle.resolveSliderStyle(ControlStyle.SLIDER_AUTO,ThemePalette.STYLE_FROST));
    }
    @Test public void widgetsFollowPanelTransparencyUnlessTurnedOff(){
        ThemePalette nothing=ThemePalette.NOTHING;
        ControlStyle.apply(nothing,true,50,ControlStyle.SLIDER_AUTO,true);
        int panel=ControlStyle.BACKGROUND>>>24;
        assertEquals(panel,ControlStyle.SURFACE>>>24);
        assertTrue((ControlStyle.TILE_ON>>>24)<255);
        ControlStyle.apply(nothing,true,50,ControlStyle.SLIDER_AUTO,false);
        assertEquals(255,ControlStyle.SURFACE>>>24);
        assertEquals(255,ControlStyle.TILE_ON>>>24);
        ControlStyle.apply(ThemePalette.builtIn("liquid_glass"),false,45,ControlStyle.SLIDER_AUTO,true);
        assertTrue((ControlStyle.TILE_ON>>>24)<255);
        ControlStyle.apply(nothing,false,50,ControlStyle.SLIDER_AUTO,true);
        assertEquals(255,ControlStyle.SURFACE>>>24);
        assertEquals(255,ControlStyle.TILE_ON>>>24);
        ControlStyle.apply(nothing);
    }

    @Test
    public void indicatorLightsAreRedUnlessTheThemeHasItsOwnColour() {
        assertEquals(ThemePalette.INDICATOR, ThemePalette.indicator(ThemePalette.NOTHING.active, ThemePalette.NOTHING.accent));
        assertEquals(ThemePalette.INDICATOR, ThemePalette.indicator(ThemePalette.builtIn("nothing_light").active, ThemePalette.builtIn("nothing_light").accent));
        assertEquals(0xffffb547, ThemePalette.indicator(ThemePalette.builtIn("glyph_amber").active, ThemePalette.builtIn("glyph_amber").accent));
        for (String id : new String[] {"liquid_glass", "frosted_glass", "sand", "super_eu"}) {
            ThemePalette grey = ThemePalette.builtIn(id);
            assertEquals(id, grey.accent, ThemePalette.indicator(grey.active, grey.accent));
        }
        assertEquals(0xff3dff7a, ThemePalette.indicator(ThemePalette.builtIn("phosphor").active, ThemePalette.builtIn("phosphor").accent));
    }

    @Test public void everyBuiltInIdIsFoundAndUnique() {
        java.util.Set<String> ids = new java.util.HashSet<>();
        for (ThemePalette theme : ThemePalette.builtIns()) {
            assertTrue(theme.id, ids.add(theme.id));
            assertSame(theme, ThemePalette.builtIn(theme.id));
            if (theme.variantOf != null) assertNotNull(ThemePalette.builtIn(theme.variantOf));
        }
        // Retired themes keep working for whoever has one.
        for (String id : new String[] {"glyph_amber", "phosphor", "synthwave", "clear_purple", "sixteen_bit", "vapor", "sunset", "ascii"}) {
            assertFalse(id, ids.contains(id));
            assertNotNull(id, ThemePalette.builtIn(id));
        }
        assertEquals("nothing", ThemePalette.builtIn("nothing_light").variantOf);
    }
}
