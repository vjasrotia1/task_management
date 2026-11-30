CREATE TABLE users (
                       id BIGINT NOT NULL AUTO_INCREMENT,
                       created_at DATETIME(6) NOT NULL,
                       email VARCHAR(255) NOT NULL,
                       name VARCHAR(255) NOT NULL,
                       password VARCHAR(255) NOT NULL,
                       role ENUM('ADMIN', 'USER') NOT NULL,
                       PRIMARY KEY (id),
                       UNIQUE KEY UK6dotkott2kjsp8vw4d0m25fb7 (email),
                       KEY idx_user_email (email)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;

CREATE TABLE tasks (
                       id BIGINT NOT NULL AUTO_INCREMENT,
                       created_at DATETIME(6) NOT NULL,
                       description VARCHAR(2000) DEFAULT NULL,
                       due_date DATE DEFAULT NULL,
                       status ENUM('DONE', 'IN_PROGRESS', 'TODO') NOT NULL,
                       title VARCHAR(255) NOT NULL,
                       updated_at DATETIME(6) NOT NULL,
                       assigned_user_id BIGINT DEFAULT NULL,
                       version BIGINT NOT NULL,
                       PRIMARY KEY (id),
                       KEY idx_task_status (status),
                       KEY idx_task_created_at (created_at),
                       KEY idx_task_assigned_created (assigned_user_id, created_at),
                       CONSTRAINT FK447x172gvsq2ajfbcenhtkhc8
                           FOREIGN KEY (assigned_user_id) REFERENCES users (id)
) ENGINE=InnoDB
  DEFAULT CHARSET=utf8mb4
  COLLATE=utf8mb4_0900_ai_ci;
