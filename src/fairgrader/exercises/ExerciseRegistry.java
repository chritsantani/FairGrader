package fairgrader.exercises;

import java.util.List;

/**
 * Central registry listing all exercises exposed in the FairGrader UI.
 * New exercise implementations can be appended here without modifying the UI.
 */
public final class ExerciseRegistry {

    private static final List<Exercise> EXERCISES = List.of(
            new Exercise6Exceptions(),
            new Exercise7StringsCollections());

    private ExerciseRegistry() {
    }

    /**
     * Returns an immutable list of all registered exercises.
     */
    public static List<Exercise> getAll() {
        return EXERCISES;
    }
}
