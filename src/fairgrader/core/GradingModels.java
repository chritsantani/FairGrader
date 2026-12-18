package fairgrader.core;

import java.util.ArrayList;
import java.util.List;

/**
 * Shared data models representing applied penalties, per-task grading reports,
 * overall exercise results, and multiple-choice questions.
 */
public final class GradingModels {

    private GradingModels() {
    }

    /**
     * Records a single penalty rule triggered during syntax or logic repair.
     */
    public static final class AppliedPenalty {
        public final String ruleKey;
        public final String descriptionEn;
        public final String descriptionEl;
        public final int percentPenalty;
        public final String fileName;
        public final int lineNumber;

        /**
         * Creates an applied penalty record.
         *
         * @param ruleKey        property key from grading_rules.properties
         * @param descriptionEn  short English explanation of the fix
         * @param descriptionEl  short Greek explanation of the fix
         * @param percentPenalty percentage deducted from the task score
         * @param fileName       source file where the issue occurred
         * @param lineNumber     1-based line number, or -1 if file-level
         */
        public AppliedPenalty(
                String ruleKey,
                String descriptionEn,
                String descriptionEl,
                int percentPenalty,
                String fileName,
                int lineNumber) {
            this.ruleKey = ruleKey;
            this.descriptionEn = descriptionEn;
            this.descriptionEl = descriptionEl;
            this.percentPenalty = percentPenalty;
            this.fileName = fileName;
            this.lineNumber = lineNumber;
        }
    }

    /**
     * Holds the strict score, fair score, code quality score, diagnostic logs,
     * and applied penalties for a single task inside an exercise.
     */
    public static final class TaskResult {
        public final int taskNumber;
        public final String titleEn;
        public final String titleEl;
        public boolean strictCorrect;
        public int strictScore;
        public int fairScore;
        public int qualityScore = 100;
        public final List<String> messagesEn = new ArrayList<>();
        public final List<String> messagesEl = new ArrayList<>();
        public final List<AppliedPenalty> appliedPenalties = new ArrayList<>();
        public final List<String> qualityNotesEn = new ArrayList<>();
        public final List<String> qualityNotesEl = new ArrayList<>();

        public TaskResult(int taskNumber, String titleEn, String titleEl) {
            this.taskNumber = taskNumber;
            this.titleEn = titleEn;
            this.titleEl = titleEl;
        }

        public void addMessage(String en, String el) {
            messagesEn.add(en);
            messagesEl.add(el);
        }

        public void addQualityNote(String en, String el) {
            qualityNotesEn.add(en);
            qualityNotesEl.add(el);
        }
    }

    /**
     * Aggregates results across all tasks in an exercise.
     */
    public static final class ExerciseResult {
        public final int exerciseNumber;
        public final String titleEn;
        public final String titleEl;
        public final List<TaskResult> taskResults = new ArrayList<>();

        public ExerciseResult(int exerciseNumber, String titleEn, String titleEl) {
            this.exerciseNumber = exerciseNumber;
            this.titleEn = titleEn;
            this.titleEl = titleEl;
        }

        public int strictPercent() {
            if (taskResults.isEmpty()) {
                return 0;
            }
            int sum = 0;
            for (TaskResult r : taskResults) {
                sum += r.strictScore;
            }
            return (int) Math.round(sum / (double) taskResults.size());
        }

        public int fairPercent() {
            if (taskResults.isEmpty()) {
                return 0;
            }
            int sum = 0;
            for (TaskResult r : taskResults) {
                sum += r.fairScore;
            }
            return (int) Math.round(sum / (double) taskResults.size());
        }

        public int averageQuality() {
            if (taskResults.isEmpty()) {
                return 100;
            }
            int sum = 0;
            for (TaskResult r : taskResults) {
                sum += r.qualityScore;
            }
            return (int) Math.round(sum / (double) taskResults.size());
        }

        public double strictGradeOutOf10() {
            return strictPercent() / 10.0;
        }

        public double fairGradeOutOf10() {
            return fairPercent() / 10.0;
        }
    }

    /**
     * Represents a conceptual multiple-choice question shown during final check.
     */
    public static final class MultipleChoiceQuestion {
        public final String promptEn;
        public final String promptEl;
        public final String[] optionsEn;
        public final String[] optionsEl;
        public final int correctIndex;
        public final String explanationEn;
        public final String explanationEl;

        public MultipleChoiceQuestion(
                String promptEn,
                String promptEl,
                String[] optionsEn,
                String[] optionsEl,
                int correctIndex,
                String explanationEn,
                String explanationEl) {
            this.promptEn = promptEn;
            this.promptEl = promptEl;
            this.optionsEn = optionsEn;
            this.optionsEl = optionsEl;
            this.correctIndex = correctIndex;
            this.explanationEn = explanationEn;
            this.explanationEl = explanationEl;
        }
    }
}
