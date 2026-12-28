package com.healthcare.billing.client;
import java.util.Map;
import org.springframework.cloud.openfeign.FeignClient;
import org.springframework.web.bind.annotation.*;
@FeignClient(name="user-service")
public interface UserClient {
    @GetMapping("/internal/users/me")
    Map<String,Object> me(@RequestHeader("Authorization") String token);
    @GetMapping("/internal/directory/{id}")
    Map<String,Object> find(@PathVariable("id") Long id, @RequestHeader("X-Directory-Key") String key);
}
