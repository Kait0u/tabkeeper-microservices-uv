package pl.kaitoudev.tabkeeper.service.user;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.grpc.server.port=0")
class TabkeeperUserServiceApplicationTests extends AbstractTestcontainersTest {

  @Test
  void contextLoads() {}
}
