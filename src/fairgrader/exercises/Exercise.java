package fairgrader.exercises;

import fairgrader.core.GradingModels.ExerciseResult;
import fairgrader.core.GradingModels.MultipleChoiceQuestion;
import fairgrader.core.GradingPolicy;

import java.nio.file.Path;
import java.util.List;

/**
 * Common contract implemented by every exercise supported by FairGrader.
 * Adding a new exercise later only requires implementing this interface
 * and registering it in ExerciseRegistry.
 */
public interface Exercise {

    /**
     * Returns the course exercise number (e.g., 6 or 7).
     */
    int getNumber();

    /**
     * Returns the full localized title of the exercise.
     *
     * @param greek true for Greek, false for English
     */
    String getTitle(boolean greek);

    /**
     * Returns a compact localized label suitable for dropdown menus.
     *
     * @param greek true for Greek, false for English
     */
    String getShortLabel(boolean greek);

    /**
     * Lists the exact .java filenames expected inside the student source folder
     * for the given student ID.
     *
     * @param studentId numeric student ID (0 loads the sample demo names)
     */
    List<String> getRequiredFileNames(long studentId);

    /**
     * Generates the localized exercise prompt text for the given student ID.
     *
     * @param studentId numeric student ID used as the deterministic seed
     * @param greek     true for Greek, false for English
     */
    String generatePrompt(long studentId, boolean greek);

    /**
     * Evaluates the student's files inside sourceFolder using the given policy,
     * computing strict score, fair score (with syntax/logic repair and structural
     * fallback), and code-quality percentage.
     *
     * @param studentId    numeric student ID identifying the generated variant
     * @param sourceFolder directory containing the student's .java files
     * @param policy       active grading policy and penalty configuration
     * @return aggregated ExerciseResult across all tasks
     */
    ExerciseResult evaluate(long studentId, Path sourceFolder, GradingPolicy policy);

    /**
     * Returns conceptual multiple-choice questions related to the exercise topic.
     */
    List<MultipleChoiceQuestion> getMultipleChoiceQuestions();
}
