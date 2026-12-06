package pl.kaitoudev.tabkeeper.service.user;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;

/** Supplies one PostgreSQL Testcontainer to all User Service tests in the test JVM. */
@Slf4j
@ActiveProfiles("test")
public abstract class AbstractTestcontainersTest {
  @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18-alpine");

  static {
    log.info(
        "Starting PostgreSQL Testcontainer for User Service tests using image {}",
        POSTGRES.getDockerImageName());
    POSTGRES.start();
    log.info(
        "Started PostgreSQL Testcontainer for User Service tests: containerId={}, jdbcUrl={}",
        POSTGRES.getContainerId(),
        POSTGRES.getJdbcUrl());
  }
}
