import com.sleekkeyboard.app.DesignTools;

/** Off-device tests for the v0.20.0 design presets (pure Java). */
public class DesignToolsTest {
    static int checks = 0;
    static void ok(boolean c, String n) {
        checks++;
        if (!c) throw new AssertionError("FAIL: " + n);
    }
    public static void main(String[] args) {
        // Cali's pick: Type Lab default, other two full presets,
        // Classic keeps the old setup.
        ok(DesignTools.NAMES.length == 11, "11 design presets incl classic + my theme");
        ok(DesignTools.ORDER.length == DesignTools.COUNT, "display order covers every preset");
        ok(DesignTools.ORDER[0] == DesignTools.TYPE_LAB, "type lab first, cali pick");
        ok(DesignTools.NAMES[DesignTools.TYPE_LAB].equals("Type Lab"),
            "type lab named");
        ok(DesignTools.NAMES[DesignTools.CRYSTAL_CAPS]
            .equals("Crystal Caps"), "crystal caps named");
        ok(DesignTools.NAMES[DesignTools.ARCADE_DECK]
            .equals("Arcade Deck"), "arcade deck named");
        ok(DesignTools.defaultPreset(false) == DesignTools.TYPE_LAB,
            "fresh install defaults to type lab");
        ok(DesignTools.defaultPreset(true) == DesignTools.CLASSIC,
            "upgrade keeps classic, settings preserved");
        ok(DesignTools.clamp(-1) == DesignTools.TYPE_LAB,
            "clamp low falls back to type lab");
        ok(DesignTools.clamp(99) == DesignTools.TYPE_LAB,
            "clamp high falls back to type lab");
        for (int preset : DesignTools.ORDER)
            ok(DesignTools.isFullPreset(preset)
                == (preset != DesignTools.CLASSIC),
                "full preset flag " + DesignTools.NAMES[preset]);
        // Earlier concept boards are full presets too.
        ok(DesignTools.NAMES[DesignTools.SLEEK_GLASS].equals("Sleek Glass")
            && DesignTools.NAMES[DesignTools.NEON_OUTLINE].equals("Neon Outline")
            && DesignTools.NAMES[DesignTools.MONO_MINIMAL].equals("Mono Minimal")
            && DesignTools.NAMES[DesignTools.STUDIO].equals("Studio")
            && DesignTools.NAMES[DesignTools.CLEAN].equals("Clean")
            && DesignTools.NAMES[DesignTools.NEON_KEYS].equals("Neon Keys")
            && DesignTools.NAMES[DesignTools.CUSTOM].equals("My Theme"),
            "earlier presets + my theme named");
        for (int preset : DesignTools.ORDER) {
            if (preset == DesignTools.CLASSIC
                    || preset == DesignTools.CUSTOM) continue;
            int[] pal = DesignTools.palette(preset);
            ok(pal != null && pal.length == 6,
                "palette " + DesignTools.NAMES[preset]);
            int rowsTotal = 0;
            for (int h : DesignTools.toolbarRowsDp(preset)) {
                ok(h >= 26, "toolbar row sane "
                    + DesignTools.NAMES[preset]);
                rowsTotal += h;
            }
            ok(rowsTotal == DesignTools.toolbarDp(preset),
                "toolbar rows sum " + DesignTools.NAMES[preset]);
        }
        ok(DesignTools.toolbarRowsDp(DesignTools.CLEAN).length == 3,
            "clean icon + recent + suggestion rows");
        ok(DesignTools.toolbarRowsDp(DesignTools.MONO_MINIMAL).length == 3,
            "mono suggestion + icon + micro rows");
        ok(DesignTools.palette(DesignTools.CUSTOM) == null,
            "my theme palette comes from the maker");

        // Palettes: exact concept colors, readable text.
        int[] tl = DesignTools.palette(DesignTools.TYPE_LAB);
        ok(tl.length == 6, "type lab palette 6 slots");
        ok(tl[0] == tl[1], "type lab keys borderless on the panel");
        ok(tl[5] == 0xFFFF4B3E, "type lab coral single accent");
        int[] cc = DesignTools.palette(DesignTools.CRYSTAL_CAPS);
        ok(cc[3] == 0xFFFFFFFF, "crystal white labels");
        int[] ad = DesignTools.palette(DesignTools.ARCADE_DECK);
        ok(ad[5] == 0xFFFF3EA5, "arcade pink accent");
        ok(DesignTools.palette(DesignTools.CLASSIC) == null,
            "classic palette comes from the simple theme");

        // Layout geometry per concept.
        ok(DesignTools.toolbarDp(DesignTools.TYPE_LAB) == 62,
            "type lab micro-label strip height");
        ok(DesignTools.toolbarDp(DesignTools.CLASSIC) == 44,
            "classic toolbar height unchanged");
        ok(DesignTools.footerDp(DesignTools.TYPE_LAB) == 22,
            "type lab footer micro-label room");
        ok(DesignTools.footerDp(DesignTools.CLASSIC) == 0,
            "classic height unchanged");
        ok(DesignTools.forcesNumberRow(DesignTools.ARCADE_DECK),
            "arcade deck number row");
        ok(DesignTools.forcesNumberRow(DesignTools.NEON_OUTLINE)
            && DesignTools.forcesNumberRow(DesignTools.NEON_KEYS),
            "neon presets force the number row as pictured");
        ok(!DesignTools.forcesNumberRow(DesignTools.TYPE_LAB)
            && !DesignTools.forcesNumberRow(DesignTools.CRYSTAL_CAPS)
            && !DesignTools.forcesNumberRow(DesignTools.CLASSIC)
            && !DesignTools.forcesNumberRow(DesignTools.CUSTOM),
            "other presets keep the number-row setting");

        // Arcade neon outline per row.
        ok(DesignTools.arcadeRowAccent(0) == 0xFF8B5CFF,
            "arcade bottom row purple");
        ok(DesignTools.arcadeRowAccent(2) == 0xFFFF4B8A,
            "arcade home row pink");
        ok(DesignTools.arcadeRowAccent(3) == 0xFF22D3EE
            && DesignTools.arcadeRowAccent(4) == 0xFF22D3EE,
            "arcade top rows cyan");

        // Crystal visible switches cycle.
        ok(DesignTools.crystalSwitchColor(0)
            != DesignTools.crystalSwitchColor(1)
            && DesignTools.crystalSwitchColor(0)
            == DesignTools.crystalSwitchColor(3),
            "crystal switches cycle pink/blue/purple");
        ok(DesignTools.crystalSwitchColor(-1)
            == DesignTools.crystalSwitchColor(2),
            "crystal switch column wraps");

        // Animation controls: speed/intensity/off all real.
        ok(DesignTools.clampSpeed(0) == 25, "speed floor");
        ok(DesignTools.clampSpeed(999) == 300, "speed ceiling");
        ok(DesignTools.clampIntensity(-5) == 0, "intensity floor");
        ok(DesignTools.clampIntensity(999) == 150,
            "intensity ceiling");
        ok(DesignTools.alpha(200, 100) == 200, "alpha at 100%");
        ok(DesignTools.alpha(200, 0) == 0, "alpha off at 0%");
        ok(DesignTools.alpha(200, 150) == 255, "alpha caps");
        ok(DesignTools.animRunning(true, 100, DesignTools.TYPE_LAB),
            "strip animates when on");
        ok(!DesignTools.animRunning(false, 100, DesignTools.TYPE_LAB),
            "animation off switch stops the ticker");
        ok(!DesignTools.animRunning(true, 0, DesignTools.TYPE_LAB),
            "intensity 0 stops the ticker");
        ok(!DesignTools.animRunning(true, 100, DesignTools.CLASSIC),
            "classic has no design ticker");

        // Phase wraps and speed actually changes pace.
        float p0 = DesignTools.phase(0, 100);
        ok(p0 >= 0 && p0 < 1, "phase in range");
        ok(DesignTools.phase(3600, 100) == p0, "phase cycle wraps");
        ok(DesignTools.phase(900, 200) > DesignTools.phase(900, 100),
            "faster speed advances phase");
        ok(DesignTools.phase(900, 50) < DesignTools.phase(900, 100),
            "slower speed holds phase back");

        // Marquee: bright head, fading tail, dim track.
        ok(DesignTools.marqueeGlow(0.5f, 0.5f) > 0.9f,
            "marquee head bright");
        ok(DesignTools.marqueeGlow(0.3f, 0.5f)
            < DesignTools.marqueeGlow(0.45f, 0.5f),
            "marquee tail fades");
        ok(DesignTools.marqueeGlow(0.9f, 0.5f) < 0.2f,
            "marquee track dim ahead of head");

        // RGB wave travels and stays opaque.
        int w0 = DesignTools.waveColor(0f, 0f);
        ok((w0 >>> 24) == 0xFF, "wave color opaque");
        ok(DesignTools.waveColor(0.25f, 0f)
            != DesignTools.waveColor(0.75f, 0f),
            "wave varies across the board");
        ok(DesignTools.waveColor(0f, 0.5f) != w0,
            "wave moves with phase");
        ok(DesignTools.lerpColor(0xFF000000, 0xFFFFFFFF, 0f)
            == 0xFF000000, "lerp start exact");
        ok(DesignTools.lerpColor(0xFF000000, 0xFFFFFFFF, 1f)
            == 0xFFFFFFFF, "lerp end exact");

        // Micro-label text makes sense for a keyboard.
        ok(DesignTools.TYPE_LAB_STRIP_LEFT.equals("SUGGESTION"),
            "strip label says suggestion");
        ok(DesignTools.TYPE_LAB_FOOTER.contains("FLAT")
            && DesignTools.TYPE_LAB_FOOTER.contains("NO BORDERS"),
            "footer label matches the flat borderless keys");

        // Theme maker controls all clamp to real options.
        ok(DesignTools.MAKER_SHAPES.length == 5, "5 keycap shapes");
        ok(DesignTools.MAKER_BACKGROUNDS.length == 6,
            "6 maker backgrounds");
        ok(DesignTools.MAKER_FONTS.length == 4, "4 maker fonts");
        ok(DesignTools.clampMakerShape(99)
            == DesignTools.SHAPE_SCULPTED, "shape clamp");
        ok(DesignTools.clampMakerBg(-1) == DesignTools.BG_STILL,
            "background clamp");
        ok(DesignTools.clampMakerFont(99) == DesignTools.FONT_SANS,
            "font clamp");
        ok(DesignTools.MAKER_DEF_GAP >= 0
            && DesignTools.MAKER_DEF_RADIUS >= 0
            && DesignTools.MAKER_DEF_GLOW > 0,
            "maker defaults finished out of the box");

        // 3D press math: depress/tilt/shadow scale with intensity,
        // zero intensity = flat, tilt capped + directional.
        ok(DesignTools.pressSinkDp(1f, 100) > 2f, "cap depresses");
        ok(DesignTools.pressSinkDp(1f, 0) == 0f,
            "intensity 0 = no depress");
        ok(DesignTools.pressSinkDp(0f, 100) == 0f,
            "no press = no sink");
        ok(DesignTools.pressSinkDp(1f, 200)
            > DesignTools.pressSinkDp(1f, 100),
            "intensity scales sink");
        ok(DesignTools.pressTiltDeg(1f, 1f, 100) > 0
            && DesignTools.pressTiltDeg(-1f, 1f, 100) < 0,
            "tilt follows touch side");
        ok(Math.abs(DesignTools.pressTiltDeg(5f, 1f, 200)) <= 5.2f,
            "tilt capped readable");
        ok(DesignTools.pressScaleY(1f, 100) < 1f
            && DesignTools.pressScaleY(0f, 100) == 1f,
            "cap squashes only while pressed");
        ok(DesignTools.pressShadowDp(1f, 100) > 0
            && DesignTools.pressShadowDp(1f, 0) == 0f,
            "shadow shifts with intensity");

        System.out.println("DesignToolsTest ok - " + checks
            + " checks");
    }
}
