package com.skillcraft.course;

import java.util.Collection;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface QuestionOptionRepository extends JpaRepository<QuestionOption, Long> {

    List<QuestionOption> findByQuestionIdInOrderByQuestionIdAscDisplayOrderAsc(Collection<Long> questionIds);

    void deleteByQuestionIdIn(Collection<Long> questionIds);
}
