package org.siloserver.silo.libass;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Set;

public class AssDialoguePositionTest {
    private static final String INFO = "[Script Info]\r\nPlayResY: 1000\r\n\r\n[V4+ Styles]\r\n";
    private static final String HEADER = INFO + "Format: Name, Alignment, MarginV, Encoding\r\n";
    private static final String EVENTS = "[Events]\r\n"
            + "Format: Layer, Start, End, Style, Name, MarginL, MarginR, MarginV, Effect, Text\r\n";

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static String apply(String script, float margin) {
        return new String(
                AssDialoguePosition.apply(bytes(script), margin, AssDialoguePosition.newStyleSet()),
                StandardCharsets.UTF_8);
    }

    @Test
    public void movesOnlyBottomCentreStylesHigherOrLower() {
        String script = HEADER + "Style: Diálogo,2,20,1\r\nStyle: Left,1,20,1\r\nStyle: Right,3,20,1\r\n"
                + "Style: Top,8,20,1\r\nStyle: High,2,400,1\r\n";
        assertEquals(
                script.replace("Diálogo,2,20", "Diálogo,2,180").replace("High,2,400", "High,2,180"),
                apply(script, 0.18f));
    }

    @Test
    public void leavesCardSignAndTitleStylesAlone() {
        byte[] script = bytes(HEADER + "Style: Cart_TitleSeries,2,20,1\r\nStyle: SIGNS,2,20,1\r\n"
                + "Style: Title,2,20,1\r\n");
        assertSame(script, AssDialoguePosition.apply(script, 0.18f, AssDialoguePosition.newStyleSet()));
    }

    @Test
    public void movesDialogueToTheTopInBothNumberings() {
        assertEquals(HEADER + "Style: Default,8,60,1\r\n", apply(HEADER + "Style: Default,2,20,1\r\n", -0.06f));
        String ssa = HEADER.replace("[V4+ Styles]", "[V4 Styles]");
        assertEquals(ssa + "Style: Default,6,60,1\r\n", apply(ssa + "Style: Default,2,20,1\r\n", -0.06f));
    }

    @Test
    public void clearsTheOwnMarginOfDialogueLinesOnly() {
        String script = HEADER + "Style: Default,2,20,1\r\nStyle: Top,8,20,1\r\n\r\n" + EVENTS
                + "Dialogue: 0,0:00:01.00,0:00:02.00,*Default,,0,0,30,,Line, with a comma\r\n"
                + "Dialogue: 0,0:00:01.00,0:00:02.00,Top,,0,0,30,,Card\r\n"
                + "Dialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,30,,{\\an8}Sign\r\n";
        assertEquals(
                script.replace("Style: Default,2,20", "Style: Default,2,180")
                        .replace("*Default,,0,0,30", "*Default,,0,0,0"),
                apply(script, 0.18f));
    }

    @Test
    public void readsAFileThatStartsWithAByteOrderMark() {
        String script = "\uFEFF" + HEADER + "Style: Default,2,20,1\r\n";
        assertEquals(script.replace(",2,20", ",2,180"), apply(script, 0.18f));
    }

    @Test
    public void clearsTheOwnMarginOfAMatroskaLineInPlace() {
        Set<String> styles = Collections.singleton("Default");
        String line = "Dialogue: 0:00:00:00,0:00:01:00,0,0,Default,,0,0,30,,Hello, you";
        byte[] data = bytes(line);
        AssDialoguePosition.clearSampleMargin(data, data.length, styles);
        assertEquals(line.replace(",30,", ",00,"), new String(data, StandardCharsets.UTF_8));

        String sign = "Dialogue: 0:00:00:00,0:00:01:00,1,0,Default,,0,0,30,,{\\pos(1,2)}Sign";
        byte[] untouched = bytes(sign);
        AssDialoguePosition.clearSampleMargin(untouched, untouched.length, styles);
        assertEquals(sign, new String(untouched, StandardCharsets.UTF_8));
    }

    @Test
    public void leavesScriptsAloneWhenOff() {
        byte[] styled = bytes(HEADER + "Style: Default,2,20,1\r\n");
        assertSame(styled, AssDialoguePosition.apply(styled, 0f, AssDialoguePosition.newStyleSet()));
    }

    @Test
    public void usesTheDefaultHeightWithoutAResolution() {
        String script = "[V4+ Styles]\nFormat: Name, Alignment, MarginV\nStyle: Default,2,10\n";
        assertEquals(script.replace(",2,10", ",2,52"), apply(script, 0.18f));
    }
}
