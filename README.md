# FairGrader

A Java proof-of-concept automated grader designed to explore fairer, more transparent grading for programming exercises.

## Features

- **Deterministic Exercise Generation:** Generates reproducible inheritance and array-processing assignments from a numeric student ID (`Random(seed)`).
- **Dynamic Compilation & Isolated Execution:** Compiles multi-file submissions at runtime using `javax.tools.JavaCompiler` and loads them through an isolated `URLClassLoader`.
- **Transparent Rubric (100 pts):**
  - Compilation: 10 pts
  - Inheritance (`extends`): 10 pts
  - Superclass field (type, modifier, initial value): 5 pts
  - Method override in subclass: 5 pts
  - Superclass unit tests: 40 pts
  - Subclass unit tests: 30 pts
- **Execution Timeout Protection:** Runs each unit test in an isolated daemon thread with a 2-second timeout to handle infinite loops safely.  
- **Clear Error Diagnostics:** Unwraps `InvocationTargetException` to display the root exception and exact line number inside the student's code.
- **Off-by-One Partial Credit:** Detects `<= array.length` loop patterns with Regex, patches a temporary copy, re-runs the tests, and awards 50% of test credit if all tests then pass.

## Project Structure

```text
FairGrader/
├── .vscode/settings.json
├── src/
│   ├── ExerciseSpec.java
│   └── FairGrader.java
└── student/
    ├── Mucket.java
    └── Rheotaxis.java
```

## Requirements

- Java Development Kit (JDK) installed and available in `PATH` (`javac` and `java`).

## How to Run

Compile the grader:

```bash
javac -d bin src/ExerciseSpec.java src/FairGrader.java
```

Run the grader against the sample submission in `student/`:

```bash
java -cp bin FairGrader
```

Generate a personalized exercise prompt for a student ID:

```bash
java -cp bin FairGrader 1234567
```
