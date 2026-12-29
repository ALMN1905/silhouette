package org.siloserver.silo.libass;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/**
 * Moves the dialogue of an ASS/SSA script to the user's subtitle position.
 * Dialogue is what uses a bottom-centre style, unless the style's name says it
 * holds cards, signs or titles: that style gets the margin of the
 * position (and a top alignment for Top), and a dialogue line loses its own
 * vertical margin so the style's applies. Lines that place themselves with
 * {@code \pos}, {@code \move} or another alignment are left alone, as are all
 * other styles. A line in a bottom-centre style that moves itself to the top
 * with {@code \an} takes the same margin from the top.
 *
 * <p>A margin here is a share of the script height, negative for one measured
 * from the top; 0 leaves the script as authored.
 */
final class AssDialoguePosition {
    // Field positions of a V4+ style line when the script has no Format line.
    private static final int DEFAULT_ALIGNMENT_FIELD = 18;
    private static final int DEFAULT_MARGIN_V_FIELD = 21;
    // Field positions of an event line when the script has no Format line.
    private static final int DEFAULT_EVENT_STYLE_FIELD = 3;
    private static final int DEFAULT_EVENT_MARGIN_V_FIELD = 7;
    private static final int DEFAULT_EVENT_TEXT_FIELD = 9;
    // The fields of an event as the Matroska extractor writes it:
    // Dialogue: Start,End,ReadOrder,Layer,Style,Name,MarginL,MarginR,MarginV,Effect,Text
    private static final int SAMPLE_STYLE_FIELD = 4;
    private static final int SAMPLE_MARGIN_V_FIELD = 8;
    private static final int SAMPLE_TEXT_FIELD = 10;
    // libass's script height when the header declares no resolution.
    private static final int DEFAULT_PLAY_RES_Y = 288;
    private static final int BOTTOM_CENTRE = 2;
    // Top centre in ASS (numpad) and in SSA numbering.
    private static final int ASS_TOP_CENTRE = 8;
    private static final int SSA_TOP_CENTRE = 6;
    // A UTF-8 byte-order mark, as read byte for byte.
    private static final String BYTE_ORDER_MARK = "\u00ef\u00bb\u00bf";
    // Tags that place a line somewhere other than bottom centre.
    private static final Pattern PLACES_ITSELF = Pattern.compile("\\\\(pos|move|an?(?!2)[1-9])");

    // ASS has no field that says a style is dialogue; scripts name these others
    // by habit ("Cart" for the Spanish "cartel").
    private static final Pattern NOT_DIALOGUE =
            Pattern.compile("^(cart|sign|title)", Pattern.CASE_INSENSITIVE);

    private AssDialoguePosition() {
    }

    /**
     * Returns {@code data}, a script or its header, with its dialogue moved to
     * {@code margin}, or {@code data} itself when nothing changes. Adds the names
     * of the bottom-centre styles to {@code dialogueStyles}.
     */
    static byte[] apply(byte[] data, float margin, Set<String> dialogueStyles) {
        if (data == null || margin == 0f) return data;
        // ISO-8859-1 maps every byte to one char and back, so the script's own
        // encoding (UTF-8 in practice) passes through untouched.
        String script = new String(data, StandardCharsets.ISO_8859_1);
        StringBuilder result = new StringBuilder(script.length() + 64);
        boolean changed = false;
        boolean inScriptInfo = false;
        boolean inStyles = false;
        boolean inEvents = false;
        boolean ssaStyles = false;
        int playResX = 0;
        int playResY = 0;
        int alignmentField = DEFAULT_ALIGNMENT_FIELD;
        int marginVField = DEFAULT_MARGIN_V_FIELD;
        int eventStyleField = DEFAULT_EVENT_STYLE_FIELD;
        int eventMarginVField = DEFAULT_EVENT_MARGIN_V_FIELD;
        int eventTextField = DEFAULT_EVENT_TEXT_FIELD;
        int start = 0;
        while (start < script.length()) {
            int newline = script.indexOf('\n', start);
            int end = newline < 0 ? script.length() : newline + 1;
            String line = script.substring(start, end);
            start = end;
            String ending = line.endsWith("\r\n") ? "\r\n" : line.endsWith("\n") ? "\n" : "";
            String content = line.trim();
            if (content.startsWith(BYTE_ORDER_MARK)) content = content.substring(BYTE_ORDER_MARK.length());
            if (content.startsWith("[")) {
                String section = content.toLowerCase(Locale.ROOT);
                inScriptInfo = section.endsWith("[script info]");
                inStyles = section.endsWith("styles]") || section.endsWith("styles+]");
                inEvents = section.endsWith("[events]");
                if (inStyles) ssaStyles = !section.contains("+");
            } else if (inScriptInfo) {
                if (content.startsWith("PlayResX:")) playResX = number(content.substring(9));
                if (content.startsWith("PlayResY:")) playResY = number(content.substring(9));
            } else if (inStyles && content.startsWith("Format:")) {
                String[] names = content.substring(7).split(",", -1);
                alignmentField = field(names, "Alignment", alignmentField);
                marginVField = field(names, "MarginV", marginVField);
            } else if (inStyles && line.startsWith("Style:")) {
                String[] fields = line.substring(6, line.length() - ending.length()).split(",", -1);
                if (alignmentField < fields.length && marginVField < fields.length
                        && number(fields[alignmentField]) == BOTTOM_CENTRE
                        && !NOT_DIALOGUE.matcher(styleName(fields[0])).find()) {
                    dialogueStyles.add(styleName(fields[0]));
                    String target = Integer.toString(
                            Math.round(Math.abs(margin) * scriptHeight(playResX, playResY)));
                    boolean moved = false;
                    if (margin < 0f) {
                        fields[alignmentField] =
                                Integer.toString(ssaStyles ? SSA_TOP_CENTRE : ASS_TOP_CENTRE);
                        moved = true;
                    }
                    if (!fields[marginVField].trim().equals(target)) {
                        fields[marginVField] = target;
                        moved = true;
                    }
                    if (moved) {
                        line = "Style:" + String.join(",", fields) + ending;
                        changed = true;
                    }
                }
            } else if (inEvents && content.startsWith("Format:")) {
                String[] names = content.substring(7).split(",", -1);
                eventStyleField = field(names, "Style", eventStyleField);
                eventMarginVField = field(names, "MarginV", eventMarginVField);
                eventTextField = field(names, "Text", eventTextField);
            } else if (inEvents && line.startsWith("Dialogue:")) {
                // The text is the last field and may hold commas.
                String[] fields = line.substring(9, line.length() - ending.length())
                        .split(",", eventTextField + 1);
                if (fields.length > eventTextField
                        && eventStyleField < eventTextField
                        && eventMarginVField < eventTextField
                        && number(fields[eventMarginVField]) != 0
                        && dialogueStyles.contains(styleName(fields[eventStyleField]))
                        && !PLACES_ITSELF.matcher(fields[eventTextField]).find()) {
                    fields[eventMarginVField] = "0";
                    line = "Dialogue:" + String.join(",", fields) + ending;
                    changed = true;
                }
            }
            result.append(line);
        }
        return changed ? result.toString().getBytes(StandardCharsets.ISO_8859_1) : data;
    }

    /**
     * Zeroes, in place, the own vertical margin of a dialogue line as the
     * Matroska extractor hands it to libass. Lines of a file's tracks never pass
     * through a subtitle parser, so {@link #apply} does not see them.
     */
    static void clearSampleMargin(byte[] data, int length, Set<String> dialogueStyles) {
        String line = new String(data, 0, length, StandardCharsets.ISO_8859_1);
        if (!line.startsWith("Dialogue:")) return;
        String[] fields = line.split(",", SAMPLE_TEXT_FIELD + 1);
        if (fields.length <= SAMPLE_TEXT_FIELD
                || !dialogueStyles.contains(styleName(fields[SAMPLE_STYLE_FIELD]))
                || PLACES_ITSELF.matcher(fields[SAMPLE_TEXT_FIELD]).find()) {
            return;
        }
        int start = 0;
        for (int index = 0; index < SAMPLE_MARGIN_V_FIELD; index++) {
            start += fields[index].length() + 1;
        }
        // Zeros of the same width, so nothing after the field moves.
        for (int offset = start; offset < start + fields[SAMPLE_MARGIN_V_FIELD].length(); offset++) {
            if (data[offset] >= '0' && data[offset] <= '9') data[offset] = '0';
        }
    }

    /** A style's name as libass matches it, which ignores leading asterisks. */
    private static String styleName(String field) {
        String name = field.trim();
        while (name.startsWith("*")) name = name.substring(1);
        return name;
    }

    private static int field(String[] names, String wanted, int fallback) {
        for (int index = 0; index < names.length; index++) {
            if (names[index].trim().equalsIgnoreCase(wanted)) return index;
        }
        return fallback;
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

    /** A set to collect style names in. */
    static Set<String> newStyleSet() {
        return new HashSet<>();
    }
}
