-- Upgrade learning_practical_exercise_attempts created by
-- 2026-11-learning-security-updates-mysql.sql to the Learning embeddable collection.
-- Preserve each attempt and its XP, attaching it to the learner's most recent
-- enrollment. Learners with attempts but no enrollment are enrolled in the first
-- published path, matching PracticalExerciseService's fallback behavior.

SET @learning_default_path_id := (
    SELECT id
    FROM learning_paths
    WHERE status = 'PUBLISHED'
    ORDER BY id ASC
    LIMIT 1
);

INSERT INTO learning_enrollments
    (user_id, path_id, enrollment_date, status, progress)
SELECT DISTINCT
    attempts.user_id,
    @learning_default_path_id,
    CURRENT_TIMESTAMP(6),
    'IN_PROGRESS',
    0.00
FROM learning_practical_exercise_attempts attempts
LEFT JOIN learning_enrollments enrollment ON enrollment.user_id = attempts.user_id
WHERE enrollment.id IS NULL;

ALTER TABLE learning_practical_exercise_attempts
    ADD COLUMN enrollment_id BIGINT NULL,
    ADD COLUMN exercise_code_value VARCHAR(80) NULL;

UPDATE learning_practical_exercise_attempts attempts
SET attempts.enrollment_id = (
        SELECT enrollment.id
        FROM learning_enrollments enrollment
        WHERE enrollment.user_id = attempts.user_id
        ORDER BY enrollment.enrollment_date DESC, enrollment.id DESC
        LIMIT 1
    ),
    attempts.exercise_code_value = attempts.exercise_code;

ALTER TABLE learning_practical_exercise_attempts
    DROP FOREIGN KEY fk_practical_attempt_user,
    DROP INDEX uk_practical_attempt_user_exercise,
    DROP INDEX idx_practical_attempt_user,
    DROP PRIMARY KEY,
    DROP COLUMN id,
    DROP COLUMN user_id,
    MODIFY COLUMN enrollment_id BIGINT NOT NULL,
    MODIFY COLUMN exercise_code VARCHAR(255) NOT NULL,
    MODIFY COLUMN exercise_code_value VARCHAR(80) NOT NULL,
    ADD CONSTRAINT uk_practical_attempt_enrollment_exercise
        PRIMARY KEY (enrollment_id, exercise_code),
    ADD CONSTRAINT fk_practical_attempt_enrollment
        FOREIGN KEY (enrollment_id) REFERENCES learning_enrollments (id);
