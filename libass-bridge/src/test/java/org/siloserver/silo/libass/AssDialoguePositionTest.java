package org.siloserver.silo.libass;

import static org.junit.Assert.assertEquals;
import static org.junit.Assert.assertSame;

import org.junit.Test;

import java.nio.charset.StandardCharsets;

public class AssDialoguePositionTest {
    private static final String HEADER = "[Script Info]\r\nPlayResY: 1000\r\n\r\n[V4+ Styles]\r\n"
            + "Format: Name, Alignment, MarginV, Encoding\r\n";

    private static byte[] bytes(String value) {
        return value.getBytes(StandardCharsets.UTF_8);
    }

    private static String raise(String script, float fraction) {
        return new String(AssDialoguePosition.raise(bytes(script), fraction), StandardCharsets.UTF_8);
    }

    @Test
    public void raisesOnlyBottomAlignedStyles() {
        String script = HEADER + "Style: Diálogo,2,20,1\r\nStyle: Top,8,20,1\r\nStyle: High,2,400,1\r\n";
        assertEquals(
                HEADER + "Style: Diálogo,2,180,1\r\nStyle: Top,8,20,1\r\nStyle: High,2,400,1\r\n",
                raise(script, 0.18f));
    }

    @Test
    public void leavesEventsAndUnchangedScriptsAlone() {
        byte[] events = bytes("[Events]\nDialogue: 0,0:00:01.00,0:00:02.00,Default,,0,0,0,,{\\pos(1,2)}Sign\n");
        assertSame(events, AssDialoguePosition.raise(events, 0.18f));
        byte[] styled = bytes(HEADER + "Style: Default,2,20,1\r\n");
        assertSame(styled, AssDialoguePosition.raise(styled, 0f));
    }

    @Test
    public void usesTheDefaultHeightWithoutAResolution() {
        String script = "[V4+ Styles]\nFormat: Name, Alignment, MarginV\nStyle: Default,2,10\n";
        assertEquals(script.replace(",2,10", ",2,52"), raise(script, 0.18f));
    }
}
