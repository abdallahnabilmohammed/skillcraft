package com.skillcraft.learning;

import com.skillcraft.course.Question;
import com.skillcraft.course.QuestionOption;
import jakarta.persistence.Column;
import jakarta.persistence.Entity;
import jakarta.persistence.FetchType;
import jakarta.persistence.GeneratedValue;
import jakarta.persistence.GenerationType;
import jakarta.persistence.Id;
import jakarta.persistence.JoinColumn;
import jakarta.persistence.ManyToOne;
import jakarta.persistence.Table;

@Entity
@Table(name = "assessment_attempt_answers", schema = "dbo")
public class AssessmentAttemptAnswer {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "attempt_id", nullable = false)
    private AssessmentAttempt attempt;

    @Column(name = "assessment_id", nullable = false)
    private Long assessmentId;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "selected_option_id")
    private QuestionOption selectedOption;

    @Column(name = "is_correct", nullable = false)
    private boolean correct;

    protected AssessmentAttemptAnswer() {
    }

    public AssessmentAttemptAnswer(
            AssessmentAttempt attempt,
            Question question,
            QuestionOption selectedOption
    ) {
        this.attempt = attempt;
        this.assessmentId = attempt.getAssessment().getId();
        this.question = question;
        this.selectedOption = selectedOption;
        this.correct = selectedOption != null && selectedOption.isCorrect();
    }

    public Long getId() { return id; }
    public AssessmentAttempt getAttempt() { return attempt; }
    public Long getAssessmentId() { return assessmentId; }
    public Question getQuestion() { return question; }
    public QuestionOption getSelectedOption() { return selectedOption; }
    public boolean isCorrect() { return correct; }
}
