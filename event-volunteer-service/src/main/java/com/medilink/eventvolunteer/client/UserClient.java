package com.medilink.eventvolunteer.client;

import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;

@FeignClient(name = "user-service", configuration = {DemoFeignConfig.class, UserBearerConfig.class})
public interface UserClient {

    @GetMapping("/internal/users/me")
    IdentitySummary me();

    @GetMapping("/internal/users/{id}")
    UserSummary findById(@PathVariable("id") long id);
}
