package com.example.demo.overtime;

import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.math.BigDecimal;
import java.util.HashMap;
import java.util.Map;

@RestController
@RequestMapping("/api/overtime")
public class OvertimeController {

    private final OvertimeService overtimeService;

    public OvertimeController(OvertimeService overtimeService) {
        this.overtimeService = overtimeService;
    }

    @GetMapping("/summary/{workerId}")
    public ResponseEntity<OvertimeSummaryDto> getOvertimeSummary(
            @PathVariable("workerId") Long workerId,
            @RequestParam("month") String month) {
        
        OvertimeSummaryDto summary = overtimeService.getOvertimeSummary(workerId, month);
        return ResponseEntity.ok(summary);
    }

    @PostMapping("/settle/{workerId}")
    public ResponseEntity<Map<String, Object>> settleOvertime(
            @PathVariable("workerId") Long workerId,
            @RequestParam("month") String month) {
        
        BigDecimal settledAmount = overtimeService.settleOvertime(workerId, month);
        
        Map<String, Object> response = new HashMap<>();
        response.put("workerId", workerId);
        response.put("month", month);
        response.put("status", "SETTLED");
        response.put("settledAmount", settledAmount);
        
        return ResponseEntity.ok(response);
    }
}
