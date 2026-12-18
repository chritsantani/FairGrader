package fairgrader.exercises;

import fairgrader.core.CodeQualityChecker;
import fairgrader.core.CompilerService;
import fairgrader.core.GradingModels.AppliedPenalty;
import fairgrader.core.GradingModels.ExerciseResult;
import fairgrader.core.GradingModels.MultipleChoiceQuestion;
import fairgrader.core.GradingModels.TaskResult;
import fairgrader.core.GradingPolicy;
import fairgrader.core.SyntaxRepairer;
import fairgrader.core.TestRunner;

import java.io.IOException;
import java.lang.reflect.Method;
import java.lang.reflect.Modifier;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.LinkedList;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Exercise 7: Strings and Java Collections (ArrayList, LinkedList, boolean
 * arrays).
 * Using studentId == 0 loads the reference sample specification (Vanillon /
 * Spathilla).
 */
public class Exercise7StringsCollections implements Exercise {

    private static final Pattern OFF_BY_ONE_LIST_OR_ARRAY = Pattern.compile(
            "<=\\s*([A-Za-z_$][A-Za-z0-9_$]*\\s*\\.\\s*(?:length\\b|size\\s*\\(\\s*\\)))(?!\\s*-)");
    private static final Pattern CONTAINS_CALL = Pattern.compile(
            "\\b([A-Za-z_$][A-Za-z0-9_$]*)\\s*\\.\\s*contains\\s*\\(\\s*([A-Za-z_$][A-Za-z0-9_$]*)\\s*\\)");
    private static final Pattern SUBSTRING_FROM_ZERO = Pattern.compile(
            "\\.\\s*substring\\s*\\(\\s*0\\s*,\\s*(\\d+)\\s*\\)");

    private static final class Spec {
        final String t1Class;
        final String t1Method;
        final String t1Param1;
        final String t1Param2;
        final int prefixLength;

        final String t2Class;
        final String t2Method;
        final boolean firstExpected;
        final boolean secondExpected;

        Spec(
                String t1Class, String t1Method, String t1Param1, String t1Param2, int prefixLength,
                String t2Class, String t2Method, boolean firstExpected, boolean secondExpected) {
            this.t1Class = t1Class;
            this.t1Method = t1Method;
            this.t1Param1 = t1Param1;
            this.t1Param2 = t1Param2;
            this.prefixLength = prefixLength;
            this.t2Class = t2Class;
            this.t2Method = t2Method;
            this.firstExpected = firstExpected;
            this.secondExpected = secondExpected;
        }

        String t1File() {
            return t1Class + ".java";
        }

        String t2File() {
            return t2Class + ".java";
        }
    }

    private static final class TaskEval {
        int structurePoints;
        int testPoints;
        boolean allStructurePassed;
        boolean allTestsPassed;
        final List<String> notesEn = new ArrayList<>();
        final List<String> notesEl = new ArrayList<>();
    }

    private static final class LogicRepairOutcome {
        final TaskEval eval;
        final AppliedPenalty penalty;

        LogicRepairOutcome(TaskEval eval, AppliedPenalty penalty) {
            this.eval = eval;
            this.penalty = penalty;
        }
    }

    private static Spec specFor(long studentId) {
        if (studentId == 0) {
            return new Spec(
                    "Vanillon", "getCreeshy", "frizzing", "losing", 1,
                    "Spathilla", "sufiism", false, true);
        }
        Random r = new Random(studentId * 37L + 7L);
        List<String> classes = NameGenerator.pickClassNames(r, 2);
        List<String> methods = NameGenerator.pickMethodNames(r, 2);
        List<String> params = NameGenerator.pickParamNames(r, 2);

        String m1 = "get" + Character.toUpperCase(methods.get(0).charAt(0)) + methods.get(0).substring(1);
        int prefixLen = 1 + r.nextInt(3);
        boolean b1 = r.nextBoolean();
        boolean b2 = r.nextBoolean();

        return new Spec(
                classes.get(0), m1, params.get(0), params.get(1), prefixLen,
                classes.get(1), methods.get(1), b1, b2);
    }

    @Override
    public int getNumber() {
        return 7;
    }

    @Override
    public String getTitle(boolean greek) {
        return greek
                ? "Άσκηση 7: Εξοικείωση με τον προγραμματισμό με συμβολοσειρές και συλλογές."
                : "Exercise 7: Working with strings and collections.";
    }

    @Override
    public String getShortLabel(boolean greek) {
        return greek ? "Άσκηση 7 - Strings & Συλλογές" : "Exercise 7 - Strings & Collections";
    }

    @Override
    public List<String> getRequiredFileNames(long studentId) {
        Spec s = specFor(studentId);
        return List.of(s.t1File(), s.t2File());
    }

    @Override
    public String generatePrompt(long studentId, boolean greek) {
        Spec s = specFor(studentId);
        if (greek) {
            return getTitle(true) + "\n\n"
                    + "Task 1\n"
                    + "Να γραφεί μια κλάση με όνομα " + s.t1Class + " και προσδιοριστή public "
                    + "η οποία να περιέχει δημόσια ορατή στατική μέθοδο με όνομα " + s.t1Method
                    + " και με ορίσματα τα " + s.t1Param1 + ", " + s.t1Param2
                    + " τύπου συμβολοσειράς (String) και η οποία επιστρέφει συμβολοσειρά. "
                    + "Η μέθοδος " + s.t1Method + " ελέγχει αν η συμβολοσειρά " + s.t1Param1
                    + " είναι τμήμα της " + s.t1Param2
                    + " και σε περίπτωση που επαληθεύεται επιστρέφει τους πρώτους " + s.prefixLength
                    + " χαρακτήρες της συμβολοσειράς " + s.t1Param2 + ". "
                    + "Εάν δεν επαληθεύεται, επιστρέφει ως συμβολοσειρά το μήκος της συμβολοσειράς "
                    + s.t1Param1 + ".\n\n"
                    + "Task 2\n"
                    + "Να γραφεί μια κλάση " + s.t2Class + " με δημόσιο προσδιοριστή. "
                    + "Πρέπει να περιέχει μια δημόσια στατική μέθοδο " + s.t2Method
                    + " που λαμβάνει ως όρισμα μια συλλογή τύπου ArrayList από String "
                    + "και δύο πίνακες στοιχείων τύπου boolean (όλα έχουν το ίδιο πλήθος στοιχείων). "
                    + "Η μέθοδος επιστρέφει μια συλλογή τύπου LinkedList από String "
                    + "που αποτελείται από τα στοιχεία της συλλογής του πρώτου ορίσματος "
                    + "για τα οποία το αντίστοιχο στοιχείο του πρώτου πίνακα έχει την τιμή " + s.firstExpected
                    + " και το αντίστοιχο στοιχείο του δεύτερου πίνακα έχει την τιμή " + s.secondExpected + ".\n\n"
                    + "Αναμενόμενα αρχεία στον φάκελο λύσεων: " + s.t1File() + ", " + s.t2File();
        }
        return getTitle(false) + "\n\n"
                + "Task 1\n"
                + "Write a public class " + s.t1Class + " with a public static method "
                + "String " + s.t1Method + "(String " + s.t1Param1 + ", String " + s.t1Param2 + "). "
                + "If " + s.t1Param1 + " is a substring of " + s.t1Param2
                + ", return the first " + s.prefixLength + " character(s) of " + s.t1Param2
                + "; otherwise return the length of " + s.t1Param1 + " as a String.\n\n"
                + "Task 2\n"
                + "Write a public class " + s.t2Class + " with a public static method "
                + "LinkedList<String> " + s.t2Method + "(ArrayList<String> items, boolean[] first, boolean[] second). "
                + "All arguments have equal length. Return a LinkedList<String> containing every element "
                + "where first[i] == " + s.firstExpected + " and second[i] == " + s.secondExpected + ".\n\n"
                + "Expected files in source folder: " + s.t1File() + ", " + s.t2File();
    }

    @Override
    public ExerciseResult evaluate(long studentId, Path sourceFolder, GradingPolicy policy) {
        Spec s = specFor(studentId);
        ExerciseResult result = new ExerciseResult(getNumber(), getTitle(false), getTitle(true));
        result.taskResults.add(evaluateTask1(sourceFolder, s, policy));
        result.taskResults.add(evaluateTask2(sourceFolder, s, policy));
        return result;
    }

    private TaskResult evaluateTask1(Path folder, Spec s, GradingPolicy policy) {
        TaskResult task = new TaskResult(
                1,
                "Task 1 (" + s.t1Class + "." + s.t1Method + ")",
                "Task 1 (" + s.t1Class + "." + s.t1Method + ")");
        Map<String, String> sources = readSingleFile(folder, s.t1File(), task);
        if (sources.isEmpty()) {
            task.qualityScore = 0;
            return task;
        }

        applyQuality(sources, policy, task);
        gradeTask(
                sources,
                s.t1File(),
                policy,
                task,
                (dir, p, sw, tw) -> runTask1Eval(dir, s, p, sw, tw),
                (base, p, sw, tw) -> tryTask1LogicRepairs(base, s, p, sw, tw),
                clean -> staticFallbackTask1(clean, s, policy.getInt("rubric.structure.points", 20), task));
        return task;
    }

    private TaskResult evaluateTask2(Path folder, Spec s, GradingPolicy policy) {
        TaskResult task = new TaskResult(
                2,
                "Task 2 (" + s.t2Class + "." + s.t2Method + ")",
                "Task 2 (" + s.t2Class + "." + s.t2Method + ")");
        Map<String, String> sources = readSingleFile(folder, s.t2File(), task);
        if (sources.isEmpty()) {
            task.qualityScore = 0;
            return task;
        }

        applyQuality(sources, policy, task);
        gradeTask(
                sources,
                s.t2File(),
                policy,
                task,
                (dir, p, sw, tw) -> runTask2Eval(dir, s, p, sw, tw),
                (base, p, sw, tw) -> tryTask2LogicRepairs(base, s, p, sw, tw),
                clean -> staticFallbackTask2(clean, s, policy.getInt("rubric.structure.points", 20), task));
        return task;
    }

    @FunctionalInterface
    private interface EvaluatorFn {
        TaskEval run(Path buildDir, GradingPolicy policy, int structureWeight, int testsWeight);
    }

    @FunctionalInterface
    private interface LogicRepairFn {
        LogicRepairOutcome run(Map<String, String> sources, GradingPolicy policy, int structureWeight, int testsWeight);
    }

    @FunctionalInterface
    private interface StaticFallbackFn {
        int score(String strippedCode);
    }

    private void gradeTask(
            Map<String, String> sources,
            String fileName,
            GradingPolicy policy,
            TaskResult task,
            EvaluatorFn evaluator,
            LogicRepairFn logicRepairer,
            StaticFallbackFn staticFallback) {

        int compileWeight = policy.getInt("rubric.compile.points", 10);
        int structureWeight = policy.getInt("rubric.structure.points", 20);
        int testsWeight = policy.getInt("rubric.tests.points", 70);
        int maxPenaltyCap = policy.getInt("penalty.max_total_percent", 65);
        int maxLogicFixes = policy.getInt("repair.max_logic_fixes", 1);

        CompilerService.CompileOutcome initial;
        try {
            initial = CompilerService.compileSources(sources);
        } catch (IOException | IllegalStateException e) {
            task.addMessage("Compiler error: " + e.getMessage(), "Σφάλμα μεταγλωττιστή: " + e.getMessage());
            return;
        }

        if (initial.success) {
            try {
                TaskEval eval = evaluator.run(initial.buildDir, policy, structureWeight, testsWeight);
                task.messagesEn.addAll(eval.notesEn);
                task.messagesEl.addAll(eval.notesEl);

                boolean fullPass = eval.allStructurePassed && eval.allTestsPassed;
                task.strictCorrect = fullPass;
                task.strictScore = fullPass ? 100 : 0;

                task.fairScore = Math.min(100, compileWeight + eval.structurePoints + eval.testPoints);

                if (!eval.allTestsPassed && maxLogicFixes > 0) {
                    LogicRepairOutcome rep = logicRepairer.run(sources, policy, structureWeight, testsWeight);
                    if (rep != null) {
                        int penalty = Math.min(maxPenaltyCap, rep.penalty.percentPenalty);
                        int repScore = Math.max(0,
                                (compileWeight + rep.eval.structurePoints + rep.eval.testPoints) - penalty);
                        if (repScore > task.fairScore) {
                            task.appliedPenalties.add(rep.penalty);
                            task.addMessage(
                                    "Logic repair succeeded: " + rep.penalty.descriptionEn + " (-" + penalty + "%).",
                                    "Επιτυχής λογική διόρθωση: " + rep.penalty.descriptionEl + " (-" + penalty + "%).");
                            task.fairScore = repScore;
                        } else {
                            task.addMessage(
                                    "Note: Proportional score (" + task.fairScore
                                            + "%) exceeds single-fix penalty score (" + repScore + "%).",
                                    "Σημείωση: Ο αναλογικός βαθμός (" + task.fairScore
                                            + "%) είναι μεγαλύτερος από τον βαθμό με ποινή (" + repScore + "%).");
                        }
                    }
                }
            } finally {
                CompilerService.cleanupBuildDir(initial.buildDir);
            }
            return;
        }

        task.strictCorrect = false;
        task.strictScore = 0;
        task.addMessage(
                "Compilation failed:\n" + initial.formatErrors().trim(),
                "Αποτυχία μεταγλώττισης:\n" + initial.formatErrors().trim());

        SyntaxRepairer.RepairOutcome repair;
        try {
            repair = SyntaxRepairer.attemptRepair(sources, initial.errors, policy);
        } catch (IOException e) {
            String clean = CodeQualityChecker.stripCommentsAndStrings(sources.getOrDefault(fileName, ""));
            task.fairScore = staticFallback.score(clean);
            return;
        }

        if (!repair.compiled) {
            task.addMessage(
                    "Automatic syntax repair could not produce compilable code; applying partial structural credit.",
                    "Η αυτόματη συντακτική διόρθωση δεν πέτυχε μεταγλώττιση· δίνεται μερικός βαθμός δομής.");
            String clean = CodeQualityChecker.stripCommentsAndStrings(sources.getOrDefault(fileName, ""));
            task.fairScore = staticFallback.score(clean);
            return;
        }

        try {
            int syntaxPenaltySum = 0;
            for (AppliedPenalty p : repair.penalties) {
                task.appliedPenalties.add(p);
                syntaxPenaltySum += p.percentPenalty;
            }
            task.addMessage(
                    "Temporary syntax repair enabled compilation (" + repair.penalties.size() + " fix(es)).",
                    "Η προσωρινή συντακτική διόρθωση επέτρεψε μεταγλώττιση (" + repair.penalties.size()
                            + " διόρθωση/εις).");

            TaskEval eval = evaluator.run(repair.buildDir, policy, structureWeight, testsWeight);
            task.messagesEn.addAll(eval.notesEn);
            task.messagesEl.addAll(eval.notesEl);

            int baseEarned = compileWeight + eval.structurePoints + eval.testPoints;
            task.fairScore = Math.max(0, baseEarned - Math.min(maxPenaltyCap, syntaxPenaltySum));

            if (!eval.allTestsPassed && maxLogicFixes > 0) {
                LogicRepairOutcome rep = logicRepairer.run(repair.repairedSources, policy, structureWeight,
                        testsWeight);
                if (rep != null) {
                    int totalPenalty = Math.min(maxPenaltyCap, syntaxPenaltySum + rep.penalty.percentPenalty);
                    int repScore = Math.max(0,
                            (compileWeight + rep.eval.structurePoints + rep.eval.testPoints) - totalPenalty);
                    if (repScore > task.fairScore) {
                        task.appliedPenalties.add(rep.penalty);
                        task.addMessage(
                                "Additional logic repair succeeded: " + rep.penalty.descriptionEn + ".",
                                "Επιπλέον λογική διόρθωση πέτυχε: " + rep.penalty.descriptionEl + ".");
                        task.fairScore = repScore;
                    }
                }
            }
        } finally {
            CompilerService.cleanupBuildDir(repair.buildDir);
        }
    }

    private TaskEval runTask1Eval(Path buildDir, Spec s, GradingPolicy policy, int structureWeight, int testsWeight) {
        TaskEval out = new TaskEval();
        int timeout = policy.getInt("timeout.seconds", 2);
        int structPassed = 0;

        try (URLClassLoader loader = CompilerService.createIsolatedLoader(buildDir)) {
            Class<?> clazz = loader.loadClass(s.t1Class);
            if (Modifier.isPublic(clazz.getModifiers())) {
                structPassed++;
                out.notesEn.add("[PASS] Public class " + s.t1Class);
                out.notesEl.add("[OK] Δημόσια κλάση " + s.t1Class);
            } else {
                out.notesEn.add("[FAIL] Class " + s.t1Class + " must be public");
                out.notesEl.add("[ΛΑΘΟΣ] Η κλάση " + s.t1Class + " πρέπει να είναι public");
            }

            Method method = null;
            try {
                Method m = clazz.getDeclaredMethod(s.t1Method, String.class, String.class);
                structPassed++;
                out.notesEn.add("[PASS] Method " + s.t1Method + "(String, String) found");
                out.notesEl.add("[OK] Βρέθηκε η μέθοδος " + s.t1Method + "(String, String)");

                if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())) {
                    structPassed++;
                    out.notesEn.add("[PASS] Modifiers public static");
                    out.notesEl.add("[OK] Προσδιοριστές public static");
                } else {
                    out.notesEn.add("[FAIL] Method must be public static");
                    out.notesEl.add("[ΛΑΘΟΣ] Η μέθοδος πρέπει να είναι public static");
                }

                if (m.getReturnType() == String.class) {
                    structPassed++;
                    method = m;
                    out.notesEn.add("[PASS] Return type String");
                    out.notesEl.add("[OK] Τύπος επιστροφής String");
                } else {
                    out.notesEn.add("[FAIL] Return type must be String");
                    out.notesEl.add("[ΛΑΘΟΣ] Ο τύπος επιστροφής πρέπει να είναι String");
                }
            } catch (NoSuchMethodException e) {
                out.notesEn.add("[FAIL] Method " + s.t1Method + "(String, String) not found");
                out.notesEl.add("[ΛΑΘΟΣ] Δεν βρέθηκε η μέθοδος " + s.t1Method + "(String, String)");
            }

            out.structurePoints = (int) Math.round(structureWeight * (structPassed / 4.0));
            out.allStructurePassed = (structPassed == 4);

            String[][] cases = {
                    { "ab", "xabyz" },
                    { "cat", "concatenate" },
                    { "", "hello" },
                    { "xyz", "hello" },
                    { "Java", "java" },
                    { "longerword", "abc" }
            };

            int passed = 0;
            if (method != null) {
                final Method target = method;
                for (String[] pair : cases) {
                    String a = pair[0];
                    String b = pair[1];
                    String expected = b.contains(a)
                            ? b.substring(0, s.prefixLength)
                            : String.valueOf(a.length());

                    TestRunner.InvocationOutcome<Object> inv = TestRunner.runWithTimeout(
                            () -> target.invoke(null, a, b),
                            timeout,
                            s.t1Class);
                    String label = "(\"" + a + "\", \"" + b + "\")";

                    if (inv.timedOut) {
                        out.notesEn.add("[TIMEOUT] " + s.t1Method + label + " exceeded " + timeout + "s");
                        out.notesEl.add("[TIMEOUT] Η " + s.t1Method + label + " ξεπέρασε τα " + timeout + "s");
                        break;
                    } else if (inv.completedNormally && expected.equals(inv.value)) {
                        passed++;
                        out.notesEn.add("[PASS] " + s.t1Method + label + " -> \"" + inv.value + "\"");
                        out.notesEl.add("[OK] " + s.t1Method + label + " -> \"" + inv.value + "\"");
                    } else if (inv.completedNormally) {
                        out.notesEn.add("[FAIL] " + s.t1Method + label + " | Expected: \"" + expected + "\" | Got: \""
                                + inv.value + "\"");
                        out.notesEl.add("[ΛΑΘΟΣ] " + s.t1Method + label + " | Αναμενόταν: \"" + expected
                                + "\" | Πήρα: \"" + inv.value + "\"");
                    } else {
                        String lineInfo = (inv.errorLine > 0) ? " (line " + inv.errorLine + ")" : "";
                        out.notesEn.add("[CRASH] " + s.t1Method + label + " | " + inv.thrown + lineInfo);
                        out.notesEl.add("[ΣΦΑΛΜΑ] " + s.t1Method + label + " | " + inv.thrown + lineInfo);
                    }
                }
            }

            out.testPoints = (int) Math.round(testsWeight * (passed / (double) cases.length));
            out.allTestsPassed = (passed == cases.length);
        } catch (ClassNotFoundException e) {
            out.notesEn.add("[FAIL] Class " + s.t1Class + " not found");
            out.notesEl.add("[ΛΑΘΟΣ] Δεν βρέθηκε η κλάση " + s.t1Class);
        } catch (Exception e) {
            out.notesEn.add("[ERROR] " + e.getMessage());
            out.notesEl.add("[ΣΦΑΛΜΑ] " + e.getMessage());
        }

        return out;
    }

    private TaskEval runTask2Eval(Path buildDir, Spec s, GradingPolicy policy, int structureWeight, int testsWeight) {
        TaskEval out = new TaskEval();
        int timeout = policy.getInt("timeout.seconds", 2);
        int structPassed = 0;

        try (URLClassLoader loader = CompilerService.createIsolatedLoader(buildDir)) {
            Class<?> clazz = loader.loadClass(s.t2Class);
            if (Modifier.isPublic(clazz.getModifiers())) {
                structPassed++;
                out.notesEn.add("[PASS] Public class " + s.t2Class);
                out.notesEl.add("[OK] Δημόσια κλάση " + s.t2Class);
            } else {
                out.notesEn.add("[FAIL] Class " + s.t2Class + " must be public");
                out.notesEl.add("[ΛΑΘΟΣ] Η κλάση " + s.t2Class + " πρέπει να είναι public");
            }

            Method method = null;
            try {
                Method m = clazz.getDeclaredMethod(s.t2Method, ArrayList.class, boolean[].class, boolean[].class);
                structPassed++;
                out.notesEn.add("[PASS] Method " + s.t2Method + "(ArrayList, boolean[], boolean[]) found");
                out.notesEl.add("[OK] Βρέθηκε η μέθοδος " + s.t2Method + "(ArrayList, boolean[], boolean[])");

                if (Modifier.isPublic(m.getModifiers()) && Modifier.isStatic(m.getModifiers())) {
                    structPassed++;
                    out.notesEn.add("[PASS] Modifiers public static");
                    out.notesEl.add("[OK] Προσδιοριστές public static");
                } else {
                    out.notesEn.add("[FAIL] Method must be public static");
                    out.notesEl.add("[ΛΑΘΟΣ] Η μέθοδος πρέπει να είναι public static");
                }

                if (m.getReturnType() == LinkedList.class) {
                    structPassed++;
                    method = m;
                    out.notesEn.add("[PASS] Return type LinkedList");
                    out.notesEl.add("[OK] Τύπος επιστροφής LinkedList");
                } else {
                    out.notesEn.add("[FAIL] Return type must be LinkedList");
                    out.notesEl.add("[ΛΑΘΟΣ] Ο τύπος επιστροφής πρέπει να είναι LinkedList");
                }
            } catch (NoSuchMethodException e) {
                out.notesEn.add("[FAIL] Method " + s.t2Method + "(ArrayList, boolean[], boolean[]) not found");
                out.notesEl.add("[ΛΑΘΟΣ] Δεν βρέθηκε η μέθοδος " + s.t2Method + "(ArrayList, boolean[], boolean[])");
            }

            out.structurePoints = (int) Math.round(structureWeight * (structPassed / 4.0));
            out.allStructurePassed = (structPassed == 4);

            List<List<String>> lists = List.of(
                    List.of("a", "b", "c", "d"),
                    List.of("one", "two", "three"),
                    List.of("x", "y"),
                    List.of(),
                    List.of("k", "m", "k", "n"));
            boolean[][] firsts = {
                    { false, true, false, true },
                    { !s.firstExpected, !s.firstExpected, !s.firstExpected },
                    { s.firstExpected, s.firstExpected },
                    {},
                    { s.firstExpected, !s.firstExpected, s.firstExpected, s.firstExpected }
            };
            boolean[][] seconds = {
                    { true, true, false, false },
                    { s.secondExpected, !s.secondExpected, s.secondExpected },
                    { s.secondExpected, s.secondExpected },
                    {},
                    { s.secondExpected, s.secondExpected, s.secondExpected, !s.secondExpected }
            };

            int passed = 0;
            if (method != null) {
                final Method target = method;
                for (int i = 0; i < lists.size(); i++) {
                    ArrayList<String> inputList = new ArrayList<>(lists.get(i));
                    boolean[] b1 = firsts[i].clone();
                    boolean[] b2 = seconds[i].clone();

                    LinkedList<String> expected = new LinkedList<>();
                    for (int j = 0; j < inputList.size(); j++) {
                        if (b1[j] == s.firstExpected && b2[j] == s.secondExpected) {
                            expected.add(inputList.get(j));
                        }
                    }

                    TestRunner.InvocationOutcome<Object> inv = TestRunner.runWithTimeout(
                            () -> target.invoke(null, inputList, b1, b2),
                            timeout,
                            s.t2Class);
                    String label = lists.get(i) + ", " + Arrays.toString(firsts[i]) + ", "
                            + Arrays.toString(seconds[i]);

                    if (inv.timedOut) {
                        out.notesEn.add("[TIMEOUT] Test " + (i + 1) + " exceeded " + timeout + "s");
                        out.notesEl.add("[TIMEOUT] Το τεστ " + (i + 1) + " ξεπέρασε τα " + timeout + "s");
                        break;
                    } else if (inv.completedNormally && inv.value instanceof LinkedList && expected.equals(inv.value)) {
                        passed++;
                        out.notesEn.add("[PASS] " + label + " -> " + inv.value);
                        out.notesEl.add("[OK] " + label + " -> " + inv.value);
                    } else if (inv.completedNormally) {
                        out.notesEn.add("[FAIL] " + label + " | Expected: " + expected + " | Got: " + inv.value);
                        out.notesEl.add("[ΛΑΘΟΣ] " + label + " | Αναμενόταν: " + expected + " | Πήρα: " + inv.value);
                    } else {
                        String lineInfo = (inv.errorLine > 0) ? " (line " + inv.errorLine + ")" : "";
                        out.notesEn.add("[CRASH] " + label + " | " + inv.thrown + lineInfo);
                        out.notesEl.add("[ΣΦΑΛΜΑ] " + label + " | " + inv.thrown + lineInfo);
                    }
                }
            }

            out.testPoints = (int) Math.round(testsWeight * (passed / (double) lists.size()));
            out.allTestsPassed = (passed == lists.size());
        } catch (ClassNotFoundException e) {
            out.notesEn.add("[FAIL] Class " + s.t2Class + " not found");
            out.notesEl.add("[ΛΑΘΟΣ] Δεν βρέθηκε η κλάση " + s.t2Class);
        } catch (Exception e) {
            out.notesEn.add("[ERROR] " + e.getMessage());
            out.notesEl.add("[ΣΦΑΛΜΑ] " + e.getMessage());
        }

        return out;
    }

    private LogicRepairOutcome tryTask1LogicRepairs(
            Map<String, String> sources, Spec s, GradingPolicy policy, int sw, int tw) {

        String code = sources.get(s.t1File());
        if (code == null) {
            return null;
        }

        // Candidate 1: Reversed contains() call
        Matcher cm = CONTAINS_CALL.matcher(code);
        if (cm.find()) {
            String swapped = cm.replaceFirst("$2.contains($1)");
            String key = "penalty.logic.boolean_condition";
            LogicRepairOutcome res = testCandidate(
                    sources, s.t1File(), swapped,
                    new AppliedPenalty(
                            key,
                            "Reversed contains() arguments",
                            "Αντεστραμμένα ορίσματα στη contains()",
                            policy.getInt(key, 25),
                            s.t1File(), -1),
                    dir -> runTask1Eval(dir, s, policy, sw, tw));
            if (res != null) {
                return res;
            }
        }

        // Candidate 2: equals() instead of contains()
        if (code.contains(".equals(")) {
            String patched = code.replaceFirst("\\.equals\\(", ".contains(");
            String key = "penalty.logic.boolean_condition";
            LogicRepairOutcome res = testCandidate(
                    sources, s.t1File(), patched,
                    new AppliedPenalty(
                            key,
                            "Used equals() instead of contains()",
                            "Χρήση equals() αντί για contains()",
                            policy.getInt(key, 25),
                            s.t1File(), -1),
                    dir -> runTask1Eval(dir, s, policy, sw, tw));
            if (res != null) {
                return res;
            }
        }

        // Candidate 3: Wrong upper bound in substring(0, n)
        Matcher sm = SUBSTRING_FROM_ZERO.matcher(code);
        if (sm.find()) {
            int foundEnd = Integer.parseInt(sm.group(1));
            if (foundEnd != s.prefixLength) {
                String patched = sm.replaceFirst(".substring(0, " + s.prefixLength + ")");
                String key = "penalty.logic.substring_bounds";
                LogicRepairOutcome res = testCandidate(
                        sources, s.t1File(), patched,
                        new AppliedPenalty(
                                key,
                                "Wrong substring end index (" + foundEnd + " instead of " + s.prefixLength + ")",
                                "Λάθος όριο στη substring (" + foundEnd + " αντί για " + s.prefixLength + ")",
                                policy.getInt(key, 25),
                                s.t1File(), -1),
                        dir -> runTask1Eval(dir, s, policy, sw, tw));
                if (res != null) {
                    return res;
                }
            }
        }

        return null;
    }

    private LogicRepairOutcome tryTask2LogicRepairs(
            Map<String, String> sources, Spec s, GradingPolicy policy, int sw, int tw) {

        String code = sources.get(s.t2File());
        if (code == null) {
            return null;
        }

        // Candidate 1: Off-by-one loop ("<= list.size()" or "<= arr.length")
        Matcher offByOne = OFF_BY_ONE_LIST_OR_ARRAY.matcher(code);
        if (offByOne.find()) {
            String patched = offByOne.replaceAll("< $1");
            String key = "penalty.logic.off_by_one";
            LogicRepairOutcome res = testCandidate(
                    sources, s.t2File(), patched,
                    new AppliedPenalty(
                            key,
                            "Off-by-one loop condition ('<=' instead of '<')",
                            "Οριακό λάθος βρόχου ('<=' αντί για '<')",
                            policy.getInt(key, 25),
                            s.t2File(), -1),
                    dir -> runTask2Eval(dir, s, policy, sw, tw));
            if (res != null) {
                return res;
            }
        }

        // Candidate 2: Logical OR ("||") instead of AND ("&&")
        if (code.contains("||")) {
            String patched = code.replaceFirst("\\|\\|", "&&");
            String key = "penalty.logic.boolean_condition";
            LogicRepairOutcome res = testCandidate(
                    sources, s.t2File(), patched,
                    new AppliedPenalty(
                            key,
                            "Used '||' instead of '&&' in filter condition",
                            "Χρήση '||' αντί για '&&' στη συνθήκη φίλτρου",
                            policy.getInt(key, 25),
                            s.t2File(), -1),
                    dir -> runTask2Eval(dir, s, policy, sw, tw));
            if (res != null) {
                return res;
            }
        }

        return null;
    }

    private LogicRepairOutcome testCandidate(
            Map<String, String> baseSources,
            String fileName,
            String patchedCode,
            AppliedPenalty penalty,
            java.util.function.Function<Path, TaskEval> evalFn) {

        Map<String, String> candidate = new LinkedHashMap<>(baseSources);
        candidate.put(fileName, patchedCode);

        try {
            CompilerService.CompileOutcome compiled = CompilerService.compileSources(candidate);
            if (!compiled.success) {
                return null;
            }
            try {
                TaskEval eval = evalFn.apply(compiled.buildDir);
                if (eval.allTestsPassed) {
                    return new LogicRepairOutcome(eval, penalty);
                }
            } finally {
                CompilerService.cleanupBuildDir(compiled.buildDir);
            }
        } catch (IOException ignored) {
            return null;
        }
        return null;
    }

    private int staticFallbackTask1(String clean, Spec s, int sw, TaskResult task) {
        int hits = 0;
        if (Pattern.compile("\\bclass\\s+" + s.t1Class + "\\b").matcher(clean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found class " + s.t1Class, "[ΜΕΡΙΚΟ] Βρέθηκε η κλάση " + s.t1Class);
        }
        if (Pattern.compile("\\b" + s.t1Method + "\\s*\\(\\s*String").matcher(clean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found method " + s.t1Method, "[ΜΕΡΙΚΟ] Βρέθηκε η μέθοδος " + s.t1Method);
        }
        if (clean.contains(".contains(")) {
            hits++;
            task.addMessage("[PARTIAL] Found contains() call", "[ΜΕΡΙΚΟ] Βρέθηκε κλήση contains()");
        }
        if (clean.contains(".substring(") || clean.contains(".length(")) {
            hits++;
            task.addMessage("[PARTIAL] Found substring()/length() call", "[ΜΕΡΙΚΟ] Βρέθηκε substring()/length()");
        }
        return (int) Math.round(sw * (hits / 4.0));
    }

    private int staticFallbackTask2(String clean, Spec s, int sw, TaskResult task) {
        int hits = 0;
        if (Pattern.compile("\\bclass\\s+" + s.t2Class + "\\b").matcher(clean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found class " + s.t2Class, "[ΜΕΡΙΚΟ] Βρέθηκε η κλάση " + s.t2Class);
        }
        if (Pattern.compile("\\b" + s.t2Method + "\\s*\\(").matcher(clean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found method " + s.t2Method, "[ΜΕΡΙΚΟ] Βρέθηκε η μέθοδος " + s.t2Method);
        }
        if (clean.contains("ArrayList") && clean.contains("LinkedList")) {
            hits++;
            task.addMessage("[PARTIAL] Found ArrayList & LinkedList types",
                    "[ΜΕΡΙΚΟ] Βρέθηκαν τύποι ArrayList & LinkedList");
        }
        if (Pattern.compile("\\bfor\\b").matcher(clean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found loop structure", "[ΜΕΡΙΚΟ] Βρέθηκε δομή επανάληψης");
        }
        return (int) Math.round(sw * (hits / 4.0));
    }

    private static Map<String, String> readSingleFile(Path folder, String fileName, TaskResult task) {
        Map<String, String> map = new LinkedHashMap<>();
        if (folder == null || !Files.isDirectory(folder)) {
            task.addMessage("[ERROR] Invalid source folder.", "[ΣΦΑΛΜΑ] Μη έγκυρος φάκελος λύσεων.");
            return map;
        }
        Path file = folder.resolve(fileName);
        if (!Files.exists(file)) {
            task.addMessage("[MISSING] File not found: " + fileName, "[ΛΕΙΠΕΙ] Δεν βρέθηκε το αρχείο: " + fileName);
            return map;
        }
        try {
            String content = Files.readString(file, StandardCharsets.UTF_8);
            if (content.isBlank()) {
                task.addMessage("[EMPTY] File is empty: " + fileName, "[ΚΕΝΟ] Το αρχείο είναι κενό: " + fileName);
                return map;
            }
            map.put(fileName, content);
        } catch (IOException e) {
            task.addMessage("[ERROR] Could not read " + fileName, "[ΣΦΑΛΜΑ] Αδυναμία ανάγνωσης " + fileName);
        }
        return map;
    }

    private static void applyQuality(Map<String, String> sources, GradingPolicy policy, TaskResult task) {
        CodeQualityChecker.QualityOutcome q = CodeQualityChecker.analyze(sources, policy);
        task.qualityScore = q.score;
        task.qualityNotesEn.addAll(q.notesEn);
        task.qualityNotesEl.addAll(q.notesEl);
    }

    @Override
    public List<MultipleChoiceQuestion> getMultipleChoiceQuestions() {
        return List.of(
                new MultipleChoiceQuestion(
                        "What does \"hello\".substring(0, 2) return in Java?",
                        "Τι επιστρέφει η έκφραση \"hello\".substring(0, 2) στη Java;",
                        new String[] { "\"he\"", "\"hel\"", "\"el\"", "\"h\"" },
                        new String[] { "\"he\"", "\"hel\"", "\"el\"", "\"h\"" },
                        0,
                        "The start index is inclusive (0) and the end index is exclusive (2), giving characters 0 and 1.",
                        "Ο δείκτης αρχής (0) συμπεριλαμβάνεται, ενώ ο δείκτης τέλους (2) δεν συμπεριλαμβάνεται, άρα επιστρέφει τους χαρακτήρες 0 και 1."),
                new MultipleChoiceQuestion(
                        "Which method returns the number of elements stored in an ArrayList or LinkedList?",
                        "Ποια μέθοδος επιστρέφει το πλήθος στοιχείων μιας ArrayList ή LinkedList;",
                        new String[] { ".length", ".length()", ".size()", ".count()" },
                        new String[] { ".length", ".length()", ".size()", ".count()" },
                        2,
                        "Arrays use the field .length, Strings use .length(), and Collections (List) use .size().",
                        "Οι πίνακες έχουν το πεδίο .length, τα String έχουν .length(), και οι συλλογές (List) έχουν .size()."),
                new MultipleChoiceQuestion(
                        "How does String equality comparison work properly in Java?",
                        "Πώς συγκρίνεται σωστά αν δύο String έχουν το ίδιο περιεχόμενο στη Java;",
                        new String[] { "s1 == s2", "s1.equals(s2)", "s1 = s2", "s1.same(s2)" },
                        new String[] { "s1 == s2", "s1.equals(s2)", "s1 = s2", "s1.same(s2)" },
                        1,
                        "== compares object references; .equals() compares the actual character sequences.",
                        "Το == συγκρίνει αναφορές μνήμης· το .equals() συγκρίνει τους ίδιους τους χαρακτήρες."));
    }
}
