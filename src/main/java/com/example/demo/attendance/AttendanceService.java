package com.example.demo.attendance;

import com.example.demo.exception.BadRequestException;
import com.example.demo.exception.ConflictException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.overtime.OvertimeService;
import com.example.demo.site.Site;
import com.example.demo.site.SiteRepository;
import com.example.demo.worker.Worker;
import com.example.demo.worker.WorkerRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Slf4j
public class AttendanceService {

    private final AttendanceLogRepository attendanceLogRepository;
    private final WorkerRepository workerRepository;
    private final SiteRepository siteRepository;
    private final RedisService redisService;
    private final OvertimeService overtimeService;

    // Use @Lazy on OvertimeService to avoid circular dependency
    public AttendanceService(AttendanceLogRepository attendanceLogRepository,
                             WorkerRepository workerRepository,
                             SiteRepository siteRepository,
                             RedisService redisService,
                             @Lazy OvertimeService overtimeService) {
        this.attendanceLogRepository = attendanceLogRepository;
        this.workerRepository = workerRepository;
        this.siteRepository = siteRepository;
        this.redisService = redisService;
        this.overtimeService = overtimeService;
    }

    @Transactional
    public AttendanceLog clockIn(Long workerId, Long siteId) {
        LocalDateTime now = LocalDateTime.now();

        Worker worker = workerRepository.findById(workerId)
                .orElseThrow(() -> new ResourceNotFoundException("Worker not found with ID: " + workerId));
        if (!worker.isActive()) {
            throw new BadRequestException("INACTIVE_WORKER", "Worker is inactive and cannot clock in");
        }

        Site site = siteRepository.findById(siteId)
                .orElseThrow(() -> new ResourceNotFoundException("Site not found with ID: " + siteId));
        if (!site.isActive()) {
            throw new BadRequestException("INACTIVE_SITE", "Site is inactive and cannot be clocked in");
        }

        // Lazy check: Auto-flag and close previous open logs older than 16 hours
        Optional<AttendanceLog> existingLogOpt = attendanceLogRepository.findByWorkerIdAndClockOutTimeIsNull(workerId);
        if (existingLogOpt.isPresent()) {
            AttendanceLog existingLog = existingLogOpt.get();
            double durationHrs = Duration.between(existingLog.getClockInTime(), now).toMinutes() / 60.0;
            if (durationHrs > 16.0) {
                // Auto-flag and close the old log
                existingLog.setClockOutTime(existingLog.getClockInTime().plusHours(16));
                existingLog.setTotalHoursWorked(16.0);
                existingLog.setOvertimeHours(8.0); // 16 - 8 = 8 overtime
                existingLog.setFlagged(true);
                attendanceLogRepository.save(existingLog);
                redisService.removeActiveWorker(workerId);
                log.warn("Auto-closed and flagged overdue open attendance log for worker {}", workerId);

                // Add overtime entry for that 16-hour shift (lazy)
                overtimeService.createOvertimeEntry(existingLog);
            } else {
                throw new ConflictException("DUPLICATE_CLOCK_IN", "Worker is already clocked in at Site: " + existingLog.getSite().getSiteName());
            }
        }

        // Create new AttendanceLog
        AttendanceLog newLog = AttendanceLog.builder()
                .worker(worker)
                .site(site)
                .clockInTime(now)
                .flagged(false)
                .build();

        AttendanceLog savedLog = attendanceLogRepository.save(newLog);

        // Cache active worker in Redis
        ActiveWorkerDto cacheDto = ActiveWorkerDto.builder()
                .workerId(worker.getId())
                .workerName(worker.getName())
                .designation(worker.getDesignation().name())
                .siteId(site.getId())
                .siteName(site.getSiteName())
                .clockInTime(now)
                .build();
        redisService.cacheActiveWorker(cacheDto);

        return savedLog;
    }

    @Transactional
    public AttendanceLog clockOut(Long workerId) {
        LocalDateTime now = LocalDateTime.now();

        AttendanceLog logRecord = attendanceLogRepository.findByWorkerIdAndClockOutTimeIsNull(workerId)
                .orElseThrow(() -> new BadRequestException("NOT_CLOCKED_IN", "Worker is not currently clocked in"));

        double duration = Duration.between(logRecord.getClockInTime(), now).toMinutes() / 60.0;
        logRecord.setClockOutTime(now);
        logRecord.setTotalHoursWorked(duration);

        // If shift exceeds 16 hours, auto-flag for review
        if (duration > 16.0) {
            logRecord.setFlagged(true);
        }

        // Overtime Hours Calculation (Standard shift = 8 hours)
        double overtimeHours = 0.0;
        if (duration > 8.0) {
            overtimeHours = duration - 8.0;
        }
        logRecord.setOvertimeHours(overtimeHours);

        AttendanceLog savedLog = attendanceLogRepository.save(logRecord);

        // Remove active worker cache
        redisService.removeActiveWorker(workerId);

        // Process overtime payout entry if worker did overtime
        if (overtimeHours > 0.0) {
            overtimeService.createOvertimeEntry(savedLog);
        }

        return savedLog;
    }

    // Served from Redis, with DB fallback (LF-202)
    public List<ActiveWorkerDto> getActiveWorkers() {
        List<ActiveWorkerDto> cached = redisService.getActiveWorkers();
        if (cached != null) {
            return cached;
        }

        // If Redis failed (returned null), fetch active logs from Database
        log.info("Degrading to Database for active workers list...");
        List<AttendanceLog> activeDbLogs = attendanceLogRepository.findAllActiveFromDb();
        return activeDbLogs.stream()
                .map(al -> ActiveWorkerDto.builder()
                        .workerId(al.getWorker().getId())
                        .workerName(al.getWorker().getName())
                        .designation(al.getWorker().getDesignation().name())
                        .siteId(al.getSite().getId())
                        .siteName(al.getSite().getSiteName())
                        .clockInTime(al.getClockInTime())
                        .build())
                .collect(Collectors.toList());
    }

    public Page<AttendanceLog> getAttendanceHistory(Long workerId, LocalDateTime from, LocalDateTime to, Pageable pageable) {
        // Enforce Worker exists check
        if (!workerRepository.existsById(workerId)) {
            throw new ResourceNotFoundException("Worker not found with ID: " + workerId);
        }
        return attendanceLogRepository.findByWorkerIdAndClockInTimeBetween(workerId, from, to, pageable);
    }

    // Cron job running every hour to close and flag shifts exceeding 16 hours
    @Scheduled(cron = "0 0 * * * *")
    @Transactional
    public void sweepOverdueShifts() {
        LocalDateTime threshold = LocalDateTime.now().minusHours(16);
        List<AttendanceLog> overdueLogs = attendanceLogRepository.findOverdueOpenLogs(threshold);
        log.info("Running overdue shifts sweep. Found {} open logs exceeding 16 hours.", overdueLogs.size());

        for (AttendanceLog openLog : overdueLogs) {
            openLog.setClockOutTime(openLog.getClockInTime().plusHours(16));
            openLog.setTotalHoursWorked(16.0);
            openLog.setOvertimeHours(8.0);
            openLog.setFlagged(true);
            attendanceLogRepository.save(openLog);
            redisService.removeActiveWorker(openLog.getWorker().getId());

            // Generate overtime entry for the auto-closed shift
            overtimeService.createOvertimeEntry(openLog);
        }
    }
}