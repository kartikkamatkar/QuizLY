package com.quizly.quizservice.config;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

@Component
public class DatabaseSeeder implements CommandLineRunner {

    private static final Logger log = LoggerFactory.getLogger(DatabaseSeeder.class);

    @Override
    public void run(String... args) {
        log.info("DatabaseSeeder is active. Quizzes can be created via the Admin panel.");
    }
}
