package pl.kaitoudev.tabkeeper.service.expense;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(
    properties = {
      "eureka.client.enabled=false",
      "spring.cloud.discovery.enabled=false",
      "spring.grpc.server.port=0"
    })
class TabkeeperExpenseServiceApplicationTests extends AbstractTestcontainersTest {

  @Test
  void contextLoads() {}
}
