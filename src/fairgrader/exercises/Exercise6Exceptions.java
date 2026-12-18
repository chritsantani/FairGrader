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
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Random;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Exercise 6: Throwing and catching custom checked exceptions.
 * Using studentId == 0 loads the reference sample specification (Origanum /
 * Leachy / Acoemetic).
 */
public class Exercise6Exceptions implements Exercise {

    private static final class Spec {
        final String mainClass;
        final String ex1Class;
        final String ex2Class;
        final String throwMethod;
        final String catchMethod;
        final int threshold;
        final float testArg;
        final int returnOnEx1;
        final int returnOnEx2;

        Spec(
                String mainClass,
                String ex1Class,
                String ex2Class,
                String throwMethod,
                String catchMethod,
                int threshold,
                float testArg,
                int returnOnEx1,
                int returnOnEx2) {
            this.mainClass = mainClass;
            this.ex1Class = ex1Class;
            this.ex2Class = ex2Class;
            this.throwMethod = throwMethod;
            this.catchMethod = catchMethod;
            this.threshold = threshold;
            this.testArg = testArg;
            this.returnOnEx1 = returnOnEx1;
            this.returnOnEx2 = returnOnEx2;
        }

        String mainFile() {
            return mainClass + ".java";
        }

        String ex1File() {
            return ex1Class + ".java";
        }

        String ex2File() {
            return ex2Class + ".java";
        }

        List<String> files() {
            return List.of(mainFile(), ex1File(), ex2File());
        }

        int expectedCatchReturn() {
            return (testArg < threshold) ? returnOnEx1 : returnOnEx2;
        }
    }

    private static final class EvalOutcome {
        int structurePoints;
        int testPoints;
        int beparsePassed;
        int beparseTotal;
        boolean kaolinizePassed;
        Integer kaolinizeActual;
        boolean allStructurePassed;
        boolean allTestsPassed;
        final List<String> notesEn = new ArrayList<>();
        final List<String> notesEl = new ArrayList<>();
    }

    private static Spec specFor(long studentId) {
        if (studentId == 0) {
            return new Spec(
                    "Origanum", "Leachy", "Acoemetic",
                    "beparse", "kaolinize",
                    123, 99.12F, 960, 272);
        }
        Random r = new Random(studentId * 31L + 6L);
        List<String> classes = NameGenerator.pickClassNames(r, 1);
        List<String> exceptions = NameGenerator.pickExceptionNames(r, 2);
        List<String> methods = NameGenerator.pickMethodNames(r, 2);

        int threshold = 50 + r.nextInt(151);
        boolean below = r.nextBoolean();
        int offset = 5 + r.nextInt(35);
        int frac = 1 + r.nextInt(98);
        float testArg = below
                ? (threshold - offset + frac / 100.0F)
                : (threshold + offset + frac / 100.0F);
        testArg = Math.round(testArg * 100.0F) / 100.0F;

        int ret1 = 100 + r.nextInt(801);
        int ret2 = 100 + r.nextInt(801);
        while (ret2 == ret1) {
            ret2 = 100 + r.nextInt(801);
        }

        return new Spec(
                classes.get(0), exceptions.get(0), exceptions.get(1),
                methods.get(0), methods.get(1),
                threshold, testArg, ret1, ret2);
    }

    @Override
    public int getNumber() {
        return 6;
    }

    @Override
    public String getTitle(boolean greek) {
        return greek
                ? "Άσκηση 6: Παραγωγή και έλεγχος εξαιρέσεων."
                : "Exercise 6: Throwing and catching exceptions.";
    }

    @Override
    public String getShortLabel(boolean greek) {
        return greek ? "Άσκηση 6 - Εξαιρέσεις" : "Exercise 6 - Exceptions";
    }

    @Override
    public List<String> getRequiredFileNames(long studentId) {
        return specFor(studentId).files();
    }

    @Override
    public String generatePrompt(long studentId, boolean greek) {
        Spec s = specFor(studentId);
        String testArgText = String.format(Locale.US, "%.2fF", s.testArg);
        if (greek) {
            return getTitle(true) + "\n\n"
                    + "Task 1\n"
                    + "Να γραφεί μια δημόσια κλάση με όνομα " + s.mainClass
                    + " η οποία να περιέχει μια δημόσια στατική μέθοδο με όνομα " + s.throwMethod
                    + " που δεν επιστρέφει κανένα αποτέλεσμα. Η μέθοδος " + s.throwMethod
                    + " δέχεται ένα όρισμα με τύπο αριθμό κινητής υποδιαστολής μονής ακρίβειας (float). "
                    + "Εάν η τιμή του ορίσματος είναι μικρότερη από " + s.threshold
                    + " η μέθοδος παράγει την εξαίρεση " + s.ex1Class
                    + ", διαφορετικά παράγει την εξαίρεση " + s.ex2Class + ". "
                    + "Οι κλάσεις που αντιπροσωπεύουν τις εξαιρέσεις " + s.ex1Class + " και " + s.ex2Class
                    + " θα πρέπει να οριστούν σε ξεχωριστά αρχεία και απλά να επεκτείνουν την κλάση Exception της Java.\n\n"
                    + "Η κλάση " + s.mainClass + " περιέχει επίσης τη δημόσια στατική μέθοδο " + s.catchMethod
                    + " η οποία δεν δέχεται κανένα όρισμα και επιστρέφει ακέραιο (int). "
                    + "Η μέθοδος " + s.catchMethod + " καλεί τη μέθοδο " + s.throwMethod
                    + " με παράμετρο την τιμή " + testArgText
                    + " και επιστρέφει την τιμή " + s.returnOnEx1
                    + " όταν η μέθοδος " + s.throwMethod + " παράγει την εξαίρεση " + s.ex1Class
                    + " και την τιμή " + s.returnOnEx2
                    + " όταν παράγει την εξαίρεση " + s.ex2Class + ".\n\n"
                    + "Αναμενόμενα αρχεία στον φάκελο λύσεων: "
                    + s.mainFile() + ", " + s.ex1File() + ", " + s.ex2File();
        }
        return getTitle(false) + "\n\n"
                + "Task 1\n"
                + "Write a public class named " + s.mainClass + " containing a public static void method named "
                + s.throwMethod + "(float value). If value < " + s.threshold
                + ", it must throw checked exception " + s.ex1Class
                + "; otherwise it must throw " + s.ex2Class + ". "
                + "Define " + s.ex1Class + " and " + s.ex2Class
                + " in separate files extending java.lang.Exception.\n\n"
                + "Class " + s.mainClass + " must also declare a public static int method " + s.catchMethod
                + "() taking no arguments. It calls " + s.throwMethod + "(" + testArgText
                + ") and returns " + s.returnOnEx1 + " when " + s.ex1Class
                + " is thrown, or " + s.returnOnEx2 + " when " + s.ex2Class + " is thrown.\n\n"
                + "Expected files in source folder: "
                + s.mainFile() + ", " + s.ex1File() + ", " + s.ex2File();
    }

    @Override
    public ExerciseResult evaluate(long studentId, Path sourceFolder, GradingPolicy policy) {
        Spec s = specFor(studentId);
        ExerciseResult exerciseResult = new ExerciseResult(getNumber(), getTitle(false), getTitle(true));
        TaskResult task = new TaskResult(
                1,
                "Task 1 (" + s.mainClass + ", " + s.ex1Class + ", " + s.ex2Class + ")",
                "Task 1 (" + s.mainClass + ", " + s.ex1Class + ", " + s.ex2Class + ")");
        exerciseResult.taskResults.add(task);

        Map<String, String> sources = readAvailableSources(sourceFolder, s.files(), task);
        if (sources.isEmpty()) {
            task.strictScore = 0;
            task.fairScore = 0;
            task.qualityScore = 0;
            task.addMessage(
                    "No required source files found in folder.",
                    "Δεν βρέθηκε κανένα από τα απαιτούμενα αρχεία στον φάκελο.");
            return exerciseResult;
        }

        // Measure code quality on the untouched original student files
        CodeQualityChecker.QualityOutcome quality = CodeQualityChecker.analyze(sources, policy);
        task.qualityScore = quality.score;
        task.qualityNotesEn.addAll(quality.notesEn);
        task.qualityNotesEl.addAll(quality.notesEl);

        int compileWeight = policy.getInt("rubric.compile.points", 10);
        int structureWeight = policy.getInt("rubric.structure.points", 20);
        int testsWeight = policy.getInt("rubric.tests.points", 70);
        int maxPenaltyCap = policy.getInt("penalty.max_total_percent", 65);
        int maxLogicFixes = policy.getInt("repair.max_logic_fixes", 1);

        CompilerService.CompileOutcome initialCompile;
        try {
            initialCompile = CompilerService.compileSources(sources);
        } catch (IOException | IllegalStateException e) {
            task.addMessage(
                    "Compiler error: " + e.getMessage(),
                    "Σφάλμα μεταγλωττιστή: " + e.getMessage());
            return exerciseResult;
        }

        if (initialCompile.success) {
            try {
                EvalOutcome eval = runEvaluation(initialCompile.buildDir, s, policy, structureWeight, testsWeight);
                copyNotes(eval, task);

                boolean fullPass = eval.allStructurePassed && eval.allTestsPassed;
                task.strictCorrect = fullPass;
                task.strictScore = fullPass ? 100 : 0;

                int rawFair = compileWeight + eval.structurePoints + eval.testPoints;
                task.fairScore = Math.min(100, rawFair);

                if (!eval.allTestsPassed && maxLogicFixes > 0) {
                    LogicRepairOutcome repaired = tryLogicRepairs(sources, s, policy, structureWeight, testsWeight,
                            eval);
                    if (repaired != null) {
                        int penalty = Math.min(maxPenaltyCap, repaired.penalty.percentPenalty);
                        int repairedScore = Math.max(
                                0,
                                (compileWeight + repaired.eval.structurePoints + repaired.eval.testPoints) - penalty);
                        if (repairedScore > task.fairScore) {
                            task.appliedPenalties.add(repaired.penalty);
                            task.addMessage(
                                    "Logic repair succeeded: " + repaired.penalty.descriptionEn
                                            + " (-" + penalty + "%).",
                                    "Επιτυχής λογική διόρθωση: " + repaired.penalty.descriptionEl
                                            + " (-" + penalty + "%).");
                            task.fairScore = repairedScore;
                        } else {
                            task.addMessage(
                                    "Note: Proportional test credit (" + task.fairScore
                                            + "%) exceeds single-fix penalty score (" + repairedScore + "%).",
                                    "Σημείωση: Ο αναλογικός βαθμός (" + task.fairScore
                                            + "%) είναι υψηλότερος από τον βαθμό με ποινή διόρθωσης (" + repairedScore
                                            + "%).");
                        }
                    }
                }
            } finally {
                CompilerService.cleanupBuildDir(initialCompile.buildDir);
            }
            return exerciseResult;
        }

        // Compilation failed: strict mode gives 0
        task.strictCorrect = false;
        task.strictScore = 0;
        task.addMessage(
                "Compilation failed:\n" + initialCompile.formatErrors().trim(),
                "Αποτυχία μεταγλώττισης:\n" + initialCompile.formatErrors().trim());

        SyntaxRepairer.RepairOutcome syntaxRepair;
        try {
            syntaxRepair = SyntaxRepairer.attemptRepair(sources, initialCompile.errors, policy);
        } catch (IOException e) {
            task.addMessage(
                    "Syntax repair could not run: " + e.getMessage(),
                    "Αδυναμία εκτέλεσης συντακτικής διόρθωσης: " + e.getMessage());
            task.fairScore = evaluateStaticFallback(sources, s, structureWeight, task);
            return exerciseResult;
        }

        if (!syntaxRepair.compiled) {
            task.addMessage(
                    "Automatic syntax repair could not produce compilable code; applying partial structural credit.",
                    "Η αυτόματη συντακτική διόρθωση δεν πέτυχε μεταγλώττιση· δίνεται μερικός βαθμός δομής.");
            task.fairScore = evaluateStaticFallback(sources, s, structureWeight, task);
            return exerciseResult;
        }

        try {
            int syntaxPenaltySum = 0;
            for (AppliedPenalty p : syntaxRepair.penalties) {
                task.appliedPenalties.add(p);
                syntaxPenaltySum += p.percentPenalty;
            }
            task.addMessage(
                    "Temporary syntax repair enabled compilation (" + syntaxRepair.penalties.size() + " fix(es)).",
                    "Η προσωρινή συντακτική διόρθωση επέτρεψε μεταγλώττιση (" + syntaxRepair.penalties.size()
                            + " διόρθωση/εις).");

            EvalOutcome eval = runEvaluation(syntaxRepair.buildDir, s, policy, structureWeight, testsWeight);
            copyNotes(eval, task);

            int baseEarned = compileWeight + eval.structurePoints + eval.testPoints;
            int totalPenalty = Math.min(maxPenaltyCap, syntaxPenaltySum);
            task.fairScore = Math.max(0, baseEarned - totalPenalty);

            if (!eval.allTestsPassed && maxLogicFixes > 0) {
                LogicRepairOutcome logicRep = tryLogicRepairs(
                        syntaxRepair.repairedSources, s, policy, structureWeight, testsWeight, eval);
                if (logicRep != null) {
                    int combinedPenalty = Math.min(maxPenaltyCap, syntaxPenaltySum + logicRep.penalty.percentPenalty);
                    int logicScore = Math.max(
                            0,
                            (compileWeight + logicRep.eval.structurePoints + logicRep.eval.testPoints)
                                    - combinedPenalty);
                    if (logicScore > task.fairScore) {
                        task.appliedPenalties.add(logicRep.penalty);
                        task.addMessage(
                                "Additional logic repair succeeded: " + logicRep.penalty.descriptionEn + ".",
                                "Επιπλέον λογική διόρθωση πέτυχε: " + logicRep.penalty.descriptionEl + ".");
                        task.fairScore = logicScore;
                    }
                }
            }
        } finally {
            CompilerService.cleanupBuildDir(syntaxRepair.buildDir);
        }

        return exerciseResult;
    }

    private EvalOutcome runEvaluation(
            Path buildDir,
            Spec s,
            GradingPolicy policy,
            int structureWeight,
            int testsWeight) {

        EvalOutcome out = new EvalOutcome();
        int timeout = policy.getInt("timeout.seconds", 2);
        int structChecksPassed = 0;
        int structChecksCount = 4;

        try (URLClassLoader loader = CompilerService.createIsolatedLoader(buildDir)) {
            Class<?> mainClass = loadQuietly(loader, s.mainClass);
            Class<?> ex1Class = loadQuietly(loader, s.ex1Class);
            Class<?> ex2Class = loadQuietly(loader, s.ex2Class);

            if (mainClass != null && Modifier.isPublic(mainClass.getModifiers())) {
                structChecksPassed++;
                out.notesEn.add("[PASS] Public class " + s.mainClass);
                out.notesEl.add("[OK] Δημόσια κλάση " + s.mainClass);
            } else {
                out.notesEn.add("[FAIL] Public class " + s.mainClass + " missing or not public");
                out.notesEl.add("[ΛΑΘΟΣ] Η δημόσια κλάση " + s.mainClass + " λείπει ή δεν είναι public");
            }

            boolean ex1Valid = ex1Class != null
                    && Exception.class.isAssignableFrom(ex1Class)
                    && !RuntimeException.class.isAssignableFrom(ex1Class);
            boolean ex2Valid = ex2Class != null
                    && Exception.class.isAssignableFrom(ex2Class)
                    && !RuntimeException.class.isAssignableFrom(ex2Class);
            if (ex1Valid && ex2Valid) {
                structChecksPassed++;
                out.notesEn.add("[PASS] Checked exceptions " + s.ex1Class + " and " + s.ex2Class + " extend Exception");
                out.notesEl
                        .add("[OK] Οι εξαιρέσεις " + s.ex1Class + " και " + s.ex2Class + " επεκτείνουν την Exception");
            } else {
                out.notesEn.add("[FAIL] " + s.ex1Class + " and/or " + s.ex2Class + " must extend Exception (checked)");
                out.notesEl
                        .add("[ΛΑΘΟΣ] Οι " + s.ex1Class + " / " + s.ex2Class + " πρέπει να επεκτείνουν την Exception");
            }

            Method throwMethod = null;
            if (mainClass != null) {
                try {
                    Method m = mainClass.getDeclaredMethod(s.throwMethod, float.class);
                    if (Modifier.isPublic(m.getModifiers())
                            && Modifier.isStatic(m.getModifiers())
                            && m.getReturnType() == void.class) {
                        throwMethod = m;
                        structChecksPassed++;
                        out.notesEn.add("[PASS] public static void " + s.throwMethod + "(float)");
                        out.notesEl.add("[OK] public static void " + s.throwMethod + "(float)");
                    } else {
                        out.notesEn.add("[FAIL] " + s.throwMethod + "(float) must be public static void");
                        out.notesEl.add("[ΛΑΘΟΣ] Η " + s.throwMethod + "(float) πρέπει να είναι public static void");
                    }
                } catch (NoSuchMethodException e) {
                    out.notesEn.add("[FAIL] Method " + s.throwMethod + "(float) not found");
                    out.notesEl.add("[ΛΑΘΟΣ] Δεν βρέθηκε η μέθοδος " + s.throwMethod + "(float)");
                }
            }

            Method catchMethod = null;
            if (mainClass != null) {
                try {
                    Method m = mainClass.getDeclaredMethod(s.catchMethod);
                    if (Modifier.isPublic(m.getModifiers())
                            && Modifier.isStatic(m.getModifiers())
                            && m.getReturnType() == int.class) {
                        catchMethod = m;
                        structChecksPassed++;
                        out.notesEn.add("[PASS] public static int " + s.catchMethod + "()");
                        out.notesEl.add("[OK] public static int " + s.catchMethod + "()");
                    } else {
                        out.notesEn.add("[FAIL] " + s.catchMethod + "() must be public static int");
                        out.notesEl.add("[ΛΑΘΟΣ] Η " + s.catchMethod + "() πρέπει να είναι public static int");
                    }
                } catch (NoSuchMethodException e) {
                    out.notesEn.add("[FAIL] Method " + s.catchMethod + "() not found");
                    out.notesEl.add("[ΛΑΘΟΣ] Δεν βρέθηκε η μέθοδος " + s.catchMethod + "()");
                }
            }

            out.structurePoints = (int) Math.round(structureWeight * (structChecksPassed / (double) structChecksCount));
            out.allStructurePassed = (structChecksPassed == structChecksCount);

            // Unit tests for beparse(float)
            float[] testValues = {
                    s.threshold - 50.5F,
                    s.threshold - 0.5F,
                    (float) s.threshold,
                    s.threshold + 0.5F,
                    s.threshold + 50.5F
            };
            out.beparseTotal = testValues.length;

            if (throwMethod != null && ex1Valid && ex2Valid) {
                final Method target = throwMethod;
                for (float v : testValues) {
                    Class<?> expectedEx = (v < s.threshold) ? ex1Class : ex2Class;
                    String expectedName = (v < s.threshold) ? s.ex1Class : s.ex2Class;

                    TestRunner.InvocationOutcome<Void> inv = TestRunner.runWithTimeout(
                            () -> {
                                target.invoke(null, v);
                                return null;
                            },
                            timeout,
                            s.mainClass);

                    if (inv.timedOut) {
                        out.notesEn.add("[TIMEOUT] " + s.throwMethod + "(" + v + "F) exceeded " + timeout + "s");
                        out.notesEl.add("[TIMEOUT] Η " + s.throwMethod + "(" + v + "F) ξεπέρασε τα " + timeout + "s");
                        break;
                    } else if (inv.completedNormally) {
                        out.notesEn.add("[FAIL] " + s.throwMethod + "(" + v + "F): expected " + expectedName
                                + ", nothing thrown");
                        out.notesEl.add("[ΛΑΘΟΣ] " + s.throwMethod + "(" + v + "F): αναμενόταν " + expectedName
                                + ", δεν έγινε throw");
                    } else if (expectedEx.isInstance(inv.thrown)) {
                        out.beparsePassed++;
                        out.notesEn.add("[PASS] " + s.throwMethod + "(" + v + "F) -> threw " + expectedName);
                        out.notesEl.add("[OK] " + s.throwMethod + "(" + v + "F) -> παρήγαγε " + expectedName);
                    } else {
                        String lineInfo = (inv.errorLine > 0) ? " (line " + inv.errorLine + ")" : "";
                        String got = (inv.thrown != null) ? inv.thrown.getClass().getSimpleName() : "unknown";
                        out.notesEn.add("[FAIL] " + s.throwMethod + "(" + v + "F): expected " + expectedName
                                + ", got " + got + lineInfo);
                        out.notesEl.add("[ΛΑΘΟΣ] " + s.throwMethod + "(" + v + "F): αναμενόταν " + expectedName
                                + ", προέκυψε " + got + lineInfo);
                    }
                }
            }

            // Unit test for kaolinize()
            if (catchMethod != null) {
                final Method target = catchMethod;
                int expectedRet = s.expectedCatchReturn();
                TestRunner.InvocationOutcome<Object> inv = TestRunner.runWithTimeout(
                        () -> target.invoke(null),
                        timeout,
                        s.mainClass);
                if (inv.timedOut) {
                    out.notesEn.add("[TIMEOUT] " + s.catchMethod + "() exceeded " + timeout + "s");
                    out.notesEl.add("[TIMEOUT] Η " + s.catchMethod + "() ξεπέρασε τα " + timeout + "s");
                } else if (inv.completedNormally && inv.value instanceof Integer) {
                    int actual = (Integer) inv.value;
                    out.kaolinizeActual = actual;
                    if (actual == expectedRet) {
                        out.kaolinizePassed = true;
                        out.notesEn.add("[PASS] " + s.catchMethod + "() -> " + actual);
                        out.notesEl.add("[OK] " + s.catchMethod + "() -> " + actual);
                    } else {
                        out.notesEn.add("[FAIL] " + s.catchMethod + "(): expected " + expectedRet + ", got " + actual);
                        out.notesEl.add(
                                "[ΛΑΘΟΣ] " + s.catchMethod + "(): αναμενόταν " + expectedRet + ", επέστρεψε " + actual);
                    }
                } else {
                    String lineInfo = (inv.errorLine > 0) ? " (line " + inv.errorLine + ")" : "";
                    String errName = (inv.thrown != null) ? inv.thrown.toString() : "invalid result";
                    out.notesEn.add("[CRASH] " + s.catchMethod + "(): " + errName + lineInfo);
                    out.notesEl.add("[ΣΦΑΛΜΑ] " + s.catchMethod + "(): " + errName + lineInfo);
                }
            }

            double fraction = 0.70 * (out.beparsePassed / (double) Math.max(1, out.beparseTotal))
                    + (out.kaolinizePassed ? 0.30 : 0.0);
            out.testPoints = (int) Math.round(testsWeight * fraction);
            out.allTestsPassed = (out.beparsePassed == out.beparseTotal) && out.kaolinizePassed;
        } catch (Exception e) {
            out.notesEn.add("[ERROR] Evaluation failed: " + e.getMessage());
            out.notesEl.add("[ΣΦΑΛΜΑ] Αποτυχία αξιολόγησης: " + e.getMessage());
        }

        return out;
    }

    private static final class LogicRepairOutcome {
        final EvalOutcome eval;
        final AppliedPenalty penalty;

        LogicRepairOutcome(EvalOutcome eval, AppliedPenalty penalty) {
            this.eval = eval;
            this.penalty = penalty;
        }
    }

    private LogicRepairOutcome tryLogicRepairs(
            Map<String, String> baseSources,
            Spec s,
            GradingPolicy policy,
            int structureWeight,
            int testsWeight,
            EvalOutcome originalEval) {

        String mainCode = baseSources.get(s.mainFile());
        if (mainCode == null) {
            return null;
        }

        // Candidate 1: "<=", ">=", or ">" used instead of "<" in threshold comparison
        Pattern[] cmpPatterns = {
                Pattern.compile("<=\\s*" + s.threshold + "\\b"),
                Pattern.compile(">=\\s*" + s.threshold + "\\b"),
                Pattern.compile(">\\s*" + s.threshold + "\\b")
        };
        for (Pattern p : cmpPatterns) {
            Matcher m = p.matcher(mainCode);
            if (m.find()) {
                String patched = m.replaceFirst("< " + s.threshold);
                String key = "penalty.logic.comparison_operator";
                AppliedPenalty penalty = new AppliedPenalty(
                        key,
                        "Wrong comparison operator before " + s.threshold + " (fixed to '<')",
                        "Λάθος τελεστής σύγκρισης πριν το " + s.threshold + " (διορθώθηκε σε '<')",
                        policy.getInt(key, 25),
                        s.mainFile(),
                        -1);
                LogicRepairOutcome result = testCandidate(baseSources, s.mainFile(), patched, s, policy,
                        structureWeight, testsWeight, penalty);
                if (result != null) {
                    return result;
                }
            }
        }

        // Candidate 2: Swapped return values in kaolinize() while beparse() passes all
        // tests
        if (originalEval.beparsePassed == originalEval.beparseTotal
                && !originalEval.kaolinizePassed
                && originalEval.kaolinizeActual != null) {
            int other = (s.expectedCatchReturn() == s.returnOnEx1) ? s.returnOnEx2 : s.returnOnEx1;
            if (originalEval.kaolinizeActual == other) {
                String placeholder = "__FG_SWAP__";
                String patched = mainCode
                        .replaceAll("\\b" + s.returnOnEx1 + "\\b", placeholder)
                        .replaceAll("\\b" + s.returnOnEx2 + "\\b", String.valueOf(s.returnOnEx1))
                        .replace(placeholder, String.valueOf(s.returnOnEx2));
                if (!patched.equals(mainCode)) {
                    String key = "penalty.logic.wrong_return_constant";
                    AppliedPenalty penalty = new AppliedPenalty(
                            key,
                            "Swapped return constants (" + s.returnOnEx1 + " / " + s.returnOnEx2 + ") in "
                                    + s.catchMethod + "()",
                            "Αντεστραμμένες τιμές επιστροφής (" + s.returnOnEx1 + " / " + s.returnOnEx2 + ") στη "
                                    + s.catchMethod + "()",
                            policy.getInt(key, 20),
                            s.mainFile(),
                            -1);
                    LogicRepairOutcome result = testCandidate(baseSources, s.mainFile(), patched, s, policy,
                            structureWeight, testsWeight, penalty);
                    if (result != null) {
                        return result;
                    }
                }
            }
        }

        return null;
    }

    private LogicRepairOutcome testCandidate(
            Map<String, String> baseSources,
            String fileToReplace,
            String patchedCode,
            Spec s,
            GradingPolicy policy,
            int structureWeight,
            int testsWeight,
            AppliedPenalty penalty) {

        Map<String, String> candidate = new LinkedHashMap<>(baseSources);
        candidate.put(fileToReplace, patchedCode);

        try {
            CompilerService.CompileOutcome compiled = CompilerService.compileSources(candidate);
            if (!compiled.success) {
                return null;
            }
            try {
                EvalOutcome eval = runEvaluation(compiled.buildDir, s, policy, structureWeight, testsWeight);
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

    private int evaluateStaticFallback(
            Map<String, String> sources,
            Spec s,
            int structureWeight,
            TaskResult task) {

        String mainClean = CodeQualityChecker.stripCommentsAndStrings(sources.getOrDefault(s.mainFile(), ""));
        String ex1Clean = CodeQualityChecker.stripCommentsAndStrings(sources.getOrDefault(s.ex1File(), ""));
        String ex2Clean = CodeQualityChecker.stripCommentsAndStrings(sources.getOrDefault(s.ex2File(), ""));

        int hits = 0;
        int total = 5;

        if (Pattern.compile("\\bclass\\s+" + s.mainClass + "\\b").matcher(mainClean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found class " + s.mainClass, "[ΜΕΡΙΚΟ] Βρέθηκε η κλάση " + s.mainClass);
        }
        if (Pattern.compile("\\bclass\\s+" + s.ex1Class + "\\s+extends\\s+Exception\\b").matcher(ex1Clean).find()
                && Pattern.compile("\\bclass\\s+" + s.ex2Class + "\\s+extends\\s+Exception\\b").matcher(ex2Clean)
                        .find()) {
            hits++;
            task.addMessage("[PARTIAL] Found custom exception classes", "[ΜΕΡΙΚΟ] Βρέθηκαν οι κλάσεις εξαιρέσεων");
        }
        if (Pattern.compile("\\bvoid\\s+" + s.throwMethod + "\\s*\\(\\s*float\\b").matcher(mainClean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found method " + s.throwMethod + "(float)",
                    "[ΜΕΡΙΚΟ] Βρέθηκε η μέθοδος " + s.throwMethod + "(float)");
        }
        if (Pattern.compile("\\bint\\s+" + s.catchMethod + "\\s*\\(\\s*\\)").matcher(mainClean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found method " + s.catchMethod + "()",
                    "[ΜΕΡΙΚΟ] Βρέθηκε η μέθοδος " + s.catchMethod + "()");
        }
        if (Pattern.compile("\\btry\\b").matcher(mainClean).find()
                && Pattern.compile("\\bcatch\\b").matcher(mainClean).find()
                && Pattern.compile("\\bthrow\\b").matcher(mainClean).find()) {
            hits++;
            task.addMessage("[PARTIAL] Found throw / try / catch keywords", "[ΜΕΡΙΚΟ] Βρέθηκαν τα throw / try / catch");
        }

        return (int) Math.round(structureWeight * (hits / (double) total));
    }

    private static Map<String, String> readAvailableSources(
            Path folder, List<String> fileNames, TaskResult task) {
        Map<String, String> sources = new LinkedHashMap<>();
        if (folder == null || !Files.isDirectory(folder)) {
            return sources;
        }
        for (String name : fileNames) {
            Path file = folder.resolve(name);
            if (!Files.exists(file)) {
                task.addMessage(
                        "[MISSING] File not found: " + name,
                        "[ΛΕΙΠΕΙ] Δεν βρέθηκε το αρχείο: " + name);
                continue;
            }
            try {
                String content = Files.readString(file, StandardCharsets.UTF_8);
                if (!content.isBlank()) {
                    sources.put(name, content);
                } else {
                    task.addMessage(
                            "[EMPTY] File is empty: " + name,
                            "[ΚΕΝΟ] Το αρχείο είναι κενό: " + name);
                }
            } catch (IOException e) {
                task.addMessage(
                        "[ERROR] Could not read " + name + ": " + e.getMessage(),
                        "[ΣΦΑΛΜΑ] Αδυναμία ανάγνωσης " + name + ": " + e.getMessage());
            }
        }
        return sources;
    }

    private static Class<?> loadQuietly(ClassLoader loader, String className) {
        try {
            return loader.loadClass(className);
        } catch (ClassNotFoundException e) {
            return null;
        }
    }

    private static void copyNotes(EvalOutcome eval, TaskResult task) {
        task.messagesEn.addAll(eval.notesEn);
        task.messagesEl.addAll(eval.notesEl);
    }

    @Override
    public List<MultipleChoiceQuestion> getMultipleChoiceQuestions() {
        return List.of(
                new MultipleChoiceQuestion(
                        "When a custom exception class extends Exception (and not RuntimeException), what kind of exception is it?",
                        "Όταν μια δική μας κλάση εξαίρεσης επεκτείνει την Exception (και όχι τη RuntimeException), τι είδους εξαίρεση είναι;",
                        new String[] {
                                "An unchecked exception that never needs handling",
                                "A checked exception that must be caught or declared with throws",
                                "A syntax error caught only at runtime",
                                "A system Error that cannot be caught"
                        },
                        new String[] {
                                "Unchecked εξαίρεση που δεν χρειάζεται ποτέ χειρισμό",
                                "Checked εξαίρεση που πρέπει να πιάνεται ή να δηλώνεται με throws",
                                "Συντακτικό σφάλμα που εμφανίζεται μόνο κατά την εκτέλεση",
                                "Σφάλμα συστήματος (Error) που δεν πιάνεται"
                        },
                        1,
                        "Subclasses of Exception (other than RuntimeException) are checked exceptions enforced by the compiler.",
                        "Οι υποκλάσεις της Exception (εκτός RuntimeException) είναι checked και ελέγχονται από τον compiler."),
                new MultipleChoiceQuestion(
                        "Why does a decimal literal like 99.12 fail when passed directly to a method expecting float?",
                        "Γιατί ένας δεκαδικός όπως το 99.12 αποτυγχάνει όταν περαστεί απευθείας σε μέθοδο που δέχεται float;",
                        new String[] {
                                "Java does not support decimal numbers",
                                "Java treats decimal literals as double by default, requiring an f/F suffix for float",
                                "Float variables can only hold negative numbers",
                                "It requires importing java.lang.Float first"
                        },
                        new String[] {
                                "Η Java δεν υποστηρίζει δεκαδικούς αριθμούς",
                                "Η Java θεωρεί τους δεκαδικούς ως double από προεπιλογή και ζητά κατάληξη f/F για float",
                                "Οι μεταβλητές float δέχονται μόνο αρνητικούς αριθμούς",
                                "Χρειάζεται πρώτα import java.lang.Float"
                        },
                        1,
                        "Assigning double to float is a possible lossy conversion unless marked with f/F or explicitly cast.",
                        "Η μετατροπή double σε float χάνει ακρίβεια, οπότε απαιτείται κατάληξη f/F ή ρητό cast."),
                new MultipleChoiceQuestion(
                        "Which keyword inside a method body actually raises an exception object?",
                        "Ποια λέξη-κλειδί μέσα στο σώμα μιας μεθόδου παράγει/εκτοξεύει ένα αντικείμενο εξαίρεσης;",
                        new String[] { "throws", "catch", "throw", "finally" },
                        new String[] { "throws", "catch", "throw", "finally" },
                        2,
                        "throw raises an exception instance; throws only declares exceptions in the method signature.",
                        "Το throw εκτοξεύει την εξαίρεση· το throws απλώς τη δηλώνει στην επικεφαλίδα της μεθόδου."));
    }
}
