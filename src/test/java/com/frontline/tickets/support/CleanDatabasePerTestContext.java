package com.frontline.tickets.support;

import org.springframework.boot.flyway.autoconfigure.FlywayMigrationStrategy;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Test-only: every Spring test context starts from an empty test database rebuilt by the
 * migrations, so each test sees exactly the starter data (events 1-2, ticket types 1-3) and fresh
 * ids. Together with {@code @DirtiesContext} on the API tests, this gives every test method the
 * clean state the in-memory application used to give. Never active outside tests: the class lives
 * in the test sources, and cleaning is only enabled in the test configuration.
 */
@Configuration
public class CleanDatabasePerTestContext {

    @Bean
    FlywayMigrationStrategy cleanThenMigrate() {
        return flyway -> {
            flyway.clean();
            flyway.migrate();
        };
    }
}
