package tn.esprit.pi5eme.learning.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tn.esprit.pi5eme.entity.User;
import tn.esprit.pi5eme.exception.BadRequestException;
import tn.esprit.pi5eme.exception.ResourceNotFoundException;
import tn.esprit.pi5eme.learning.dto.response.PathCourseResponses.*;
import tn.esprit.pi5eme.learning.entity.Course;
import tn.esprit.pi5eme.learning.entity.Enrollment;
import tn.esprit.pi5eme.learning.entity.Lesson;
import tn.esprit.pi5eme.learning.enums.ProgressStatus;
import tn.esprit.pi5eme.learning.enums.PublishStatus;
import tn.esprit.pi5eme.learning.repository.CourseRepository;
import tn.esprit.pi5eme.learning.repository.EnrollmentRepository;
import tn.esprit.pi5eme.learning.repository.LessonRepository;
import tn.esprit.pi5eme.learning.security.AuthenticatedUserService;
import tn.esprit.pi5eme.learning.security.CourseAccessPolicy;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Slf4j
public class LessonServiceImpl {

    private final LessonRepository lessonRepository;
    private final CourseRepository courseRepository;
    private final EnrollmentRepository enrollmentRepository;
    private final AuthenticatedUserService authenticatedUserService;
    private final CourseAccessPolicy courseAccessPolicy;

    @Transactional(readOnly = true)
    public LessonResponse getLessonById(Long lessonId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lecon introuvable avec l'identifiant: " + lessonId));

        courseAccessPolicy.assertCanAccess(currentUser.getId(), lesson.getCourse());

        Optional<Enrollment> enrollmentOpt = enrollmentRepository.findByUserIdAndPathId(currentUser.getId(), lesson.getCourse().getPath().getId());
        boolean isCompleted = enrollmentOpt.map(e -> e.getCompletedLessons().contains(lesson)).orElse(false);
        Long nextLessonId = findNextLessonId(lesson);

        return LessonResponse.builder()
                .id(lesson.getId())
                .title(lesson.getTitle())
                .content(lesson.getContent())
                .videoUrl(lesson.getVideoUrl())
                .resourceUrl(lesson.getResourceUrl())
                .position(lesson.getPosition())
                .courseId(lesson.getCourse().getId())
                .courseTitle(lesson.getCourse().getTitle())
                .pathId(lesson.getCourse().getPath().getId())
                .isCompleted(isCompleted)
                .nextLessonId(nextLessonId)
                .build();
    }

    @Transactional
    public LessonResponse completeLesson(Long lessonId) {
        User currentUser = authenticatedUserService.getCurrentUser();
        Lesson lesson = lessonRepository.findById(lessonId)
                .orElseThrow(() -> new ResourceNotFoundException("Lecon introuvable avec l'identifiant: " + lessonId));

        courseAccessPolicy.assertCanAccess(currentUser.getId(), lesson.getCourse());

        Enrollment enrollment = enrollmentRepository.findByUserIdAndPathId(currentUser.getId(), lesson.getCourse().getPath().getId())
                .orElseThrow(() -> new BadRequestException("Vous devez d'abord vous inscrire au parcours pour valider ses lecons."));

        if (!enrollment.getCompletedLessons().contains(lesson)) {
            enrollment.getCompletedLessons().add(lesson);

            // Recalculer le taux d'avancement global du parcours (cours publies uniquement)
            List<Course> courses = courseRepository.findByPathIdAndStatusOrderByPositionAsc(
                    lesson.getCourse().getPath().getId(), PublishStatus.PUBLISHED);
            long totalLessonsInPath = courses.stream()
                    .mapToLong(c -> lessonRepository.countByCourseId(c.getId()))
                    .sum();

            if (totalLessonsInPath > 0) {
                BigDecimal progress = BigDecimal.valueOf(enrollment.getCompletedLessons().size())
                        .multiply(BigDecimal.valueOf(100))
                        .divide(BigDecimal.valueOf(totalLessonsInPath), 2, RoundingMode.HALF_UP);
                enrollment.setProgress(progress.min(BigDecimal.valueOf(100)));

                if (progress.compareTo(BigDecimal.valueOf(100)) >= 0) {
                    enrollment.setStatus(ProgressStatus.COMPLETED);
                }
            }

            enrollmentRepository.save(enrollment);
            log.info("Lecon {} validee par userId={}. Progression du parcours: {}%",
                    lesson.getTitle(), currentUser.getId(), enrollment.getProgress());
        }

        Long nextLessonId = findNextLessonId(lesson);

        return LessonResponse.builder()
                .id(lesson.getId())
                .title(lesson.getTitle())
                .content(lesson.getContent())
                .videoUrl(lesson.getVideoUrl())
                .resourceUrl(lesson.getResourceUrl())
                .position(lesson.getPosition())
                .courseId(lesson.getCourse().getId())
                .courseTitle(lesson.getCourse().getTitle())
                .pathId(lesson.getCourse().getPath().getId())
                .isCompleted(true)
                .nextLessonId(nextLessonId)
                .build();
    }

    private Long findNextLessonId(Lesson currentLesson) {
        // 1. Chercher la lecon suivante dans le meme cours
        Optional<Lesson> nextInCourse = lessonRepository.findByCourseIdAndPosition(currentLesson.getCourse().getId(), currentLesson.getPosition() + 1);
        if (nextInCourse.isPresent()) {
            return nextInCourse.get().getId();
        }

        // 2. Sinon, chercher la premiere lecon du cours suivant
        Optional<Course> nextCourse = courseRepository.findByPathIdAndPosition(currentLesson.getCourse().getPath().getId(), currentLesson.getCourse().getPosition() + 1);
        if (nextCourse.isPresent()) {
            Optional<Lesson> firstLessonNextCourse = lessonRepository.findByCourseIdAndPosition(nextCourse.get().getId(), 1);
            if (firstLessonNextCourse.isPresent()) {
                return firstLessonNextCourse.get().getId();
            }
        }

        return null;
    }
}

