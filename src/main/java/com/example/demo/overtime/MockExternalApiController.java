package com.example.demo.overtime;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/mock")
public class MockExternalApiController {

    @GetMapping("/min-wage")
    public ResponseEntity<Map<String, Object>> getMinWageRates() throws InterruptedException {
        // Simulate a slow network response of 3 seconds
        Thread.sleep(3000);
        
        Map<String, Object> response = new HashMap<>();
        response.put("status", "SUCCESS");
        response.put("multiplier", new BigDecimal("1.00")); // Base multiplier of 1.0x
        return ResponseEntity.ok(response);
    }
}
