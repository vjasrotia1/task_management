package com.varun.taskmgmtapi;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

@SpringBootTest
@ActiveProfiles("test")
//What does @ActiveProfiles("test") do?
//It tells Spring Boot to load application-test.properties when running this test class. Your normal application will continue using the MySQL configuration.
    //TaskMgmtApiApplicationTests is a lightweight application startup test.
    //It doesn't explicitly test repositories, database queries or business operations.
class TaskMgmtApiApplicationTests {

    @Test
    void contextLoads() {
    }

}

//Final Flyway strategy
//We'll use this configuration:
//Profile	    Database	         Flyway	                                Hibernate
//Default	    Existing MySQL	     Enabled, baseline existing schema	    validate
//mysql-test	MySQL test DB	     Enabled, run migrations	            validate
//test	        H2 in-memory	     Disabled	                             create-drop
//This keeps H2 simple while ensuring the actual MySQL environments use Flyway.