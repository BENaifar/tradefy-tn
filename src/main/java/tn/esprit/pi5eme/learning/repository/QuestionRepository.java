package tn.esprit.pi5eme.learning.repository;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;
import tn.esprit.pi5eme.learning.entity.Question;
import tn.esprit.pi5eme.learning.enums.SkillCategory;

import java.util.List;

@Repository
public interface QuestionRepository extends JpaRepository<Question, Long> {

    List<Question> findByQuizIdOrderByIdAsc(Long quizId);

    List<Question> findBySkillCategory(SkillCategory skillCategory);
}
