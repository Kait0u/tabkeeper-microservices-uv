package pl.kaitoudev.tabkeeper.service.group;

import org.springframework.boot.testcontainers.service.connection.ServiceConnection;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

/** Supplies a PostgreSQL Testcontainer to Group Service database tests. */
@Testcontainers
public abstract class AbstractTestcontainersTest {
  @Container @ServiceConnection
  static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:18-alpine");
}
