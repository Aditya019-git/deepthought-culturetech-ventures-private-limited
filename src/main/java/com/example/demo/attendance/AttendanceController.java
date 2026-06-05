package com.example.demo.attendance;

import jakarta.validation.Valid;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/attendance")
public class AttendanceController {

    private final AttendanceService attendanceService;

    public AttendanceController(AttendanceService attendanceService) {
        this.attendanceService = attendanceService;
    }

    @PostMapping("/clock-in")
    public ResponseEntity<AttendanceLog> clockIn(@Valid @RequestBody ClockInRequest request) {
        AttendanceLog log = attendanceService.clockIn(request.getWorkerId(), request.getSiteId());
        return new ResponseEntity<>(log, HttpStatus.CREATED);
    }

    @PostMapping("/clock-out")
    public ResponseEntity<AttendanceLog> clockOut(@Valid @RequestBody ClockOutRequest request) {
        AttendanceLog log = attendanceService.clockOut(request.getWorkerId());
        return ResponseEntity.ok(log);
    }

    @GetMapping("/active")
    public ResponseEntity<List<ActiveWorkerDto>> getActiveWorkers() {
        List<ActiveWorkerDto> active = attendanceService.getActiveWorkers();
        return ResponseEntity.ok(active);
    }

    @GetMapping("/log")
    public ResponseEntity<Map<String, Object>> getAttendanceHistory(
            @RequestParam("workerId") Long workerId,
            @RequestParam("from") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate fromDate,
            @RequestParam("to") @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate toDate,
            @RequestParam(value = "page", defaultValue = "0") int page,
            @RequestParam(value = "size", defaultValue = "20") int size) {

        LocalDateTime from = fromDate.atStartOfDay();
        LocalDateTime to = toDate.atTime(23, 59, 59);

        // Enforce pagination with default sorting by clock-in time descending (LF-203)
        Pageable pageable = PageRequest.of(page, size, Sort.by("clockInTime").descending());
        Page<AttendanceLog> logPage = attendanceService.getAttendanceHistory(workerId, from, to, pageable);

        Map<String, Object> response = new HashMap<>();
        response.put("content", logPage.getContent());
        response.put("totalElements", logPage.getTotalElements());
        response.put("totalPages", logPage.getTotalPages());
        response.put("currentPage", logPage.getNumber());
        response.put("pageSize", logPage.getSize());

        return ResponseEntity.ok(response);
    }
}