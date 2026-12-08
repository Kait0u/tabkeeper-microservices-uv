package pl.kaitoudev.tabkeeper.service.expense;

import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.springframework.test.context.ActiveProfiles;
import org.testcontainers.containers.PostgreSQLContainer;

/** Supplies one PostgreSQL Testcontainer to all Expense Service tests in the test JVM. */
@Slf4j
@ActiveProfiles("test")
public abstract class AbstractTestcontainersTest {
  @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18-alpine");

  static {
    log.info(
        "Starting PostgreSQL Testcontainer for Expense Service tests using image {}",
        POSTGRES.getDockerImageName());
    POSTGRES.start();
    log.info(
        "Started PostgreSQL Testcontainer for Expense Service tests: containerId={}, jdbcUrl={}",
        POSTGRES.getContainerId(),
        POSTGRES.getJdbcUrl());
  }
}
