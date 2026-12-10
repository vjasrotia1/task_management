# Task Management API

A secure, RESTful Task Management API built using **Java 17 and Spring Boot**. The application provides JWT-based authentication, role-based authorization, task management, pagination, optimistic locking, database migrations, and centralized exception handling.

## Features

- User registration and login using JWT authentication.
- Password hashing using BCrypt.
- Role-based access control with `ADMIN` and `USER` roles.
- Create, retrieve, update, and delete tasks.
- Task status management: `TODO`, `IN_PROGRESS`, and `DONE`.
- Task priority management.
- User-specific task retrieval.
- Admin access to all tasks with pagination and sorting.
- Task ownership validation.
- Optimistic locking to prevent conflicting concurrent updates.
- Redis-based caching support for local development.
- Database versioning using Flyway.
- Centralized exception handling and consistent error responses.
- API documentation using Swagger UI.
- Health monitoring using Spring Boot Actuator.
- Automated testing and CI using GitHub Actions.
- Protection against demoting the last ADMIN user.

## Technology Stack

| Category | Technology |
|---|---|
| Language | Java 17 |
| Framework | Spring Boot 4.1.1 |
| Build Tool | Maven |
| Security | Spring Security, JWT |
| Password Hashing | BCrypt |
| Database | MySQL |
| Database Migration | Flyway |
| Caching | Redis |
| Testing | JUnit, Spring Boot Test |
| API Documentation | SpringDoc / Swagger UI |
| Monitoring | Spring Boot Actuator |
| Containerization | Docker |
| Cloud Deployment | AWS ECS Fargate, Amazon RDS |
| CI/CD | GitHub Actions |

## Architecture Overview

The application follows a layered architecture:

```text
Client
  |
  v
REST Controllers
  |
  v
Service Layer
  |
  v
Repository Layer
  |
  v
MySQL Database

Cross-cutting components:
- Spring Security and JWT
- Global Exception Handling
- Redis Caching
- Flyway Database Migrations
```

### Security

- Stateless authentication using JWT.
- BCrypt password hashing.
- Role-based authorization.
- Protected endpoints require a valid JWT.
- Users can access their own tasks.
- Administrative operations are restricted to authorized administrators.
- JWT secrets and configuration are supplied through environment variables.

## Task Statuses

| Status | Description |
|---|---|
| TODO | Task not yet started |
| IN_PROGRESS | Task currently being worked on |
| DONE | Task completed |

## API Endpoints

Base path: `/api`

### Authentication

| Method | Endpoint | Description | Access |
|---|---|---|---|
| POST | `/auth/register` | Register a user | Public |
| POST | `/auth/login` | Authenticate a user | Public |

### Tasks

| Method | Endpoint | Description | Access |
|---|---|---|---|
| POST | `/tasks` | Create a task | Authenticated |
| GET | `/tasks/my` | Retrieve own tasks | USER / ADMIN |
| GET | `/tasks` | Retrieve paginated tasks | ADMIN |
| GET | `/tasks/{taskId}` | Retrieve a task | Authorized owner / ADMIN |
| PATCH | `/tasks/{taskId}` | Update a task | Authorized owner / ADMIN |
| PATCH | `/tasks/{taskId}/status` | Update task status | Authorized owner / ADMIN |
| PATCH | `/tasks/{taskId}/assign/{userId}` | Assign a task to a user | ADMIN only |
| DELETE | `/tasks/{taskId}` | Delete a task | ADMIN only |
| GET | `/tasks/user/{userId}` | Retrieve paginated tasks for a specific user | Own tasks (USER) / Any user (ADMIN) |

### User Administration

| Method | Endpoint | Description | Access |
|---|---|---|---|
| PATCH | `/users/role/{userId}` | Update a user's role | ADMIN only |

Protected endpoints require the JWT in the request header:

```http
Authorization: Bearer <JWT_TOKEN>
```

## Database Management

MySQL is used as the primary relational database.

Flyway manages database schema changes through versioned migration scripts.

Current migration history:

- `V1` – Initial database schema.
- `V2` – Added task priority.
- `V3` – Added optimistic locking version column.

Hibernate schema validation is used to verify the database schema against the application entities.

## Prerequisites

Install the following before running the application:

- Java 17 or later.
- Docker Desktop.
- MySQL.
- Redis (if using the caching configuration).
- Git.

## Running Locally

### 1. Clone the repository

```bash
git clone https://github.com/vjasrotia1/task_management.git
cd task_management/task-mgmt-api
```

### 2. Configure environment variables

Configure the required database and JWT settings in your IDE run configuration or shell environment.

Example:

```bash
export DB_URL=jdbc:mysql://localhost:3306/task_mgmt_api_db
export DB_USERNAME=your_database_username
export DB_PASSWORD=your_database_password

export JWT_SECRET=your_base64_encoded_jwt_secret
export JWT_EXPIRATION=86400000
```

Use your own credentials. Never commit passwords, JWT secrets, or other sensitive values to Git.

### 3. Start the application

```bash
./mvnw spring-boot:run
```

The API will start on the configured application port (8080 by default).

Flyway applies pending database migrations during application startup.

### 4. Access API documentation

Swagger UI:

```text
http://localhost:8080/swagger-ui/index.html
```

Health endpoint:

```text
http://localhost:8080/actuator/health
```

## Running Tests

Execute the complete Maven verification lifecycle:

```bash
./mvnw clean verify
```

The test suite covers application functionality, authentication and authorization, task operations, and important concurrency and security scenarios.

## CI/CD

GitHub Actions automatically runs the backend build and verification workflow when changes are pushed to the configured branch or submitted through pull requests.

This helps identify build and test failures before changes are integrated.

## AWS Deployment

The application has been deployed using AWS services:

- **Amazon ECS Fargate** – Runs the containerized Spring Boot application.
- **Amazon ECR** – Stores Docker images.
- **Amazon RDS for MySQL** – Managed relational database.
- **AWS Secrets Manager** – Stores sensitive application configuration.
  
Redis caching is disabled in the current AWS deployment configuration.
The RDS database is kept private and accessed by the application through the configured AWS network and security groups.

## Future Improvements

- Stable production API domain and HTTPS configuration.
- Production-grade monitoring and logging.
- Additional API integration and performance tests.
- Further infrastructure automation.
## Frontend Application

The React frontend for this project is available here:

https://github.com/vjasrotia1/task-mgmt-frontend

Live application:

https://task-mgmt-frontend.pages.dev/
## Author

Developed as a backend engineering project to demonstrate Java, Spring Boot, REST API development, application security, database management, automated testing, and cloud deployment.
