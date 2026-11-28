package com.skillcraft.course;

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
@Table(name = "question_options", schema = "dbo")
public class QuestionOption {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @ManyToOne(fetch = FetchType.LAZY, optional = false)
    @JoinColumn(name = "question_id", nullable = false)
    private Question question;

    @Column(name = "option_text", nullable = false, length = 1000)
    private String optionText;

    @Column(name = "is_correct", nullable = false)
    private boolean correct;

    @Column(name = "display_order", nullable = false)
    private byte displayOrder;

    protected QuestionOption() {
    }

    public QuestionOption(Question question, String optionText, boolean correct, byte displayOrder) {
        this.question = question;
        this.optionText = optionText.trim();
        this.correct = correct;
        this.displayOrder = displayOrder;
    }

    public Long getId() { return id; }
    public Question getQuestion() { return question; }
    public String getOptionText() { return optionText; }
    public boolean isCorrect() { return correct; }
    public byte getDisplayOrder() { return displayOrder; }
}
