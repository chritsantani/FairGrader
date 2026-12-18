package fairgrader.exercises;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Random;

/**
 * Provides deterministic pools of unique class, method, and parameter names
 * so each numeric student ID receives a distinct yet reproducible exercise
 * variant.
 */
final class NameGenerator {

    private static final String[] CLASS_NAMES = {
            "Alveria", "Borealis", "Caltha", "Delphina", "Eriocaul", "Faleron",
            "Galium", "Helicon", "Inula", "Juniper", "Kalmia", "Lantana",
            "Myrica", "Nerium", "Origanum", "Plantago", "Quercus", "Salvia",
            "Thymus", "Valerian", "Vanillon", "Spathilla", "Zinnia", "Verbena"
    };

    private static final String[] EXCEPTION_NAMES = {
            "Acoemetic", "Batrachian", "Caldera", "Dystonia", "Ecliptic", "Fulgorid",
            "Gracilis", "Hyaline", "Icteric", "Leachy", "Marasmal", "Nadiric",
            "Osculant", "Pellucid", "Quiescent", "Reticent", "Subdued", "Turbid"
    };

    private static final String[] METHOD_NAMES = {
            "beparse", "kaolinize", "creeshy", "sufiism", "macerate", "calcinate",
            "levigate", "triturate", "inspissate", "lixiviate", "elutriate", "desiccate",
            "decant", "percolate", "sublimate", "depurate", "vitrify", "defecate"
    };

    private static final String[] PARAM_NAMES = {
            "alpha", "beta", "gamma", "delta", "token", "phrase",
            "fragment", "needle", "haystack", "sample", "source", "target"
    };

    private NameGenerator() {
    }

    static List<String> pickClassNames(Random random, int count) {
        return pickUnique(CLASS_NAMES, random, count);
    }

    static List<String> pickExceptionNames(Random random, int count) {
        return pickUnique(EXCEPTION_NAMES, random, count);
    }

    static List<String> pickMethodNames(Random random, int count) {
        return pickUnique(METHOD_NAMES, random, count);
    }

    static List<String> pickParamNames(Random random, int count) {
        return pickUnique(PARAM_NAMES, random, count);
    }

    private static List<String> pickUnique(String[] pool, Random random, int count) {
        List<String> copy = new ArrayList<>(List.of(pool));
        Collections.shuffle(copy, random);
        return copy.subList(0, Math.min(count, copy.size()));
    }
}
