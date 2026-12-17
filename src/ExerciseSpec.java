import java.util.Random;

/**
 * Defines the parameters of an inheritance and array-processing exercise.
 * Supports both deterministic generation from a student ID (using a fixed
 * Random seed) and a default demo configuration.
 */
public class ExerciseSpec {
    private static final String[] CLASS_WORDS = {
            "Alpha", "Beacon", "Cipher", "Delta", "Ember",
            "Falcon", "Granite", "Harbor", "Ion", "Junction"
    };
    private static final String[] METHOD_WORDS = {
            "compute", "tally", "scan", "countValues",
            "process", "filterCount", "measure", "checkArray"
    };
    private static final String[] FIELD_WORDS = {
            "threshold", "limit", "baseValue", "pivot", "offset", "marker"
    };

    public final String baseClassName;
    public final String subClassName;
    public final String fieldName;
    public final int fieldInitialValue;
    public final String methodName;
    public final int divisor;

    /**
     * Creates a new exercise specification with explicit parameters.
     *
     * @param baseClassName     name of the superclass
     * @param subClassName      name of the subclass extending the superclass
     * @param fieldName         name of the public int field in the superclass
     * @param fieldInitialValue required initial value of the superclass field
     * @param methodName        name of the method implemented and overridden
     * @param divisor           divisor used by the subclass to count multiples
     */
    public ExerciseSpec(
            String baseClassName,
            String subClassName,
            String fieldName,
            int fieldInitialValue,
            String methodName,
            int divisor) {
        this.baseClassName = baseClassName;
        this.subClassName = subClassName;
        this.fieldName = fieldName;
        this.fieldInitialValue = fieldInitialValue;
        this.methodName = methodName;
        this.divisor = divisor;
    }

    /**
     * Returns the default demo exercise specification.
     *
     * @return an ExerciseSpec matching the sample Mucket/Rheotaxis classes
     */
    public static ExerciseSpec demo() {
        return new ExerciseSpec("Mucket", "Rheotaxis", "matapan", 18, "mincingly", 6);
    }

    /**
     * Generates a deterministic exercise from a numeric student ID.
     * Passing the ID as the Random seed ensures the same student always
     * receives identical names and numeric values.
     *
     * @param studentId numeric student identifier used as the seed
     * @return a reproducible ExerciseSpec for the given ID
     */
    public static ExerciseSpec generate(long studentId) {
        Random random = new Random(studentId);

        int baseIndex = random.nextInt(CLASS_WORDS.length);
        int subIndex = random.nextInt(CLASS_WORDS.length);
        while (subIndex == baseIndex) {
            subIndex = random.nextInt(CLASS_WORDS.length);
        }

        String baseClass = CLASS_WORDS[baseIndex];
        String subClass = CLASS_WORDS[subIndex];
        String field = FIELD_WORDS[random.nextInt(FIELD_WORDS.length)];
        int fieldValue = 10 + random.nextInt(21); // Range: 10 to 30
        String method = METHOD_WORDS[random.nextInt(METHOD_WORDS.length)];
        int divisor = 2 + random.nextInt(8); // Range: 2 to 9

        return new ExerciseSpec(baseClass, subClass, field, fieldValue, method, divisor);
    }

    /**
     * Formats a readable exercise statement for a given student ID.
     *
     * @param studentId numeric student identifier shown in the header
     * @return formatted exercise prompt text
     */
    public String formatPrompt(long studentId) {
        return String.format(
                "=== Generated Exercise for Student ID: %d ===%n" +
                        "1. Create public class '%s' (%s.java):%n" +
                        "   - Public int field '%s' initialized to %d.%n" +
                        "   - Public method 'int %s(int[] a)' returning the sum of elements smaller than '%s'.%n" +
                        "2. Create public subclass '%s' (%s.java) extending '%s':%n" +
                        "   - Override 'public int %s(int[] a)' to return the count of elements divisible by %d.%n",
                studentId,
                baseClassName, baseClassName,
                fieldName, fieldInitialValue,
                methodName, fieldName,
                subClassName, subClassName, baseClassName,
                methodName, divisor);
    }
}
