package fairgrader.ui;

import fairgrader.core.GradingModels.AppliedPenalty;
import fairgrader.core.GradingModels.ExerciseResult;
import fairgrader.core.GradingModels.MultipleChoiceQuestion;
import fairgrader.core.GradingModels.TaskResult;
import fairgrader.core.GradingPolicy;
import fairgrader.core.GradingPolicy.GradingMode;
import fairgrader.exercises.Exercise;
import fairgrader.exercises.ExerciseRegistry;
import fairgrader.ui.MultipleChoiceDialog.QuizResult;

import javax.swing.BorderFactory;
import javax.swing.ButtonGroup;
import javax.swing.DefaultListCellRenderer;
import javax.swing.JButton;
import javax.swing.JComboBox;
import javax.swing.JFileChooser;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JList;
import javax.swing.JMenu;
import javax.swing.JMenuBar;
import javax.swing.JMenuItem;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButtonMenuItem;
import javax.swing.JScrollPane;
import javax.swing.JTextArea;
import javax.swing.JTextField;
import javax.swing.SwingWorker;
import java.awt.BorderLayout;
import java.awt.Component;
import java.awt.Desktop;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.awt.GridBagConstraints;
import java.awt.GridBagLayout;
import java.awt.Insets;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Locale;
import java.util.concurrent.ExecutionException;

/**
 * Main Swing desktop window of FairGrader, structured similarly to jarpeb while
 * adding transparent dual scoring (strict vs. fair), configurable penalties,
 * bilingual UI switching (Greek/English), and non-blocking execution.
 */
public class MainFrame extends JFrame {

    private static final long serialVersionUID = 1L;
    private static final String APP_VERSION = "1.0.0";
    private static final String RELEASE_DATE = "2026-12-18";

    private final GradingPolicy policy;
    private final List<Exercise> exercises;
    private boolean greek = true;
    private int outputFontSize = 13;
    private String lastReport = "";

    // Menu components
    private JMenuItem exitItem;
    private JMenu optionsMenu;
    private JMenuItem versionCheckItem;
    private JMenu languageMenu;
    private JRadioButtonMenuItem greekItem;
    private JRadioButtonMenuItem englishItem;
    private JMenu modeMenu;
    private JRadioButtonMenuItem strictModeItem;
    private JRadioButtonMenuItem fairModeItem;
    private JRadioButtonMenuItem compareModeItem;
    private JMenuItem viewRulesItem;
    private JMenuItem reloadRulesItem;
    private JMenuItem exportReportItem;
    private JMenu helpMenu;
    private JMenuItem aboutItem;

    // Form components
    private JLabel studentIdLabel;
    private JTextField studentIdField;
    private JLabel courseLabel;
    private JTextField courseField;
    private JLabel exerciseLabel;
    private JComboBox<Exercise> exerciseCombo;
    private JButton fontMinusBtn;
    private JButton fontPlusBtn;
    private JLabel sourceFolderLabel;
    private JTextField sourceFolderField;
    private JButton browseSourceBtn;
    private JLabel sessionsFolderLabel;
    private JTextField sessionsFolderField;
    private JButton browseSessionsBtn;

    // Primary action buttons
    private JButton tasksBtn;
    private JButton checkTasksBtn;
    private JButton finalCheckBtn;

    // Output & status
    private JTextArea outputArea;
    private JLabel statusLabel;

    /**
     * Initializes the FairGrader window, loads the external grading policy, and
     * registers all available exercises.
     */
    public MainFrame() {
        this.policy = GradingPolicy.loadDefault();
        this.exercises = ExerciseRegistry.getAll();

        setDefaultCloseOperation(EXIT_ON_CLOSE);
        setSize(920, 620);
        setMinimumSize(new Dimension(780, 500));
        setLocationRelativeTo(null);

        buildMenuBar();
        buildContent();
        applyLanguage();
        syncModeSelection();
    }

    private void buildMenuBar() {
        JMenuBar menuBar = new JMenuBar();

        exitItem = new JMenuItem();
        exitItem.addActionListener(e -> dispose());
        menuBar.add(exitItem);

        optionsMenu = new JMenu();

        versionCheckItem = new JMenuItem();
        versionCheckItem.addActionListener(e -> JOptionPane.showMessageDialog(
                this,
                greek
                        ? "FairGrader v" + APP_VERSION + " (" + RELEASE_DATE + ")\n"
                                + "Τοπική έκδοση πρωτοτύπου — δεν πραγματοποιείται έλεγχος μέσω δικτύου."
                        : "FairGrader v" + APP_VERSION + " (" + RELEASE_DATE + ")\n"
                                + "Local prototype build — no online version check is performed.",
                greek ? "Έλεγχος έκδοσης" : "Version check",
                JOptionPane.INFORMATION_MESSAGE));
        optionsMenu.add(versionCheckItem);

        languageMenu = new JMenu();
        ButtonGroup langGroup = new ButtonGroup();
        greekItem = new JRadioButtonMenuItem("Ελληνικά", true);
        englishItem = new JRadioButtonMenuItem("English", false);
        greekItem.addActionListener(e -> {
            greek = true;
            applyLanguage();
        });
        englishItem.addActionListener(e -> {
            greek = false;
            applyLanguage();
        });
        langGroup.add(greekItem);
        langGroup.add(englishItem);
        languageMenu.add(greekItem);
        languageMenu.add(englishItem);
        optionsMenu.add(languageMenu);

        modeMenu = new JMenu();
        ButtonGroup modeGroup = new ButtonGroup();
        strictModeItem = new JRadioButtonMenuItem();
        fairModeItem = new JRadioButtonMenuItem();
        compareModeItem = new JRadioButtonMenuItem();
        strictModeItem.addActionListener(e -> policy.setMode(GradingMode.STRICT));
        fairModeItem.addActionListener(e -> policy.setMode(GradingMode.FAIR));
        compareModeItem.addActionListener(e -> policy.setMode(GradingMode.COMPARE_BOTH));
        modeGroup.add(strictModeItem);
        modeGroup.add(fairModeItem);
        modeGroup.add(compareModeItem);
        modeMenu.add(strictModeItem);
        modeMenu.add(fairModeItem);
        modeMenu.add(compareModeItem);
        optionsMenu.add(modeMenu);

        optionsMenu.addSeparator();

        viewRulesItem = new JMenuItem();
        viewRulesItem.addActionListener(e -> showRulesDialog());
        optionsMenu.add(viewRulesItem);

        reloadRulesItem = new JMenuItem();
        reloadRulesItem.addActionListener(e -> {
            policy.reload();
            syncModeSelection();
            setStatus(greek
                    ? "Οι κανόνες βαθμολόγησης επαναφορτώθηκαν."
                    : "Grading rules reloaded.");
        });
        optionsMenu.add(reloadRulesItem);

        exportReportItem = new JMenuItem();
        exportReportItem.addActionListener(e -> exportLastReport());
        optionsMenu.add(exportReportItem);

        menuBar.add(optionsMenu);

        helpMenu = new JMenu();
        aboutItem = new JMenuItem();
        aboutItem.addActionListener(e -> JOptionPane.showMessageDialog(
                this,
                "FairGrader\n"
                        + "Release version: " + APP_VERSION + "\n"
                        + "Release date: " + RELEASE_DATE + "\n\n"
                        + (greek
                                ? "Πρωτότυπο εργαλείο διαφανούς, ρυθμιζόμενης αξιολόγησης Java.\n"
                                        + "Όλοι οι έλεγχοι εκτελούνται τοπικά· δεν αποστέλλεται κώδικας\n"
                                        + "ούτε διαβάζονται δεδομένα από το tako."
                                : "Prototype tool for transparent, configurable Java grading.\n"
                                        + "All checks run strictly locally; no code is transmitted\n"
                                        + "and no tako session data is read."),
                greek ? "Σχετικά" : "About",
                JOptionPane.INFORMATION_MESSAGE));
        helpMenu.add(aboutItem);
        menuBar.add(helpMenu);

        setJMenuBar(menuBar);
    }

    private void buildContent() {
        JPanel root = new JPanel(new BorderLayout(8, 8));
        root.setBorder(BorderFactory.createEmptyBorder(10, 12, 8, 12));

        JPanel topPanel = new JPanel(new GridBagLayout());
        GridBagConstraints gbc = new GridBagConstraints();
        gbc.insets = new Insets(4, 4, 4, 4);
        gbc.fill = GridBagConstraints.HORIZONTAL;
        gbc.anchor = GridBagConstraints.WEST;

        // Row 0: Student ID | Course | Exercise | A- | A+
        JPanel idRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 6, 0));
        studentIdLabel = new JLabel();
        studentIdField = new JTextField("0", 10);
        courseLabel = new JLabel();
        courseField = new JTextField("ISDI", 7);
        exerciseLabel = new JLabel();
        exerciseCombo = new JComboBox<>(exercises.toArray(new Exercise[0]));
        exerciseCombo.setRenderer(new DefaultListCellRenderer() {
            private static final long serialVersionUID = 1L;

            @Override
            public Component getListCellRendererComponent(
                    JList<?> list, Object value, int index, boolean isSelected, boolean cellHasFocus) {
                super.getListCellRendererComponent(list, value, index, isSelected, cellHasFocus);
                if (value instanceof Exercise ex) {
                    setText(ex.getShortLabel(greek));
                }
                return this;
            }
        });
        fontMinusBtn = new JButton("A-");
        fontPlusBtn = new JButton("A+");
        fontMinusBtn.addActionListener(e -> adjustFontSize(-2));
        fontPlusBtn.addActionListener(e -> adjustFontSize(2));

        idRow.add(studentIdLabel);
        idRow.add(studentIdField);
        idRow.add(courseLabel);
        idRow.add(courseField);
        idRow.add(exerciseLabel);
        idRow.add(exerciseCombo);
        idRow.add(fontMinusBtn);
        idRow.add(fontPlusBtn);

        gbc.gridx = 0;
        gbc.gridy = 0;
        gbc.gridwidth = 3;
        gbc.weightx = 1.0;
        topPanel.add(idRow, gbc);

        // Row 1: Task source folder
        gbc.gridwidth = 1;
        gbc.gridy = 1;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        sourceFolderLabel = new JLabel();
        topPanel.add(sourceFolderLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        sourceFolderField = new JTextField();
        topPanel.add(sourceFolderField, gbc);

        gbc.gridx = 2;
        gbc.weightx = 0.0;
        browseSourceBtn = new JButton();
        browseSourceBtn.addActionListener(e -> chooseDirectory(sourceFolderField));
        topPanel.add(browseSourceBtn, gbc);

        // Row 2: Sessions folder (optional visual parity; never accessed)
        gbc.gridy = 2;
        gbc.gridx = 0;
        gbc.weightx = 0.0;
        sessionsFolderLabel = new JLabel();
        topPanel.add(sessionsFolderLabel, gbc);

        gbc.gridx = 1;
        gbc.weightx = 1.0;
        sessionsFolderField = new JTextField();
        topPanel.add(sessionsFolderField, gbc);

        gbc.gridx = 2;
        gbc.weightx = 0.0;
        browseSessionsBtn = new JButton();
        browseSessionsBtn.addActionListener(e -> chooseDirectory(sessionsFolderField));
        topPanel.add(browseSessionsBtn, gbc);

        // Row 3: Action buttons
        JPanel buttonsRow = new JPanel(new FlowLayout(FlowLayout.LEFT, 10, 4));
        tasksBtn = new JButton();
        checkTasksBtn = new JButton();
        finalCheckBtn = new JButton();

        tasksBtn.addActionListener(e -> handleShowTasks());
        checkTasksBtn.addActionListener(e -> handleRunEvaluation(false));
        finalCheckBtn.addActionListener(e -> handleRunEvaluation(true));

        buttonsRow.add(tasksBtn);
        buttonsRow.add(checkTasksBtn);
        buttonsRow.add(finalCheckBtn);

        gbc.gridy = 3;
        gbc.gridx = 0;
        gbc.gridwidth = 3;
        gbc.weightx = 1.0;
        topPanel.add(buttonsRow, gbc);

        root.add(topPanel, BorderLayout.NORTH);

        outputArea = new JTextArea();
        outputArea.setEditable(false);
        outputArea.setLineWrap(true);
        outputArea.setWrapStyleWord(true);
        outputArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, outputFontSize));
        outputArea.setMargin(new Insets(10, 12, 10, 12));

        JScrollPane scrollPane = new JScrollPane(outputArea);
        root.add(scrollPane, BorderLayout.CENTER);

        statusLabel = new JLabel(" ");
        statusLabel.setBorder(BorderFactory.createEmptyBorder(2, 4, 0, 4));
        root.add(statusLabel, BorderLayout.SOUTH);

        setContentPane(root);
    }

    private void applyLanguage() {
        setTitle(greek
                ? "FairGrader - Ρυθμιζόμενη αξιολόγηση ασκήσεων Java"
                : "FairGrader - Configurable Java exercise grader");

        exitItem.setText(greek ? "Έξοδος" : "Exit");
        optionsMenu.setText(greek ? "Επιλογές" : "Options");
        versionCheckItem.setText(greek ? "Έλεγχος έκδοσης" : "Version check");
        languageMenu.setText(greek ? "Γλώσσα" : "Language");
        modeMenu.setText(greek ? "Λειτουργία βαθμολόγησης" : "Grading mode");
        strictModeItem.setText(greek ? "Αυστηρή (τύπου jarpeb)" : "Strict (jarpeb-style)");
        fairModeItem.setText(greek ? "Δίκαιη (με μερική βαθμολόγηση)" : "Fair (partial credit)");
        compareModeItem.setText(greek ? "Σύγκριση και των δύο" : "Compare both");
        viewRulesItem.setText(greek ? "Προβολή κανόνων βαθμολόγησης..." : "View grading rules...");
        reloadRulesItem.setText(greek ? "Επαναφόρτωση κανόνων" : "Reload rules");
        exportReportItem.setText(greek ? "Εξαγωγή αναφοράς (.txt)..." : "Export report (.txt)...");
        helpMenu.setText(greek ? "Βοήθεια" : "Help");
        aboutItem.setText(greek ? "Σχετικά" : "About");

        studentIdLabel.setText(greek ? "Α.Μ.:" : "Student ID:");
        studentIdField.setToolTipText(greek
                ? "Χρησιμοποιήστε 0 για την εκφώνηση αναφοράς ή οποιονδήποτε Α.Μ. για τυχαία παραλλαγή."
                : "Use 0 for the reference demo prompt, or any numeric ID for a generated variant.");
        courseLabel.setText(greek ? "Μάθημα:" : "Course:");
        exerciseLabel.setText(greek ? "Άσκηση:" : "Exercise:");
        sourceFolderLabel.setText(greek ? "Φάκελος λύσεων:" : "Task source folder:");
        sessionsFolderLabel.setText(greek ? "Φάκελος sessions (προαιρ.):" : "Sessions folder (opt.):");
        sessionsFolderField.setToolTipText(greek
                ? "Δεν διαβάζεται από το FairGrader (διατηρείται μόνο για οπτική ομοιότητα με το jarpeb)."
                : "Not read by FairGrader (kept strictly for layout parity with jarpeb).");
        browseSourceBtn.setText(greek ? "Επιλογή..." : "Browse...");
        browseSessionsBtn.setText(greek ? "Επιλογή..." : "Browse...");

        tasksBtn.setText(greek ? "Εκφώνηση" : "Tasks");
        checkTasksBtn.setText(greek ? "Έλεγχος λύσεων" : "Check Tasks");
        finalCheckBtn.setText(greek
                ? "Τελικός έλεγχος, ερωτήσεις και βαθμολόγηση"
                : "Final check, multiple choices and grade");

        exerciseCombo.repaint();
        if (lastReport.isEmpty()) {
            outputArea.setText(greek
                    ? "Επιλέξτε Student ID (0 για τα παραδείγματα των Ασκήσεων 6 & 7), άσκηση και φάκελο λύσεων.\n"
                            + "Πατήστε «Εκφώνηση» για να δείτε τα ζητούμενα αρχεία."
                    : "Enter a Student ID (0 for the Exercise 6 & 7 reference prompts), select an exercise "
                            + "and source folder.\nClick 'Tasks' to view the required files.");
        }
    }

    private void syncModeSelection() {
        GradingMode mode = policy.getMode();
        strictModeItem.setSelected(mode == GradingMode.STRICT);
        fairModeItem.setSelected(mode == GradingMode.FAIR);
        compareModeItem.setSelected(mode == GradingMode.COMPARE_BOTH);
    }

    private void adjustFontSize(int delta) {
        outputFontSize = Math.max(10, Math.min(28, outputFontSize + delta));
        outputArea.setFont(new Font(Font.MONOSPACED, Font.PLAIN, outputFontSize));
    }

    private void chooseDirectory(JTextField targetField) {
        JFileChooser chooser = new JFileChooser();
        chooser.setFileSelectionMode(JFileChooser.DIRECTORIES_ONLY);
        chooser.setAcceptAllFileFilterUsed(false);

        String current = targetField.getText().trim();
        if (!current.isEmpty()) {
            Path currentPath = Path.of(current);
            if (Files.isDirectory(currentPath)) {
                chooser.setCurrentDirectory(currentPath.toFile());
            }
        }

        if (chooser.showOpenDialog(this) == JFileChooser.APPROVE_OPTION) {
            targetField.setText(chooser.getSelectedFile().getAbsolutePath());
        }
    }

    private Long parseStudentId() {
        String raw = studentIdField.getText().trim();
        if (raw.isEmpty()) {
            showError(greek
                    ? "Συμπληρώστε πρώτα το Α.Μ. (χρησιμοποιήστε 0 για την εκφώνηση αναφοράς)."
                    : "Please enter a Student ID first (use 0 for the reference demo).");
            return null;
        }
        try {
            long id = Long.parseLong(raw);
            if (id < 0) {
                throw new NumberFormatException("Negative ID");
            }
            return id;
        } catch (NumberFormatException e) {
            showError(greek
                    ? "Το Α.Μ. πρέπει να είναι μη αρνητικός ακέραιος αριθμός."
                    : "Student ID must be a non-negative integer.");
            return null;
        }
    }

    private void handleShowTasks() {
        Long studentId = parseStudentId();
        Exercise exercise = (Exercise) exerciseCombo.getSelectedItem();
        if (studentId == null || exercise == null) {
            return;
        }

        String prompt = exercise.generatePrompt(studentId, greek);
        lastReport = prompt;
        outputArea.setText(prompt);
        outputArea.setCaretPosition(0);
        setStatus((greek ? "Προβολή εκφώνησης για Α.Μ. " : "Displayed prompt for Student ID ") + studentId);
    }

    private void handleRunEvaluation(boolean isFinal) {
        Long studentId = parseStudentId();
        Exercise exercise = (Exercise) exerciseCombo.getSelectedItem();
        if (studentId == null || exercise == null) {
            return;
        }

        String folderRaw = sourceFolderField.getText().trim();
        if (folderRaw.isEmpty()) {
            showError(greek
                    ? "Επιλέξτε πρώτα τον φάκελο με τα αρχεία .java της λύσης."
                    : "Please choose the folder containing the student's .java files first.");
            return;
        }

        Path sourceFolder = Path.of(folderRaw);
        if (!Files.isDirectory(sourceFolder)) {
            showError(greek
                    ? "Ο φάκελος λύσεων δεν υπάρχει: " + sourceFolder
                    : "Task source folder does not exist: " + sourceFolder);
            return;
        }

        setActionsEnabled(false);
        setStatus(greek ? "Εκτέλεση ελέγχων..." : "Running evaluation...");

        SwingWorker<ExerciseResult, Void> worker = new SwingWorker<>() {
            @Override
            protected ExerciseResult doInBackground() {
                return exercise.evaluate(studentId, sourceFolder, policy);
            }

            @Override
            protected void done() {
                setActionsEnabled(true);
                ExerciseResult result;
                try {
                    result = get();
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    setStatus(greek ? "Ο έλεγχος διακόπηκε." : "Evaluation interrupted.");
                    return;
                } catch (ExecutionException e) {
                    showError((greek ? "Σφάλμα κατά τον έλεγχο: " : "Evaluation error: ")
                            + e.getCause().getMessage());
                    setStatus(greek ? "Αποτυχία ελέγχου." : "Evaluation failed.");
                    return;
                }

                if (!isFinal) {
                    String report = formatCheckReport(exercise, studentId, result, null);
                    lastReport = report;
                    outputArea.setText(report);
                    outputArea.setCaretPosition(0);
                    setStatus(greek ? "Ο έλεγχος ολοκληρώθηκε (χωρίς υποβολή)." : "Check complete (not submitted).");
                    return;
                }

                QuizResult quizResult = null;
                List<MultipleChoiceQuestion> questions = exercise.getMultipleChoiceQuestions();
                if (!questions.isEmpty()) {
                    MultipleChoiceDialog dialog = new MultipleChoiceDialog(MainFrame.this, questions, greek);
                    quizResult = dialog.showAndGetResult();
                    if (quizResult == null) {
                        setStatus(greek ? "Ο τελικός έλεγχος ακυρώθηκε." : "Final check cancelled.");
                        return;
                    }
                }

                String finalReport = formatCheckReport(exercise, studentId, result, quizResult);
                lastReport = finalReport;
                outputArea.setText(finalReport);
                outputArea.setCaretPosition(0);
                setStatus(greek ? "Ο τελικός έλεγχος ολοκληρώθηκε (τοπική προσομοίωση)."
                        : "Final check complete (local simulation).");

                JOptionPane.showMessageDialog(
                        MainFrame.this,
                        buildFinalPopupMessage(result, quizResult),
                        greek ? "Αποτέλεσμα τελικού ελέγχου" : "Final check result",
                        JOptionPane.INFORMATION_MESSAGE);
            }
        };
        worker.execute();
    }

    private String formatCheckReport(
            Exercise exercise,
            long studentId,
            ExerciseResult result,
            QuizResult quizResult) {

        GradingMode mode = policy.getMode();
        StringBuilder sb = new StringBuilder();
        sb.append(exercise.getTitle(greek)).append("\n");
        sb.append(greek ? "Α.Μ.: " : "Student ID: ").append(studentId)
                .append(" | ")
                .append(greek ? "Μάθημα: " : "Course: ").append(courseField.getText().trim())
                .append(" | ")
                .append(greek ? "Λειτουργία: " : "Mode: ").append(mode)
                .append("\n\n");

        for (TaskResult task : result.taskResults) {
            sb.append("Checking task ").append(task.taskNumber)
                    .append(" — ").append(greek ? task.titleEl : task.titleEn).append("\n");

            if (mode == GradingMode.STRICT) {
                sb.append("Check result: ").append(task.strictCorrect ? "Correct" : "Incorrect").append("\n");
                sb.append("Code quality result: ").append(task.qualityScore).append("%\n");
            } else if (mode == GradingMode.FAIR) {
                sb.append(greek ? "Δίκαιος βαθμός: " : "Fair score: ").append(task.fairScore).append("%\n");
                sb.append("Code quality result: ").append(task.qualityScore).append("%\n");
            } else {
                sb.append("Strict result (jarpeb-style): ")
                        .append(task.strictCorrect ? "Correct" : "Incorrect")
                        .append(" (").append(task.strictScore).append("%)\n");
                sb.append(greek ? "Δίκαιος βαθμός (FairGrader): " : "Fair result (FairGrader): ")
                        .append(task.fairScore).append("%\n");
                sb.append("Code quality result: ").append(task.qualityScore).append("%\n");
            }

            if (mode != GradingMode.STRICT && !task.appliedPenalties.isEmpty()) {
                sb.append(greek ? "Εφαρμοσμένες ποινές:\n" : "Applied penalties:\n");
                for (AppliedPenalty p : task.appliedPenalties) {
                    String lineSuffix = (p.lineNumber > 0) ? (":" + p.lineNumber) : "";
                    sb.append("  - ").append(greek ? p.descriptionEl : p.descriptionEn)
                            .append(" (-").append(p.percentPenalty).append("%, ")
                            .append(p.fileName).append(lineSuffix)
                            .append(") [").append(p.ruleKey).append("]\n");
                }
            }

            List<String> msgs = greek ? task.messagesEl : task.messagesEn;
            if (!msgs.isEmpty()) {
                sb.append(greek ? "Διαγνωστικά:\n" : "Diagnostics:\n");
                for (String msg : msgs) {
                    for (String line : msg.split("\\r?\\n")) {
                        sb.append("  ").append(line).append("\n");
                    }
                }
            }

            List<String> qNotes = greek ? task.qualityNotesEl : task.qualityNotesEn;
            if (!qNotes.isEmpty()) {
                sb.append(greek ? "Παρατηρήσεις ποιότητας κώδικα:\n" : "Code quality notes:\n");
                for (String note : qNotes) {
                    sb.append("  - ").append(note).append("\n");
                }
            }
            sb.append("\n");
        }

        sb.append("========================================\n");
        if (mode == GradingMode.STRICT || mode == GradingMode.COMPARE_BOTH) {
            sb.append(String.format(
                    Locale.US,
                    "%s %.1f/10 (%d%%)\n",
                    greek ? "Αυστηρός βαθμός (τύπου jarpeb):" : "Strict grade (jarpeb-style):",
                    result.strictGradeOutOf10(),
                    result.strictPercent()));
        }
        if (mode == GradingMode.FAIR || mode == GradingMode.COMPARE_BOTH) {
            sb.append(String.format(
                    Locale.US,
                    "%s %.1f/10 (%d%%)\n",
                    greek ? "Δίκαιος βαθμός (FairGrader):" : "Fair grade (FairGrader):",
                    result.fairGradeOutOf10(),
                    result.fairPercent()));
        }
        sb.append(greek ? "Μέση ποιότητα κώδικα: " : "Average code quality: ")
                .append(result.averageQuality()).append("%\n");

        if (quizResult != null) {
            sb.append("\n")
                    .append(greek ? "Ερωτήσεις πολλαπλής επιλογής: " : "Multiple-choice quiz: ")
                    .append(quizResult.correct).append("/").append(quizResult.total).append("\n")
                    .append(greek ? quizResult.feedbackEl : quizResult.feedbackEn);
            sb.append("\n")
                    .append(greek
                            ? "[Σημείωση] Τοπική προσομοίωση — δεν στάλθηκαν δεδομένα σε server."
                            : "[Note] Local simulation — no data was transmitted to any server.")
                    .append("\n");
        }

        return sb.toString();
    }

    private String buildFinalPopupMessage(ExerciseResult result, QuizResult quizResult) {
        StringBuilder sb = new StringBuilder();
        GradingMode mode = policy.getMode();

        if (mode == GradingMode.STRICT || mode == GradingMode.COMPARE_BOTH) {
            sb.append(String.format(
                    Locale.US,
                    "%s %.1f/10 (%d%%)\n",
                    greek ? "Αυστηρός βαθμός:" : "Strict grade:",
                    result.strictGradeOutOf10(),
                    result.strictPercent()));
        }
        if (mode == GradingMode.FAIR || mode == GradingMode.COMPARE_BOTH) {
            sb.append(String.format(
                    Locale.US,
                    "%s %.1f/10 (%d%%)\n",
                    greek ? "Δίκαιος βαθμός:" : "Fair grade:",
                    result.fairGradeOutOf10(),
                    result.fairPercent()));
        }
        sb.append(greek ? "Ποιότητα κώδικα: " : "Code quality: ")
                .append(result.averageQuality()).append("%\n");

        if (quizResult != null) {
            sb.append(greek ? "Ερωτήσεις κατανόησης: " : "Multiple-choice score: ")
                    .append(quizResult.correct).append("/").append(quizResult.total).append("\n");
        }
        sb.append("\n").append(greek
                ? "Η αναλυτική αναφορά εμφανίζεται στο κύριο παράθυρο.\n(Δεν πραγματοποιήθηκε αποστολή δεδομένων.)"
                : "The detailed report is shown in the main window.\n(No data was transmitted.)");
        return sb.toString();
    }

    private void showRulesDialog() {
        JTextArea area = new JTextArea(policy.formatSummary(greek), 20, 56);
        area.setEditable(false);
        area.setFont(new Font(Font.MONOSPACED, Font.PLAIN, 12));
        JScrollPane scroll = new JScrollPane(area);

        Object[] buttons = greek
                ? new Object[] { "Άνοιγμα αρχείου", "Επαναφόρτωση", "Κλείσιμο" }
                : new Object[] { "Open file", "Reload", "Close" };

        int choice = JOptionPane.showOptionDialog(
                this,
                scroll,
                greek ? "Κανόνες βαθμολόγησης" : "Grading rules",
                JOptionPane.DEFAULT_OPTION,
                JOptionPane.PLAIN_MESSAGE,
                null,
                buttons,
                buttons[2]);

        if (choice == 0) {
            openRulesFile();
        } else if (choice == 1) {
            policy.reload();
            syncModeSelection();
            showRulesDialog();
        }
    }

    private void openRulesFile() {
        Path path = policy.getConfigPath();
        if (!Files.exists(path)) {
            showError(greek
                    ? "Δεν βρέθηκε το αρχείο: " + path.toAbsolutePath() + "\nΧρησιμοποιούνται οι προεπιλεγμένες τιμές."
                    : "Rules file not found: " + path.toAbsolutePath() + "\nBuilt-in defaults are active.");
            return;
        }
        if (Desktop.isDesktopSupported() && Desktop.getDesktop().isSupported(Desktop.Action.OPEN)) {
            try {
                Desktop.getDesktop().open(path.toFile());
            } catch (IOException e) {
                showError((greek ? "Αδυναμία ανοίγματος αρχείου: " : "Could not open file: ") + e.getMessage());
            }
        }
    }

    private void exportLastReport() {
        if (lastReport == null || lastReport.isBlank()) {
            showError(greek
                    ? "Δεν υπάρχει ακόμη αναφορά για εξαγωγή."
                    : "There is no report to export yet.");
            return;
        }
        JFileChooser chooser = new JFileChooser();
        chooser.setSelectedFile(new java.io.File("FairGrader_Report.txt"));
        if (chooser.showSaveDialog(this) == JFileChooser.APPROVE_OPTION) {
            try {
                Files.writeString(chooser.getSelectedFile().toPath(), lastReport, StandardCharsets.UTF_8);
                setStatus(greek
                        ? "Η αναφορά αποθηκεύτηκε: " + chooser.getSelectedFile().getName()
                        : "Report saved: " + chooser.getSelectedFile().getName());
            } catch (IOException e) {
                showError((greek ? "Αποτυχία αποθήκευσης: " : "Failed to save report: ") + e.getMessage());
            }
        }
    }

    private void setActionsEnabled(boolean enabled) {
        tasksBtn.setEnabled(enabled);
        checkTasksBtn.setEnabled(enabled);
        finalCheckBtn.setEnabled(enabled);
    }

    private void setStatus(String message) {
        statusLabel.setText(message);
    }

    private void showError(String message) {
        JOptionPane.showMessageDialog(
                this,
                message,
                greek ? "Σφάλμα" : "Error",
                JOptionPane.ERROR_MESSAGE);
    }
}
