package com.dmplus.moteurcomptable;

import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.context.annotation.Bean;
import org.testcontainers.postgresql.PostgreSQLContainer;

/**
 * Les tests tournent sur un vrai PostgreSQL (Docker), comme en production :
 * le script du lead utilise GiST et daterange, que H2 ne connaît pas.
 */
@TestConfiguration(proxyBeanMethods = false)
public class PostgresDeTest {

    @Bean
    @ServiceConnection
    PostgreSQLContainer postgres() {
        return new PostgreSQLContainer("postgres:17-alpine");
    }
}
