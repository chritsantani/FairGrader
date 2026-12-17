import javax.tools.JavaCompiler;
import javax.tools.ToolProvider;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.lang.reflect.Field;
import java.lang.reflect.InvocationTargetException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Evaluates a multi-file Java inheritance exercise using a transparent rubric:
 * compilation (10 pts), inheritance & structure (20 pts), and unit tests (70
 * pts).
 * Uses an isolated ClassLoader, unwraps runtime exceptions with exact line
 * numbers,
 * and applies partial credit if a single off-by-one loop error ("<=" instead of
 * "<")
 * accounts for all test failures.
 */
public class FairGrader {

    private static final int RUBRIC_COMPILE = 10;
    private static final int RUBRIC_EXTENDS = 10;
    private static final int RUBRIC_FIELD = 5;
    private static final int RUBRIC_OVERRIDE = 5;
    private static final int RUBRIC_TESTS = 70;
    private static final int RUBRIC_TOTAL = RUBRIC_COMPILE + RUBRIC_EXTENDS
            + RUBRIC_FIELD + RUBRIC_OVERRIDE + RUBRIC_TESTS;

    // Matches "<= <arrayName>.length" with flexible whitespace, excluding "<=
    // array.length - 1"
    private static final Pattern OFF_BY_ONE_PATTERN = Pattern
            .compile("<=\\s*([A-Za-z_$][A-Za-z0-9_$]*)\\s*\\.\\s*length\\b(?!\\s*-)");

    /**
     * Holds the outcome of structural reflection checks (inheritance, field,
     * override).
     */
    static class StructureResult {
        final int points;
        final String report;

        /**
         * Creates a structure check result container.
         *
         * @param points total rubric points earned from structural checks (0 to 20)
         * @param report formatted summary of each structural criterion
         */
        StructureResult(int points, String report) {
            this.points = points;
            this.report = report;
        }
    }

    /**
     * Holds the aggregated outcome of running a unit test suite.
     */
    static class TestResult {
        final int passed;
        final int total;
        final boolean hasBoundsError;
        final String feedback;

        /**
         * Creates a new test result container.
         *
         * @param passed         number of passed test cases
         * @param total          total number of test cases executed
         * @param hasBoundsError true if at least one test threw
         *                       ArrayIndexOutOfBoundsException
         * @param feedback       formatted log of test results and diagnostic messages
         */
        TestResult(int passed, int total, boolean hasBoundsError, String feedback) {
            this.passed = passed;
            this.total = total;
            this.hasBoundsError = hasBoundsError;
            this.feedback = feedback;
        }
    }

    /**
     * Entry point of the grader. With no arguments, evaluates the demo files in
     * the student directory. With a numeric student ID argument, prints a
     * personalized exercise statement generated deterministically from that ID.
     *
     * @param args optional single numeric student ID to generate an exercise prompt
     * @throws IOException if reading or writing source/build files fails
     */
    public static void main(String[] args) throws IOException {
        if (args.length > 0) {
            try {
                long studentId = Long.parseLong(args[0]);
                ExerciseSpec generated = ExerciseSpec.generate(studentId);
                System.out.print(generated.formatPrompt(studentId));
            } catch (NumberFormatException e) {
                System.out.println("Usage: java -cp bin FairGrader [numericStudentId]");
            }
            return;
        }

        ExerciseSpec spec = ExerciseSpec.demo();
        Path studentDir = Path.of("student");
        Path baseFile = studentDir.resolve(spec.baseClassName + ".java");
        Path subFile = studentDir.resolve(spec.subClassName + ".java");

        if (!Files.exists(baseFile) || !Files.exists(subFile)) {
            System.out.println("Error: Expected both '" + baseFile + "' and '" + subFile + "'.");
            return;
        }

        String baseCode = Files.readString(baseFile, StandardCharsets.UTF_8);
        String subCode = Files.readString(subFile, StandardCharsets.UTF_8);
        if (baseCode.isBlank() || subCode.isBlank()) {
            System.out.println("Error: One or more source files are empty. Save them before running.");
            return;
        }

        int[][] inputs = {
                { 6, 12, 5, 7 },
                { 1, 2, 3, 4 },
                { 0, 6, -6, 18 },
                { 10, 15, 20, 25, 30 },
                {}
        };
        int[] expected = computeExpectedCounts(inputs, spec.divisor);

        int totalScore = 0;

        System.out.println("=== Step 1: Compilation (" + RUBRIC_COMPILE + " pts) ===");
        Path originalBuildDir = Path.of("build_original");
        if (!compileAll(List.of(baseFile, subFile), originalBuildDir)) {
            System.out.println("  [FAIL] Compilation failed.");
            System.out.println("Final Grade: 0/" + RUBRIC_TOTAL);
            return;
        }
        totalScore += RUBRIC_COMPILE;
        System.out.println("  [PASS] Compiled successfully (+" + RUBRIC_COMPILE + " pts).");

        System.out.println("\n=== Step 2: Structure & Inheritance Checks (20 pts) ===");
        StructureResult structure = checkStructure(originalBuildDir, spec);
        System.out.print(structure.report);
        totalScore += structure.points;

        System.out.println("\n=== Step 3: Unit Tests on " + spec.subClassName + "." + spec.methodName
                + " (" + RUBRIC_TESTS + " pts) ===");
        TestResult result = runTests(originalBuildDir, spec, inputs, expected);
        System.out.print(result.feedback);

        if (result.passed == result.total) {
            totalScore += RUBRIC_TESTS;
            System.out.println("  -> All tests passed (+" + RUBRIC_TESTS + " pts).");
            System.out.println("\nFinal Grade: " + totalScore + "/" + RUBRIC_TOTAL);
            return;
        }

        if (result.hasBoundsError) {
            System.out.println("\n=== Step 4: Partial Credit Check (Off-by-One Regex Repair) ===");
            Matcher matcher = OFF_BY_ONE_PATTERN.matcher(subCode);
            String fixedCode = matcher.replaceAll("< $1.length");

            if (!fixedCode.equals(subCode)) {
                Path fixedSourceDir = Path.of("temp_fixed");
                Files.createDirectories(fixedSourceDir);
                Path fixedSubFile = fixedSourceDir.resolve(spec.subClassName + ".java");
                Files.writeString(fixedSubFile, fixedCode, StandardCharsets.UTF_8);

                Path fixedBuildDir = Path.of("build_fixed");
                if (compileAll(List.of(baseFile, fixedSubFile), fixedBuildDir)) {
                    TestResult fixedResult = runTests(fixedBuildDir, spec, inputs, expected);
                    System.out.print(fixedResult.feedback);

                    if (fixedResult.passed == fixedResult.total) {
                        int repairedPoints = RUBRIC_TESTS / 2;
                        totalScore += repairedPoints;
                        System.out.println(
                                "Diagnosis: Off-by-one loop error detected ('<= array.length' instead of '< array.length').");
                        System.out.println(
                                "Awarded 50% of test credit: +" + repairedPoints + "/" + RUBRIC_TESTS + " pts.");
                        System.out.println("\nFinal Grade: " + totalScore + "/" + RUBRIC_TOTAL);
                        return;
                    } else {
                        System.out.println(
                                "Note: Tests still fail after repairing '<=', so no repair credit is awarded.");
                    }
                }
            } else {
                System.out.println("Note: No '<= array.length' pattern matched for automatic repair.");
            }
        }

        int earnedTestPoints = (int) Math.round((RUBRIC_TESTS * (double) result.passed) / result.total);
        totalScore += earnedTestPoints;
        System.out.println("Test points earned: +" + earnedTestPoints + "/" + RUBRIC_TESTS + " pts.");
        System.out.println("\nFinal Grade: " + totalScore + "/" + RUBRIC_TOTAL);
    }

    /**
     * Computes expected counts of elements divisible by the given divisor for each
     * test array.
     *
     * @param inputs  array of integer test arrays
     * @param divisor positive divisor defined by the exercise specification
     * @return array of expected counts corresponding to each input
     */
    private static int[] computeExpectedCounts(int[][] inputs, int divisor) {
        int[] expected = new int[inputs.length];
        for (int i = 0; i < inputs.length; i++) {
            int count = 0;
            for (int value : inputs[i]) {
                if (value % divisor == 0) {
                    count++;
                }
            }
            expected[i] = count;
        }
        return expected;
    }

    /**
     * Creates a URLClassLoader isolated from the grader's own classpath (such as
     * bin/),
     * delegating only to the platform class loader for standard JDK classes.
     *
     * @param buildDir directory containing compiled .class files to load
     * @return an isolated URLClassLoader pointing strictly to buildDir
     * @throws IOException if the directory path cannot be converted to a URL
     */
    private static URLClassLoader createIsolatedLoader(Path buildDir) throws IOException {
        return new URLClassLoader(
                new URL[] { buildDir.toUri().toURL() },
                ClassLoader.getPlatformClassLoader());
    }

    /**
     * Compiles multiple Java source files together into the specified output
     * directory
     * so interdependent classes (such as a subclass and superclass) resolve
     * properly.
     *
     * @param javaFiles list of .java source files to compile together
     * @param outputDir directory where compiled .class files will be written
     * @return true if compilation succeeds with zero errors, false otherwise
     * @throws IOException if the output directory cannot be created
     */
    static boolean compileAll(List<Path> javaFiles, Path outputDir) throws IOException {
        JavaCompiler compiler = ToolProvider.getSystemJavaCompiler();
        if (compiler == null) {
            System.out.println("Error: Java compiler not found. A JDK installation is required (not JRE).");
            return false;
        }

        Files.createDirectories(outputDir);
        ByteArrayOutputStream errorStream = new ByteArrayOutputStream();

        List<String> compilerArgs = new ArrayList<>();
        compilerArgs.add("-encoding");
        compilerArgs.add("UTF-8");
        compilerArgs.add("-d");
        compilerArgs.add(outputDir.toString());
        for (Path file : javaFiles) {
            compilerArgs.add(file.toString());
        }

        int exitCode = compiler.run(null, null, errorStream, compilerArgs.toArray(new String[0]));
        if (exitCode != 0) {
            System.out.println("Compilation errors:");
            System.out.println(errorStream.toString(StandardCharsets.UTF_8));
            return false;
        }

        return true;
    }

    /**
     * Inspects compiled classes via Reflection to verify inheritance, the
     * superclass
     * field name/type/initial value, and that the subclass declares its own
     * override.
     *
     * @param buildDir directory containing the compiled .class files
     * @param spec     exercise specification defining expected names and values
     * @return a StructureResult with earned points and a detailed log
     */
    static StructureResult checkStructure(Path buildDir, ExerciseSpec spec) {
        int points = 0;
        StringBuilder log = new StringBuilder();

        try (URLClassLoader loader = createIsolatedLoader(buildDir)) {
            Class<?> baseClass = loader.loadClass(spec.baseClassName);
            Class<?> subClass = loader.loadClass(spec.subClassName);

            // Check 1: Subclass explicitly extends the required superclass
            if (baseClass.equals(subClass.getSuperclass())) {
                points += RUBRIC_EXTENDS;
                log.append("  [PASS] ").append(spec.subClassName).append(" extends ")
                        .append(spec.baseClassName).append(" (+").append(RUBRIC_EXTENDS).append(" pts)\n");
            } else {
                log.append("  [FAIL] ").append(spec.subClassName).append(" does not extend ")
                        .append(spec.baseClassName).append(" (0/").append(RUBRIC_EXTENDS).append(" pts)\n");
            }

            // Check 2: Superclass declares the required public int field with the expected
            // value
            try {
                Field field = baseClass.getDeclaredField(spec.fieldName);
                Object baseInstance = baseClass.getDeclaredConstructor().newInstance();
                boolean validType = Modifier.isPublic(field.getModifiers()) && field.getType() == int.class;
                if (validType && field.getInt(baseInstance) == spec.fieldInitialValue) {
                    points += RUBRIC_FIELD;
                    log.append("  [PASS] Field 'public int ").append(spec.fieldName)
                            .append(" = ").append(spec.fieldInitialValue).append("' verified (+")
                            .append(RUBRIC_FIELD).append(" pts)\n");
                } else {
                    log.append("  [FAIL] Field '").append(spec.fieldName)
                            .append("' must be public int initialized to ").append(spec.fieldInitialValue)
                            .append(" (0/").append(RUBRIC_FIELD).append(" pts)\n");
                }
            } catch (NoSuchFieldException e) {
                log.append("  [FAIL] Field '").append(spec.fieldName).append("' not found in ")
                        .append(spec.baseClassName).append(" (0/").append(RUBRIC_FIELD).append(" pts)\n");
            }

            // Check 3: Subclass declares its own overriding method (not merely inherited)
            try {
                Method method = subClass.getDeclaredMethod(spec.methodName, int[].class);
                boolean validSignature = Modifier.isPublic(method.getModifiers())
                        && method.getReturnType() == int.class;
                if (validSignature) {
                    points += RUBRIC_OVERRIDE;
                    log.append("  [PASS] Subclass overrides 'public int ").append(spec.methodName)
                            .append("(int[])' (+").append(RUBRIC_OVERRIDE).append(" pts)\n");
                } else {
                    log.append("  [FAIL] Method '").append(spec.methodName)
                            .append("(int[])' must be public and return int (0/").append(RUBRIC_OVERRIDE)
                            .append(" pts)\n");
                }
            } catch (NoSuchMethodException e) {
                log.append("  [FAIL] Subclass does not override '").append(spec.methodName)
                        .append("(int[])' (0/").append(RUBRIC_OVERRIDE).append(" pts)\n");
            }
        } catch (Exception e) {
            log.append("  [ERROR] Structure check failed: ").append(e.getClass().getSimpleName())
                    .append(" - ").append(e.getMessage()).append("\n");
        }

        return new StructureResult(points, log.toString());
    }

    /**
     * Loads the compiled subclass in an isolated ClassLoader and executes all unit
     * tests against the target method via Reflection.
     *
     * @param buildDir directory containing the compiled .class files
     * @param spec     exercise specification defining class and method names
     * @param inputs   array of integer arrays to pass as inputs
     * @param expected expected return values matching each input array
     * @return a TestResult summarizing passed tests, bounds errors, and log output
     */
    static TestResult runTests(Path buildDir, ExerciseSpec spec, int[][] inputs, int[] expected) {
        int passed = 0;
        boolean hasBoundsError = false;
        StringBuilder log = new StringBuilder();

        try (URLClassLoader loader = createIsolatedLoader(buildDir)) {
            Class<?> clazz = loader.loadClass(spec.subClassName);
            Object instance = clazz.getDeclaredConstructor().newInstance();
            Method method = clazz.getMethod(spec.methodName, int[].class);

            if (method.getReturnType() != int.class) {
                log.append("  [ERROR] Method '").append(spec.methodName)
                        .append("' must return int.\n");
                return new TestResult(0, inputs.length, false, log.toString());
            }

            for (int i = 0; i < inputs.length; i++) {
                // Pass a clone so student code cannot mutate the original test input
                int[] testArray = inputs[i].clone();

                try {
                    int actual = (int) method.invoke(instance, (Object) testArray);
                    if (actual == expected[i]) {
                        passed++;
                        log.append("  [PASS]  Input ").append(Arrays.toString(inputs[i]))
                                .append(" -> ").append(actual).append("\n");
                    } else {
                        log.append("  [FAIL]  Input ").append(Arrays.toString(inputs[i]))
                                .append(" | Expected: ").append(expected[i])
                                .append(" | Got: ").append(actual).append("\n");
                    }
                } catch (InvocationTargetException e) {
                    Throwable cause = e.getCause();
                    String lineInfo = "";

                    if (cause != null) {
                        if (cause instanceof ArrayIndexOutOfBoundsException) {
                            hasBoundsError = true;
                        }
                        for (StackTraceElement frame : cause.getStackTrace()) {
                            if (frame.getClassName().equals(spec.subClassName) && frame.getLineNumber() > 0) {
                                lineInfo = " (line " + frame.getLineNumber() + ")";
                                break;
                            }
                        }
                    }

                    log.append("  [CRASH] Input ").append(Arrays.toString(inputs[i]))
                            .append(" | Error: ").append(cause).append(lineInfo).append("\n");
                }
            }
        } catch (ClassNotFoundException e) {
            log.append("  [ERROR] ClassNotFoundException: Could not find '").append(e.getMessage()).append("'.\n");
        } catch (NoSuchMethodException e) {
            log.append("  [ERROR] NoSuchMethodException: Method '").append(spec.methodName)
                    .append("(int[])' not found.\n");
        } catch (Exception e) {
            log.append("  [ERROR] ").append(e.getClass().getSimpleName())
                    .append(": ").append(e.getMessage()).append("\n");
        }

        return new TestResult(passed, inputs.length, hasBoundsError, log.toString());
    }
}
