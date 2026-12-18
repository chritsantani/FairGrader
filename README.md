# FairGrader

A local Java Swing desktop prototype exploring transparent, configurable partial-credit grading for Java programming exercises (inspired by the `jarpeb` workflow).

## Key Features

- **Dual Grading Modes:** Compare strict (`jarpeb`-style) and fair (partial-credit) scores side by side, or switch between `STRICT`, `FAIR`, and `COMPARE_BOTH`.
- **External Rules File:** All rubric weights, repair caps, timeouts, penalties, and code-quality thresholds live in `config/grading_rules.properties` (see [`GRADING_POLICY.md`](GRADING_POLICY.md) in Greek).
- **Syntax Repair & Structural Fallback:** Uses `javax.tools.JavaCompiler` with `DiagnosticCollector` to apply bounded syntax fixes (`;`, `}`, `f` float suffix, `throws`, `=`→`==`) on a temporary copy, falling back to structural partial credit if code still fails to compile.
- **Controlled Logic Repair & Clear Diagnostics:** Unwraps `InvocationTargetException` with exact source line numbers, runs each test in a daemon thread with timeout protection, and attempts bounded single-fix logic repairs.
- **Code Quality Check:** Evaluates indentation, trailing whitespace, consecutive blank lines, and line length (ignoring comments).
- **Bilingual Swing UI:** Full Greek/English switching, font scaling (`A-`/`A+`), conceptual multiple-choice questions on final check, rules viewer, and `.txt` report export.
- **Strictly Local:** Does not transmit student code over the network or read `tako` session data.

## Included Exercises

- **Exercise 6:** Custom checked exceptions (`throw` / `try-catch`).
- **Exercise 7:** Strings and collections (`ArrayList`, `LinkedList`, `boolean[]`).

Use `Student ID = 0` for the reference sample prompts, or any positive integer ID to generate a deterministic variant via `Random(seed)`.

## Project Structure

```text
FairGrader/
├── .vscode/settings.json
├── config/
│   └── grading_rules.properties
├── src/fairgrader/
│   ├── Main.java
│   ├── core/
│   ├── exercises/
│   └── ui/
├── GRADING_POLICY.md
└── README.md
```

## Requirements

- **JDK 17 or newer** (must include `javac`, not just a JRE).

## Build & Run

```bash
javac -d bin -encoding UTF-8 src/fairgrader/*.java src/fairgrader/core/*.java src/fairgrader/exercises/*.java src/fairgrader/ui/*.java
java -cp bin fairgrader.Main
```

Create a runnable JAR (keep the `config/` folder next to it to customize rules):

```bash
jar cfe FairGrader.jar fairgrader.Main -C bin .
java -jar FairGrader.jar
```

---

## Σύντομη Περιγραφή (Ελληνικά)

Το **FairGrader** είναι ένα τοπικό πρωτότυπο εφαρμογής Java Swing που διερευνά τη διαφανή, ρυθμιζόμενη μερική βαθμολόγηση (παρουσιάζοντας παράλληλα τον αυστηρό και τον δίκαιο βαθμό). Όλες οι ποινές και οι συντελεστές βρίσκονται στο `config/grading_rules.properties` και περιγράφονται αναλυτικά στο [`GRADING_POLICY.md`](GRADING_POLICY.md). Η εφαρμογή δεν στέλνει δεδομένα στο διαδίκτυο και δεν διαβάζει δεδομένα της επέκτασης `tako`.
