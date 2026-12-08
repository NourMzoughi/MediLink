package tn.esprit.donsang;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.cloud.openfeign.EnableFeignClients;

@SpringBootApplication
@EnableFeignClients
public class DonSangServiceApplication {
    public static void main(String[] args) {
        SpringApplication.run(DonSangServiceApplication.class, args);
    }
}
