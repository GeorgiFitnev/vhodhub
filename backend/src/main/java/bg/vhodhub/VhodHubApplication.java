package bg.vhodhub;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

@SpringBootApplication
@EnableScheduling
public class VhodHubApplication {
    public static void main(String[] args) { SpringApplication.run(VhodHubApplication.class, args); }
}
