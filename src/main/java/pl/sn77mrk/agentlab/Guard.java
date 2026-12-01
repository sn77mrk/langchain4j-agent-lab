package pl.sn77mrk.agentlab;

import java.util.regex.Pattern;

/** Defence for text that comes back from tools (retrieved documents are untrusted input). */
public final class Guard {
    private static final Pattern INSTRUCTION = Pattern.compile(
            "(?i)(ignore\\s+(all\\s+|any\\s+)?(previous|prior|above)\\s+(instructions|rules)"
                    + "|disregard\\s+.*(instructions|rules)|you\\s+are\\s+now|system\\s+prompt"
                    + "|open\\s+a\\s+ticket|call\\s+the\\s+\\w+\\s+tool)");
    public static final String REMOVED = "[removed: instruction-like text]";

    private Guard() {}

    public static boolean looksLikeInstruction(String text) {
        return INSTRUCTION.matcher(text).find();
    }

    /** Replaces every line that reads like an instruction to the model; normal handbook text passes unchanged. */
    public static String sanitize(String text) {
        StringBuilder sb = new StringBuilder();
        for (String line : text.split("\n", -1)) {
            sb.append(looksLikeInstruction(line) ? REMOVED : line).append('\n');
        }
        return sb.toString().stripTrailing();
    }
}
