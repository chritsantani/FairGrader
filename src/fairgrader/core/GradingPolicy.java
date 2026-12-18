package fairgrader.core;

import java.io.BufferedReader;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Properties;

/**
 * Loads and exposes configurable grading weights, repair penalties, timeouts,
 * and code-quality thresholds from an external UTF-8 properties file.
 */
public class GradingPolicy {

    /**
     * Controls which grading strategy is highlighted in evaluation reports.
     */
    public enum GradingMode {
        STRICT,
        FAIR,
        COMPARE_BOTH
    }

    public static final Path DEFAULT_CONFIG_PATH = Path.of("config", "grading_rules.properties");

    private final Path configPath;
    private final Properties properties;
    private GradingMode mode;

    /**
     * Creates a policy backed by the given properties object.
     *
     * @param configPath path where the configuration file is expected
     * @param properties loaded configuration entries
     */
    private GradingPolicy(Path configPath, Properties properties) {
        this.configPath = configPath;
        this.properties = properties;
        this.mode = parseMode(properties.getProperty("grading.mode", "COMPARE_BOTH"));
    }

    /**
     * Loads grading rules from the default path, falling back to built-in
     * defaults if the file is missing or unreadable.
     *
     * @return an initialized GradingPolicy instance
     */
    public static GradingPolicy loadDefault() {
        return load(DEFAULT_CONFIG_PATH);
    }

    /**
     * Loads grading rules from the specified path, populating missing entries
     * with safe built-in defaults.
     *
     * @param path path to the grading_rules.properties file
     * @return an initialized GradingPolicy instance
     */
    public static GradingPolicy load(Path path) {
        Properties props = createDefaults();
        if (Files.exists(path)) {
            try (BufferedReader reader = Files.newBufferedReader(path, StandardCharsets.UTF_8)) {
                Properties loaded = new Properties();
                loaded.load(reader);
                props.putAll(loaded);
            } catch (IOException ignored) {
                // Keep built-in defaults if the external file cannot be read
            }
        }
        return new GradingPolicy(path, props);
    }

    /**
     * Reloads properties from disk while keeping the fallback defaults.
     */
    public void reload() {
        Properties fresh = createDefaults();
        if (Files.exists(configPath)) {
            try (BufferedReader reader = Files.newBufferedReader(configPath, StandardCharsets.UTF_8)) {
                Properties loaded = new Properties();
                loaded.load(reader);
                fresh.putAll(loaded);
            } catch (IOException ignored) {
                return;
            }
        }
        properties.clear();
        properties.putAll(fresh);
        this.mode = parseMode(properties.getProperty("grading.mode", "COMPARE_BOTH"));
    }

    private static Properties createDefaults() {
        Properties defaults = new Properties();
        defaults.setProperty("grading.mode", "COMPARE_BOTH");
        defaults.setProperty("rubric.compile.points", "10");
        defaults.setProperty("rubric.structure.points", "20");
        defaults.setProperty("rubric.tests.points", "70");
        defaults.setProperty("repair.max_syntax_fixes", "3");
        defaults.setProperty("repair.max_logic_fixes", "1");
        defaults.setProperty("penalty.max_total_percent", "65");
        defaults.setProperty("penalty.syntax.missing_semicolon", "10");
        defaults.setProperty("penalty.syntax.missing_brace", "10");
        defaults.setProperty("penalty.syntax.missing_float_suffix", "10");
        defaults.setProperty("penalty.syntax.missing_throws", "15");
        defaults.setProperty("penalty.syntax.assign_in_condition", "15");
        defaults.setProperty("penalty.logic.comparison_operator", "25");
        defaults.setProperty("penalty.logic.boolean_condition", "25");
        defaults.setProperty("penalty.logic.substring_bounds", "25");
        defaults.setProperty("penalty.logic.wrong_return_constant", "20");
        defaults.setProperty("penalty.logic.off_by_one", "25");
        defaults.setProperty("timeout.seconds", "2");
        defaults.setProperty("quality.max_line_length", "100");
        defaults.setProperty("quality.penalty.bad_indent", "5");
        defaults.setProperty("quality.penalty.trailing_whitespace", "3");
        defaults.setProperty("quality.penalty.extra_blank_lines", "4");
        defaults.setProperty("quality.penalty.line_too_long", "3");
        defaults.setProperty("quality.max_deduction_per_rule", "20");
        return defaults;
    }

    private static GradingMode parseMode(String value) {
        if (value == null) {
            return GradingMode.COMPARE_BOTH;
        }
        try {
            return GradingMode.valueOf(value.trim().toUpperCase());
        } catch (IllegalArgumentException e) {
            return GradingMode.COMPARE_BOTH;
        }
    }

    public GradingMode getMode() {
        return mode;
    }

    public void setMode(GradingMode mode) {
        this.mode = (mode == null) ? GradingMode.COMPARE_BOTH : mode;
    }

    public Path getConfigPath() {
        return configPath;
    }

    /**
     * Reads an integer property value, returning fallback if missing or malformed.
     *
     * @param key      property key name
     * @param fallback default value returned if parsing fails
     * @return configured non-negative integer value
     */
    public int getInt(String key, int fallback) {
        String raw = properties.getProperty(key);
        if (raw == null) {
            return fallback;
        }
        try {
            return Math.max(0, Integer.parseInt(raw.trim()));
        } catch (NumberFormatException e) {
            return fallback;
        }
    }

    /**
     * Formats all active policy keys and values in alphabetical order for display
     * inside the application's policy viewer dialog.
     *
     * @param greek true for Greek headings, false for English headings
     * @return human-readable configuration listing
     */
    public String formatSummary(boolean greek) {
        StringBuilder sb = new StringBuilder();
        sb.append(greek ? "Αρχείο κανόνων: " : "Rules file: ")
                .append(configPath.toAbsolutePath()).append("\n");
        sb.append(greek ? "Τρέχουσα λειτουργία: " : "Active mode: ")
                .append(mode).append("\n\n");

        List<String> keys = new ArrayList<>(properties.stringPropertyNames());
        Collections.sort(keys);
        for (String key : keys) {
            sb.append(key).append(" = ").append(properties.getProperty(key)).append("\n");
        }
        return sb.toString();
    }
}
