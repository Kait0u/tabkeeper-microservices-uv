package pl.kaitoudev.tabkeeper.service.group;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = "spring.grpc.server.port=0")
class TabkeeperGroupServiceApplicationTests extends AbstractTestcontainersTest {

  @Test
  void contextLoads() {}
}
