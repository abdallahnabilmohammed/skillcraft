package com.skillcraft.course;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByAssessmentIdOrderByDisplayOrderAsc(Long assessmentId);

    List<Question> findByAssessmentIdInOrderByAssessmentIdAscDisplayOrderAsc(Collection<Long> assessmentIds);

    void deleteByAssessmentId(Long assessmentId);

    void deleteByAssessmentIdIn(Collection<Long> assessmentIds);
}
