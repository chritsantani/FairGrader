package fairgrader.core;

import fairgrader.core.GradingModels.AppliedPenalty;

import javax.tools.Diagnostic;
import javax.tools.JavaFileObject;
import java.io.IOException;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Attempts a bounded number of conservative, rule-based syntax repairs on
 * submissions that fail compilation (missing semicolon, missing brace, missing
 * float suffix, missing checked-exception throws clause, and assignment inside
 * a boolean condition). Every repair is recorded as an AppliedPenalty.
 */
public final class SyntaxRepairer {

    private static final Pattern UNREPORTED_EXCEPTION_PATTERN = Pattern.compile(
            "unreported exception\\s+(?:[A-Za-z0-9_.]*\\.)?([A-Za-z_$][A-Za-z0-9_$]*)\\s*;");
    private static final Pattern DOUBLE_LITERAL_PATTERN = Pattern.compile(
            "(?<![A-Za-z0-9_])(\\d+\\.\\d+)(?![fFdD0-9_])");
    private static final Pattern CONTROL_STATEMENT_PATTERN = Pattern.compile(
            "^(if|while|for|catch|switch|try|else|do)\\b.*");

    /**
     * Outcome of iterative syntax repair.
     */
    public static final class RepairOutcome {
        public final boolean compiled;
        public final Path buildDir;
        public final Map<String, String> repairedSources;
        public final List<AppliedPenalty> penalties;

        public RepairOutcome(
                boolean compiled,
                Path buildDir,
                Map<String, String> repairedSources,
                List<AppliedPenalty> penalties) {
            this.compiled = compiled;
            this.buildDir = buildDir;
            this.repairedSources = repairedSources;
            this.penalties = penalties;
        }
    }

    private SyntaxRepairer() {
    }

    /**
     * Repeatedly diagnoses the first compilation error and applies one safe
     * repair rule at a time until compilation succeeds or repair.max_syntax_fixes
     * is reached.
     *
     * @param originalSources map of filename to original student source code
     * @param initialErrors   errors reported by the initial failed compilation
     * @param policy          active grading policy controlling limits and penalties
     * @return RepairOutcome describing whether repair succeeded and what was
     *         changed
     * @throws IOException if temporary compilation fails due to I/O error
     */
    public static RepairOutcome attemptRepair(
            Map<String, String> originalSources,
            List<Diagnostic<? extends JavaFileObject>> initialErrors,
            GradingPolicy policy) throws IOException {

        int maxFixes = policy.getInt("repair.max_syntax_fixes", 3);
        Map<String, String> working = new LinkedHashMap<>(originalSources);
        List<AppliedPenalty> penalties = new ArrayList<>();
        List<Diagnostic<? extends JavaFileObject>> currentErrors = initialErrors;

        for (int attempt = 0; attempt < maxFixes; attempt++) {
            AppliedPenalty applied = applySingleFix(working, currentErrors, policy);
            if (applied == null) {
                break;
            }
            penalties.add(applied);

            CompilerService.CompileOutcome outcome = CompilerService.compileSources(working);
            if (outcome.success) {
                return new RepairOutcome(true, outcome.buildDir, working, penalties);
            }
            currentErrors = outcome.errors;
        }

        return new RepairOutcome(false, null, working, penalties);
    }

    private static AppliedPenalty applySingleFix(
            Map<String, String> sources,
            List<Diagnostic<? extends JavaFileObject>> errors,
            GradingPolicy policy) {

        for (Diagnostic<? extends JavaFileObject> diag : errors) {
            String fileName = CompilerService.extractFileName(diag.getSource());
            String code = sources.get(fileName);
            if (code == null) {
                continue;
            }

            String message = diag.getMessage(Locale.ENGLISH);
            String lower = message.toLowerCase(Locale.ROOT);
            int lineNum = (int) diag.getLineNumber();

            // Rule 1: Missing semicolon
            if (lower.contains("';' expected")) {
                String patched = insertSemicolon(code, lineNum);
                if (!patched.equals(code)) {
                    sources.put(fileName, patched);
                    String key = "penalty.syntax.missing_semicolon";
                    return new AppliedPenalty(
                            key,
                            "Missing semicolon ';'",
                            "Λείπει ερωτηματικό ';'",
                            policy.getInt(key, 10),
                            fileName,
                            lineNum);
                }
            }

            // Rule 2: Missing closing brace
            if (lower.contains("'}' expected") || lower.contains("reached end of file while parsing")) {
                String patched = appendMissingBrace(code);
                if (!patched.equals(code)) {
                    sources.put(fileName, patched);
                    String key = "penalty.syntax.missing_brace";
                    return new AppliedPenalty(
                            key,
                            "Missing closing brace '}'",
                            "Λείπει άγκιστρο κλεισίματος '}'",
                            policy.getInt(key, 10),
                            fileName,
                            lineNum);
                }
            }

            // Rule 3: Double literal passed where float is expected (e.g. 99.12 instead of
            // 99.12f)
            if (lower.contains("lossy conversion from double to float")) {
                String patched = addFloatSuffix(code, lineNum);
                if (!patched.equals(code)) {
                    sources.put(fileName, patched);
                    String key = "penalty.syntax.missing_float_suffix";
                    return new AppliedPenalty(
                            key,
                            "Missing 'f'/'F' suffix on float literal",
                            "Λείπει κατάληξη 'f'/'F' σε αριθμό float",
                            policy.getInt(key, 10),
                            fileName,
                            lineNum);
                }
            }

            // Rule 4: Missing 'throws <Exception>' declaration on a method
            Matcher exMatcher = UNREPORTED_EXCEPTION_PATTERN.matcher(message);
            if (exMatcher.find()) {
                String exName = exMatcher.group(1);
                String patched = addThrowsDeclaration(code, lineNum, exName);
                if (!patched.equals(code)) {
                    sources.put(fileName, patched);
                    String key = "penalty.syntax.missing_throws";
                    return new AppliedPenalty(
                            key,
                            "Missing 'throws " + exName + "' declaration",
                            "Λείπει δήλωση 'throws " + exName + "'",
                            policy.getInt(key, 15),
                            fileName,
                            lineNum);
                }
            }

            // Rule 5: Single '=' used instead of '==' inside a boolean condition
            if (lower.contains("cannot be converted to boolean")) {
                String patched = fixAssignmentInCondition(code, lineNum);
                if (!patched.equals(code)) {
                    sources.put(fileName, patched);
                    String key = "penalty.syntax.assign_in_condition";
                    return new AppliedPenalty(
                            key,
                            "Used '=' instead of '==' in condition",
                            "Χρήση '=' αντί για '==' σε συνθήκη",
                            policy.getInt(key, 15),
                            fileName,
                            lineNum);
                }
            }
        }
        return null;
    }

    private static String insertSemicolon(String code, int lineNum) {
        String[] lines = code.split("\\r?\\n", -1);
        int idx = lineNum - 1;
        if (idx < 0 || idx >= lines.length) {
            return code;
        }

        // If javac points to a blank line or closing brace, inspect the preceding
        // statement
        if (lines[idx].isBlank() || lines[idx].trim().startsWith("}") || lines[idx].trim().endsWith(";")) {
            int prev = idx - 1;
            while (prev >= 0 && lines[prev].isBlank()) {
                prev--;
            }
            if (prev >= 0) {
                idx = prev;
            }
        }

        String line = lines[idx];
        int commentPos = findLineCommentStart(line);
        String codePart = (commentPos >= 0) ? line.substring(0, commentPos) : line;
        String commentPart = (commentPos >= 0) ? line.substring(commentPos) : "";
        String trimmedRight = rtrim(codePart);

        if (trimmedRight.isEmpty() || trimmedRight.endsWith(";")
                || trimmedRight.endsWith("{") || trimmedRight.endsWith("}")) {
            return code;
        }

        String trailingSpace = codePart.substring(trimmedRight.length());
        lines[idx] = trimmedRight + ";" + trailingSpace + commentPart;
        return String.join("\n", lines);
    }

    private static String appendMissingBrace(String code) {
        String sanitized = CodeQualityChecker.stripCommentsAndStrings(code);
        int open = 0;
        int close = 0;
        for (int i = 0; i < sanitized.length(); i++) {
            char c = sanitized.charAt(i);
            if (c == '{') {
                open++;
            } else if (c == '}') {
                close++;
            }
        }
        if (open > close) {
            return code + "\n}";
        }
        return code;
    }

    private static String addFloatSuffix(String code, int lineNum) {
        String[] lines = code.split("\\r?\\n", -1);
        int idx = lineNum - 1;
        if (idx < 0 || idx >= lines.length) {
            return code;
        }
        String line = lines[idx];
        int commentPos = findLineCommentStart(line);
        String codePart = (commentPos >= 0) ? line.substring(0, commentPos) : line;
        String commentPart = (commentPos >= 0) ? line.substring(commentPos) : "";

        Matcher matcher = DOUBLE_LITERAL_PATTERN.matcher(codePart);
        if (!matcher.find()) {
            return code;
        }
        String replaced = codePart.substring(0, matcher.end(1)) + "f" + codePart.substring(matcher.end(1));
        lines[idx] = replaced + commentPart;
        return String.join("\n", lines);
    }

    private static String addThrowsDeclaration(String code, int lineNum, String exceptionName) {
        String[] lines = code.split("\\r?\\n", -1);
        int startIdx = Math.min(lines.length - 1, Math.max(0, lineNum - 1));

        for (int i = startIdx; i >= 0; i--) {
            String raw = lines[i];
            int commentPos = findLineCommentStart(raw);
            String codePart = (commentPos >= 0) ? raw.substring(0, commentPos) : raw;
            String commentPart = (commentPos >= 0) ? raw.substring(commentPos) : "";
            String trimmed = codePart.trim();

            if (trimmed.isEmpty() || CONTROL_STATEMENT_PATTERN.matcher(trimmed).matches()) {
                continue;
            }
            if (!trimmed.contains("(") || !trimmed.contains(")") || trimmed.endsWith(";")) {
                continue;
            }
            // Avoid matching constructor calls like "new Foo()"
            if (trimmed.contains("new ")) {
                continue;
            }

            int braceIdx = codePart.indexOf('{');
            int throwsIdx = codePart.indexOf("throws ");

            if (braceIdx >= 0) {
                String beforeBrace = rtrim(codePart.substring(0, braceIdx));
                String fromBrace = codePart.substring(braceIdx);
                if (throwsIdx >= 0 && throwsIdx < braceIdx) {
                    if (beforeBrace.contains(exceptionName)) {
                        return code;
                    }
                    lines[i] = beforeBrace + ", " + exceptionName + " " + fromBrace + commentPart;
                } else {
                    lines[i] = beforeBrace + " throws " + exceptionName + " " + fromBrace + commentPart;
                }
                return String.join("\n", lines);
            } else if (trimmed.endsWith(")") || throwsIdx >= 0) {
                String trimmedRight = rtrim(codePart);
                if (throwsIdx >= 0) {
                    if (trimmedRight.contains(exceptionName)) {
                        return code;
                    }
                    lines[i] = trimmedRight + ", " + exceptionName + commentPart;
                } else {
                    lines[i] = trimmedRight + " throws " + exceptionName + commentPart;
                }
                return String.join("\n", lines);
            }
        }
        return code;
    }

    private static String fixAssignmentInCondition(String code, int lineNum) {
        String[] lines = code.split("\\r?\\n", -1);
        int idx = lineNum - 1;
        if (idx < 0 || idx >= lines.length) {
            return code;
        }
        String line = lines[idx];
        int openParen = line.indexOf('(');
        if (openParen < 0) {
            return code;
        }

        boolean inString = false;
        boolean inChar = false;
        for (int i = openParen + 1; i < line.length(); i++) {
            char c = line.charAt(i);
            if (inString) {
                if (c == '\\' && i + 1 < line.length()) {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
                continue;
            }
            if (inChar) {
                if (c == '\\' && i + 1 < line.length()) {
                    i++;
                } else if (c == '\'') {
                    inChar = false;
                }
                continue;
            }
            if (c == '"') {
                inString = true;
            } else if (c == '\'') {
                inChar = true;
            } else if (c == '=') {
                char prev = line.charAt(i - 1);
                char next = (i + 1 < line.length()) ? line.charAt(i + 1) : '\0';
                if (prev != '=' && prev != '!' && prev != '<' && prev != '>' && next != '=') {
                    lines[idx] = line.substring(0, i) + "==" + line.substring(i + 1);
                    return String.join("\n", lines);
                }
            }
        }
        return code;
    }

    private static int findLineCommentStart(String line) {
        boolean inString = false;
        boolean inChar = false;
        for (int i = 0; i < line.length() - 1; i++) {
            char c = line.charAt(i);
            if (inString) {
                if (c == '\\') {
                    i++;
                } else if (c == '"') {
                    inString = false;
                }
            } else if (inChar) {
                if (c == '\\') {
                    i++;
                } else if (c == '\'') {
                    inChar = false;
                }
            } else if (c == '"') {
                inString = true;
            } else if (c == '\'') {
                inChar = true;
            } else if (c == '/' && line.charAt(i + 1) == '/') {
                return i;
            }
        }
        return -1;
    }

    private static String rtrim(String s) {
        int end = s.length();
        while (end > 0 && Character.isWhitespace(s.charAt(end - 1))) {
            end--;
        }
        return s.substring(0, end);
    }
}
