package fairgrader.ui;

import fairgrader.core.GradingModels.MultipleChoiceQuestion;

import javax.swing.BorderFactory;
import javax.swing.Box;
import javax.swing.BoxLayout;
import javax.swing.ButtonGroup;
import javax.swing.JButton;
import javax.swing.JDialog;
import javax.swing.JFrame;
import javax.swing.JLabel;
import javax.swing.JOptionPane;
import javax.swing.JPanel;
import javax.swing.JRadioButton;
import javax.swing.JScrollPane;
import java.awt.BorderLayout;
import java.awt.Dimension;
import java.awt.FlowLayout;
import java.awt.Font;
import java.util.List;

/**
 * Modal dialog presenting conceptual multiple-choice questions during the
 * final check workflow, returning a structured score and localized feedback.
 */
public class MultipleChoiceDialog extends JDialog {

    private static final long serialVersionUID = 1L;

    /**
     * Aggregated outcome returned after the user submits all answers.
     */
    public static final class QuizResult {
        public final int correct;
        public final int total;
        public final String feedbackEn;
        public final String feedbackEl;

        public QuizResult(int correct, int total, String feedbackEn, String feedbackEl) {
            this.correct = correct;
            this.total = total;
            this.feedbackEn = feedbackEn;
            this.feedbackEl = feedbackEl;
        }
    }

    private final List<MultipleChoiceQuestion> questions;
    private final boolean greek;
    private final JRadioButton[][] optionButtons;
    private QuizResult result;

    /**
     * Constructs the multiple-choice dialog for the provided question list.
     *
     * @param owner     parent application frame
     * @param questions questions associated with the active exercise
     * @param greek     true to render labels and prompts in Greek
     */
    public MultipleChoiceDialog(JFrame owner, List<MultipleChoiceQuestion> questions, boolean greek) {
        super(
                owner,
                greek ? "Ερωτήσεις Πολλαπλής Επιλογής" : "Multiple-Choice Questions",
                true);
        this.questions = questions;
        this.greek = greek;
        this.optionButtons = new JRadioButton[questions.size()][];

        buildUi();
        setSize(new Dimension(680, 500));
        setMinimumSize(new Dimension(520, 360));
        setLocationRelativeTo(owner);
    }

    private void buildUi() {
        setLayout(new BorderLayout(10, 10));

        JLabel header = new JLabel(
                greek
                        ? "Απαντήστε σε όλες τις ερωτήσεις για να ολοκληρωθεί ο τελικός έλεγχος:"
                        : "Answer all questions to complete the final check:");
        header.setFont(header.getFont().deriveFont(Font.BOLD, 13f));
        header.setBorder(BorderFactory.createEmptyBorder(10, 14, 0, 14));
        add(header, BorderLayout.NORTH);

        JPanel listPanel = new JPanel();
        listPanel.setLayout(new BoxLayout(listPanel, BoxLayout.Y_AXIS));
        listPanel.setBorder(BorderFactory.createEmptyBorder(8, 14, 8, 14));

        for (int i = 0; i < questions.size(); i++) {
            MultipleChoiceQuestion q = questions.get(i);
            String prompt = greek ? q.promptEl : q.promptEn;
            String[] options = greek ? q.optionsEl : q.optionsEn;

            JPanel card = new JPanel();
            card.setLayout(new BoxLayout(card, BoxLayout.Y_AXIS));
            card.setAlignmentX(LEFT_ALIGNMENT);
            card.setBorder(BorderFactory.createCompoundBorder(
                    BorderFactory.createTitledBorder((greek ? "Ερώτηση " : "Question ") + (i + 1)),
                    BorderFactory.createEmptyBorder(4, 8, 8, 8)));

            JLabel promptLabel = new JLabel("<html><body style='width:540px'>" + escapeHtml(prompt) + "</body></html>");
            promptLabel.setAlignmentX(LEFT_ALIGNMENT);
            card.add(promptLabel);
            card.add(Box.createVerticalStrut(6));

            ButtonGroup group = new ButtonGroup();
            optionButtons[i] = new JRadioButton[options.length];
            for (int j = 0; j < options.length; j++) {
                JRadioButton rb = new JRadioButton(
                        "<html><body style='width:510px'>" + escapeHtml(options[j]) + "</body></html>");
                rb.setAlignmentX(LEFT_ALIGNMENT);
                group.add(rb);
                card.add(rb);
                optionButtons[i][j] = rb;
            }

            listPanel.add(card);
            listPanel.add(Box.createVerticalStrut(10));
        }

        JScrollPane scrollPane = new JScrollPane(listPanel);
        scrollPane.getVerticalScrollBar().setUnitIncrement(16);
        add(scrollPane, BorderLayout.CENTER);

        JPanel footer = new JPanel(new FlowLayout(FlowLayout.RIGHT, 10, 10));
        JButton cancelBtn = new JButton(greek ? "Ακύρωση" : "Cancel");
        JButton submitBtn = new JButton(greek ? "Υποβολή απαντήσεων" : "Submit answers");

        cancelBtn.addActionListener(e -> {
            result = null;
            dispose();
        });
        submitBtn.addActionListener(e -> handleSubmit());

        footer.add(cancelBtn);
        footer.add(submitBtn);
        add(footer, BorderLayout.SOUTH);
    }

    private void handleSubmit() {
        int[] selected = new int[questions.size()];
        for (int i = 0; i < questions.size(); i++) {
            int chosen = -1;
            for (int j = 0; j < optionButtons[i].length; j++) {
                if (optionButtons[i][j].isSelected()) {
                    chosen = j;
                    break;
                }
            }
            if (chosen < 0) {
                JOptionPane.showMessageDialog(
                        this,
                        greek
                                ? "Παρακαλώ επιλέξτε απάντηση για την ερώτηση " + (i + 1) + "."
                                : "Please select an answer for question " + (i + 1) + ".",
                        greek ? "Ελλιπείς απαντήσεις" : "Incomplete answers",
                        JOptionPane.WARNING_MESSAGE);
                return;
            }
            selected[i] = chosen;
        }

        int correctCount = 0;
        StringBuilder fbEn = new StringBuilder();
        StringBuilder fbEl = new StringBuilder();

        for (int i = 0; i < questions.size(); i++) {
            MultipleChoiceQuestion q = questions.get(i);
            boolean ok = (selected[i] == q.correctIndex);
            if (ok) {
                correctCount++;
            }

            fbEn.append("  Q").append(i + 1).append(": ")
                    .append(ok ? "[CORRECT]" : "[WRONG — Correct: " + q.optionsEn[q.correctIndex] + "]")
                    .append(" — ").append(q.explanationEn).append("\n");

            fbEl.append("  Ερ. ").append(i + 1).append(": ")
                    .append(ok ? "[ΣΩΣΤΟ]" : "[ΛΑΘΟΣ — Σωστό: " + q.optionsEl[q.correctIndex] + "]")
                    .append(" — ").append(q.explanationEl).append("\n");
        }

        result = new QuizResult(correctCount, questions.size(), fbEn.toString(), fbEl.toString());
        dispose();
    }

    /**
     * Shows the dialog modally and returns the evaluated QuizResult, or null if
     * cancelled.
     */
    public QuizResult showAndGetResult() {
        setVisible(true);
        return result;
    }

    private static String escapeHtml(String text) {
        return text
                .replace("&", "&amp;")
                .replace("<", "&lt;")
                .replace(">", "&gt;");
    }
}
