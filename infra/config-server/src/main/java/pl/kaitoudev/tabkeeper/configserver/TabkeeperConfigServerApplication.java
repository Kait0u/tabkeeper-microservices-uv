package pl.kaitoudev.tabkeeper.configserver;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.config.server.EnableConfigServer;

@SpringBootApplication
@EnableConfigServer
public class TabkeeperConfigServerApplication {

  public static void main(String[] args) {
    SpringApplication.run(TabkeeperConfigServerApplication.class, args);
  }
}
