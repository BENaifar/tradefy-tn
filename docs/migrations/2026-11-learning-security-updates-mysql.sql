-- Apply this migration to an existing MySQL database before deploying this version.
ALTER TABLE learning_enrollments
    ADD COLUMN certified_at DATETIME(6) NULL;

ALTER TABLE password_reset_tokens
    ADD COLUMN created_at TIMESTAMP(6) NULL;

CREATE TABLE learning_practical_exercise_attempts (
    id BIGINT NOT NULL AUTO_INCREMENT,
    user_id BIGINT NOT NULL,
    exercise_code VARCHAR(80) NOT NULL,
    submitted_answer DECIMAL(19,6) NOT NULL,
    correct BOOLEAN NOT NULL,
    xp_awarded INT NOT NULL,
    last_attempt_at DATETIME(6) NOT NULL,
    PRIMARY KEY (id),
    CONSTRAINT uk_practical_attempt_user_exercise UNIQUE (user_id, exercise_code),
    CONSTRAINT fk_practical_attempt_user FOREIGN KEY (user_id) REFERENCES users (id) ON DELETE CASCADE,
    INDEX idx_practical_attempt_user (user_id)
);
