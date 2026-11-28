package com.skillcraft.learning;

import java.util.List;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AssessmentAttemptAnswerRepository extends JpaRepository<AssessmentAttemptAnswer, Long> {

    @EntityGraph(attributePaths = {"question", "selectedOption"})
    List<AssessmentAttemptAnswer> findByAttemptIdOrderByQuestionDisplayOrderAsc(Long attemptId);
}
