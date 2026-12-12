package org.siloserver.silo.libass;

import java.nio.charset.StandardCharsets;
import java.util.Locale;

/**
 * Raises the bottom margin of an ASS/SSA script's bottom-aligned styles, so
 * dialogue follows the user's subtitle position. Events that place themselves
 * with {@code \pos} or {@code \move} ignore style margins, so positioned signs
 * and karaoke stay where the author put them. An event that keeps a
 * bottom-aligned style but moves itself to the top with {@code \an} takes the
 * same margin from the top.
 */
final class AssDialoguePosition {
    // Field positions of a V4+ style line when the script has no Format line.
    private static final int DEFAULT_ALIGNMENT_FIELD = 18;
    private static final int DEFAULT_MARGIN_V_FIELD = 21;
    // libass's script height when the header declares no resolution.
    private static final int DEFAULT_PLAY_RES_Y = 288;

    private AssDialoguePosition() {
    }

    /**
     * Returns {@code data} with every bottom-aligned style's MarginV raised to
     * at least {@code fraction} of the script height, or {@code data} itself
     * when nothing changes.
     */
    static byte[] raise(byte[] data, float fraction) {
        if (data == null || fraction <= 0f) return data;
        // ISO-8859-1 maps every byte to one char and back, so the script's own
        // encoding (UTF-8 in practice) passes through untouched.
        String script = new String(data, StandardCharsets.ISO_8859_1);
        StringBuilder result = new StringBuilder(script.length() + 64);
        boolean changed = false;
        boolean inScriptInfo = false;
        boolean inStyles = false;
        int playResX = 0;
        int playResY = 0;
        int alignmentField = DEFAULT_ALIGNMENT_FIELD;
        int marginVField = DEFAULT_MARGIN_V_FIELD;
        int start = 0;
        while (start < script.length()) {
            int newline = script.indexOf('\n', start);
            int end = newline < 0 ? script.length() : newline + 1;
            String line = script.substring(start, end);
            start = end;
            String content = line.trim();
            if (content.startsWith("[")) {
                String section = content.toLowerCase(Locale.ROOT);
                inScriptInfo = section.endsWith("[script info]");
                inStyles = section.endsWith("styles]") || section.endsWith("styles+]");
            } else if (inScriptInfo) {
                if (content.startsWith("PlayResX:")) playResX = number(content.substring(9));
                if (content.startsWith("PlayResY:")) playResY = number(content.substring(9));
            } else if (inStyles && content.startsWith("Format:")) {
                String[] names = content.substring(7).split(",", -1);
                for (int index = 0; index < names.length; index++) {
                    String name = names[index].trim();
                    if (name.equalsIgnoreCase("Alignment")) alignmentField = index;
                    if (name.equalsIgnoreCase("MarginV")) marginVField = index;
                }
            } else if (inStyles && line.startsWith("Style:")) {
                String ending = line.endsWith("\r\n") ? "\r\n" : line.endsWith("\n") ? "\n" : "";
                String[] fields = line.substring(6, line.length() - ending.length()).split(",", -1);
                if (alignmentField < fields.length && marginVField < fields.length) {
                    // 1, 2 and 3 are the bottom row in both SSA and ASS numbering.
                    int alignment = number(fields[alignmentField]);
                    int target = Math.round(fraction * scriptHeight(playResX, playResY));
                    if (alignment >= 1 && alignment <= 3 && number(fields[marginVField]) < target) {
                        fields[marginVField] = Integer.toString(target);
                        line = "Style:" + String.join(",", fields) + ending;
                        changed = true;
                    }
                }
            }
            result.append(line);
        }
        return changed ? result.toString().getBytes(StandardCharsets.ISO_8859_1) : data;
    }

    private static int scriptHeight(int playResX, int playResY) {
        if (playResY > 0) return playResY;
        if (playResX <= 0) return DEFAULT_PLAY_RES_Y;
        return playResX == 1280 ? 1024 : Math.max(1, playResX * 3 / 4);
    }

    private static int number(String value) {
        try {
            return Integer.parseInt(value.trim());
        } catch (NumberFormatException e) {
            return 0;
        }
    }
}
