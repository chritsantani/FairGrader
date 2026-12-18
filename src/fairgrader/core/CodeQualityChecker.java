package fairgrader.core;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

/**
 * Computes a simple, transparent code-quality percentage based on formatting
 * rules (indentation, trailing whitespace, consecutive blank lines, and line
 * length). Comments are intentionally excluded from quality penalties.
 */
public final class CodeQualityChecker {

    /**
     * Outcome of analyzing one or more Java source files.
     */
    public static final class QualityOutcome {
        public final int score;
        public final List<String> notesEn;
        public final List<String> notesEl;

        public QualityOutcome(int score, List<String> notesEn, List<String> notesEl) {
            this.score = score;
            this.notesEn = notesEn;
            this.notesEl = notesEl;
        }
    }

    private CodeQualityChecker() {
    }

    /**
     * Analyzes all provided source files and returns an averaged quality score.
     *
     * @param sources map from simple filename to raw Java source text
     * @param policy  grading policy providing thresholds and deduction amounts
     * @return averaged quality score (0-100) and diagnostic notes
     */
    public static QualityOutcome analyze(Map<String, String> sources, GradingPolicy policy) {
        if (sources.isEmpty()) {
            return new QualityOutcome(100, List.of(), List.of());
        }

        int total = 0;
        List<String> notesEn = new ArrayList<>();
        List<String> notesEl = new ArrayList<>();

        for (Map.Entry<String, String> entry : sources.entrySet()) {
            QualityOutcome single = analyzeFile(entry.getKey(), entry.getValue(), policy);
            total += single.score;
            notesEn.addAll(single.notesEn);
            notesEl.addAll(single.notesEl);
        }

        int avg = (int) Math.round(total / (double) sources.size());
        return new QualityOutcome(avg, notesEn, notesEl);
    }

    /**
     * Analyzes formatting quality for a single Java source file.
     *
     * @param fileName simple file name used in notes
     * @param code     raw Java source code
     * @param policy   grading policy containing thresholds and penalties
     * @return quality score (0-100) and explanatory notes
     */
    public static QualityOutcome analyzeFile(String fileName, String code, GradingPolicy policy) {
        int maxLen = policy.getInt("quality.max_line_length", 100);
        int pIndent = policy.getInt("quality.penalty.bad_indent", 5);
        int pTrailing = policy.getInt("quality.penalty.trailing_whitespace", 3);
        int pBlank = policy.getInt("quality.penalty.extra_blank_lines", 4);
        int pLong = policy.getInt("quality.penalty.line_too_long", 3);
        int maxPerRule = policy.getInt("quality.max_deduction_per_rule", 20);

        int dIndent = 0;
        int dTrailing = 0;
        int dBlank = 0;
        int dLong = 0;

        int blankRun = 0;
        int braceDepth = 0;
        boolean inBlockComment = false;
        boolean sawSpacesIndent = false;
        boolean sawTabsIndent = false;

        List<String> notesEn = new ArrayList<>();
        List<String> notesEl = new ArrayList<>();

        String[] lines = code.split("\\r?\\n", -1);
        for (int i = 0; i < lines.length; i++) {
            String raw = lines[i];
            int lineNum = i + 1;

            if (raw.isBlank()) {
                blankRun++;
                if (blankRun == 2 && dBlank < maxPerRule) {
                    int deduct = Math.min(pBlank, maxPerRule - dBlank);
                    dBlank += deduct;
                    notesEn.add(fileName + ":" + lineNum + " consecutive blank lines (-" + deduct + "%)");
                    notesEl.add(fileName + ":" + lineNum + " διαδοχικές κενές γραμμές (-" + deduct + "%)");
                }
                continue;
            }
            blankRun = 0;

            if (raw.endsWith(" ") || raw.endsWith("\t")) {
                if (dTrailing < maxPerRule) {
                    int deduct = Math.min(pTrailing, maxPerRule - dTrailing);
                    dTrailing += deduct;
                    notesEn.add(fileName + ":" + lineNum + " trailing whitespace (-" + deduct + "%)");
                    notesEl.add(fileName + ":" + lineNum + " περιττά κενά στο τέλος (-" + deduct + "%)");
                }
            }

            if (raw.length() > maxLen && dLong < maxPerRule) {
                int deduct = Math.min(pLong, maxPerRule - dLong);
                dLong += deduct;
                notesEn.add(fileName + ":" + lineNum + " line exceeds " + maxLen + " chars (-" + deduct + "%)");
                notesEl.add(fileName + ":" + lineNum + " μήκος γραμμής > " + maxLen + " χαρακτήρες (-" + deduct + "%)");
            }

            String stripped = stripLine(raw, inBlockComment);
            inBlockComment = endsInBlockComment(raw, inBlockComment);
            String trimmedCode = stripped.trim();

            if (!trimmedCode.isEmpty()) {
                int leadingChars = 0;
                int leadingSpaces = 0;
                boolean hasTab = false;
                while (leadingChars < raw.length()) {
                    char c = raw.charAt(leadingChars);
                    if (c == ' ') {
                        leadingSpaces++;
                        leadingChars++;
                    } else if (c == '\t') {
                        hasTab = true;
                        leadingChars++;
                    } else {
                        break;
                    }
                }

                if (hasTab) {
                    sawTabsIndent = true;
                }
                if (leadingSpaces > 0) {
                    sawSpacesIndent = true;
                }

                boolean startsWithCloseBrace = trimmedCode.startsWith("}");
                boolean missingIndent = braceDepth > 0 && leadingChars == 0 && !startsWithCloseBrace;
                boolean mixedIndent = sawTabsIndent && sawSpacesIndent;
                boolean oddSpaceIndent = !hasTab && (leadingSpaces % 2 != 0);

                if ((missingIndent || mixedIndent || oddSpaceIndent) && dIndent < maxPerRule) {
                    int deduct = Math.min(pIndent, maxPerRule - dIndent);
                    dIndent += deduct;
                    String reasonEn = mixedIndent ? "mixed tabs and spaces"
                            : (missingIndent ? "missing indentation" : "uneven indentation");
                    String reasonEl = mixedIndent ? "ανάμειξη tabs και κενών"
                            : (missingIndent ? "λείπει εσοχή" : "άνιση εσοχή");
                    notesEn.add(fileName + ":" + lineNum + " " + reasonEn + " (-" + deduct + "%)");
                    notesEl.add(fileName + ":" + lineNum + " " + reasonEl + " (-" + deduct + "%)");
                }

                for (int c = 0; c < stripped.length(); c++) {
                    char ch = stripped.charAt(c);
                    if (ch == '{') {
                        braceDepth++;
                    } else if (ch == '}' && braceDepth > 0) {
                        braceDepth--;
                    }
                }
            }
        }

        int score = Math.max(0, 100 - dIndent - dTrailing - dBlank - dLong);
        return new QualityOutcome(score, notesEn, notesEl);
    }

    /**
     * Strips single-line comments, multi-line comments, string literals, and
     * character literals from full Java source code while preserving newlines.
     *
     * @param code raw Java source code
     * @return sanitized source text suitable for lightweight structural checks
     */
    public static String stripCommentsAndStrings(String code) {
        StringBuilder out = new StringBuilder(code.length());
        int i = 0;
        int n = code.length();
        boolean inLineComment = false;
        boolean inBlockComment = false;
        boolean inString = false;
        boolean inChar = false;

        while (i < n) {
            char c = code.charAt(i);
            char next = (i + 1 < n) ? code.charAt(i + 1) : '\0';

            if (inLineComment) {
                if (c == '\n') {
                    inLineComment = false;
                    out.append('\n');
                }
                i++;
            } else if (inBlockComment) {
                if (c == '*' && next == '/') {
                    inBlockComment = false;
                    i += 2;
                } else {
                    if (c == '\n') {
                        out.append('\n');
                    }
                    i++;
                }
            } else if (inString) {
                if (c == '\\' && i + 1 < n) {
                    i += 2;
                } else {
                    if (c == '"') {
                        inString = false;
                    }
                    i++;
                }
            } else if (inChar) {
                if (c == '\\' && i + 1 < n) {
                    i += 2;
                } else {
                    if (c == '\'') {
                        inChar = false;
                    }
                    i++;
                }
            } else {
                if (c == '/' && next == '/') {
                    inLineComment = true;
                    i += 2;
                } else if (c == '/' && next == '*') {
                    inBlockComment = true;
                    i += 2;
                } else if (c == '"') {
                    inString = true;
                    out.append("\"\"");
                    i++;
                } else if (c == '\'') {
                    inChar = true;
                    out.append("''");
                    i++;
                } else {
                    out.append(c);
                    i++;
                }
            }
        }
        return out.toString();
    }

    private static String stripLine(String line, boolean startsInBlock) {
        StringBuilder out = new StringBuilder(line.length());
        boolean inBlock = startsInBlock;
        boolean inString = false;
        boolean inChar = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            char next = (i + 1 < line.length()) ? line.charAt(i + 1) : '\0';

            if (inBlock) {
                if (c == '*' && next == '/') {
                    inBlock = false;
                    i++;
                }
            } else if (inString) {
                if (c == '\\' && i + 1 < line.length()) {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (inChar) {
                if (c == '\\' && i + 1 < line.length()) {
                    i++;
                } else if (c == '\'') {
                    inChar = false;
                }
            } else {
                if (c == '/' && next == '/') {
                    break;
                } else if (c == '/' && next == '*') {
                    inBlock = true;
                    i++;
                } else if (c == '"') {
                    inString = true;
                } else if (c == '\'') {
                    inChar = true;
                } else {
                    out.append(c);
                }
            }
        }
        return out.toString();
    }

    private static boolean endsInBlockComment(String line, boolean startsInBlock) {
        boolean inBlock = startsInBlock;
        boolean inString = false;
        boolean inChar = false;

        for (int i = 0; i < line.length(); i++) {
            char c = line.charAt(i);
            char next = (i + 1 < line.length()) ? line.charAt(i + 1) : '\0';

            if (inBlock) {
                if (c == '*' && next == '/') {
                    inBlock = false;
                    i++;
                }
            } else if (inString) {
                if (c == '\\' && i + 1 < line.length()) {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (inChar) {
                if (c == '\\' && i + 1 < line.length()) {
                    i++;
                } else if (c == '\'') {
                    inChar = false;
                }
            } else {
                if (c == '/' && next == '/') {
                    break;
                } else if (c == '/' && next == '*') {
                    inBlock = true;
                    i++;
                } else if (c == '"') {
                    inString = true;
                } else if (c == '\'') {
                    inChar = true;
                }
            }
        }
        return inBlock;
    }
}
