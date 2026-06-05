package com.example.demo.overtime;

import com.example.demo.attendance.AttendanceLog;
import com.example.demo.exception.BadRequestException;
import com.example.demo.exception.ConflictException;
import com.example.demo.exception.ResourceNotFoundException;
import com.example.demo.worker.Worker;
import com.example.demo.worker.WorkerRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.client.RestTemplate;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDate;
import java.time.YearMonth;
import java.util.List;
import java.util.stream.Collectors;

@Service
@Slf4j
public class OvertimeService {

    private final OvertimeEntryRepository overtimeEntryRepository;
    private final WorkerRepository workerRepository;
    private final RestTemplate restTemplate;
    private final ApplicationEventPublisher eventPublisher;

    public OvertimeService(OvertimeEntryRepository overtimeEntryRepository,
                           WorkerRepository workerRepository,
                           RestTemplate restTemplate,
                           ApplicationEventPublisher eventPublisher) {
        this.overtimeEntryRepository = overtimeEntryRepository;
        this.workerRepository = workerRepository;
        this.restTemplate = restTemplate;
        this.eventPublisher = eventPublisher;
    }

    @Transactional
    public void createOvertimeEntry(AttendanceLog attendanceLog) {
        Worker worker = attendanceLog.getWorker();
        LocalDate date = attendanceLog.getClockInTime().toLocalDate();
        String month = date.toString().substring(0, 7); // "YYYY-MM"

        double rawOvertimeHours = attendanceLog.getOvertimeHours();
        if (rawOvertimeHours <= 0) return;

        // Check monthly overtime hours cap (60 hours)
        double currentMonthlyHours = overtimeEntryRepository.sumOvertimeHoursByWorkerIdAndMonth(worker.getId(), month);
        if (currentMonthlyHours >= 60.0) {
            log.warn("Worker {} has reached the 60-hour monthly overtime cap. Skipping entry.", worker.getId());
            return;
        }

        double allowedHours = 60.0 - currentMonthlyHours;
        double overtimeHours = Math.min(rawOvertimeHours, allowedHours);
        if (overtimeHours <= 0) return;

        // Calculate wage and rates
        BigDecimal dailyWage = worker.getDailyWageRate();
        BigDecimal hourlyRate = dailyWage.divide(new BigDecimal("8.0"), 2, RoundingMode.HALF_UP);

        // Overtime multiplier: 1.5x first 2 hours, 2.0x beyond
        BigDecimal amount = BigDecimal.ZERO;
        BigDecimal multiplier = new BigDecimal("1.5");
        
        if (overtimeHours <= 2.0) {
            amount = hourlyRate.multiply(new BigDecimal(overtimeHours)).multiply(multiplier);
        } else {
            BigDecimal firstTwoHoursPay = hourlyRate.multiply(new BigDecimal("2.0")).multiply(multiplier);
            BigDecimal remainingHours = new BigDecimal(overtimeHours - 2.0);
            BigDecimal remainingHoursPay = hourlyRate.multiply(remainingHours).multiply(new BigDecimal("2.0"));
            amount = firstTwoHoursPay.add(remainingHoursPay);
        }

        OvertimeEntry entry = OvertimeEntry.builder()
                .worker(worker)
                .attendance(attendanceLog)
                .date(date)
                .overtimeHours(overtimeHours)
                .overtimeRateApplied(hourlyRate)
                .amount(amount.setScale(2, RoundingMode.HALF_UP))
                .settlementStatus(SettlementStatus.PENDING)
                .month(month)
                .build();

        overtimeEntryRepository.save(entry);
        log.info("Created OvertimeEntry for worker {} on date {}. Hours: {}, Amount: {}", 
                worker.getId(), date, overtimeHours, amount);
    }

    // Resolves LF-205: Fetch external API outside transaction boundary
    public OvertimeSummaryDto getOvertimeSummary(Long workerId, String month) {
        // 1. Fetch external government rates multiplier OUTSIDE transaction (LF-205)
        BigDecimal multiplier = fetchMinWageMultiplier();

        // 2. Perform DB operations in separate transaction or non-transaction block
        return getSummaryFromDb(workerId, month, multiplier);
    }

    private BigDecimal fetchMinWageMultiplier() {
        String url = "http://localhost:8080/api/mock/min-wage";
        try {
            log.info("Fetching minimum wage multiplier from external government API...");
            MinWageResponse response = restTemplate.getForObject(url, MinWageResponse.class);
            if (response != null && response.getMultiplier() != null) {
                return response.getMultiplier();
            }
        } catch (Exception e) {
            log.error("External Gov API call failed: {}. Falling back to default multiplier 1.0.", e.getMessage());
        }
        return new BigDecimal("1.00"); // Fallback
    }

    @Transactional(readOnly = true)
    public OvertimeSummaryDto getSummaryFromDb(Long workerId, String month, BigDecimal externalMultiplier) {
        Worker worker = workerRepository.findById(workerId)
                .orElseThrow(() -> new ResourceNotFoundException("Worker not found with ID: " + workerId));

        List<OvertimeEntry> entries = overtimeEntryRepository.findByWorkerIdAndMonth(workerId, month);

        double totalHours = 0.0;
        BigDecimal totalAmount = BigDecimal.ZERO;
        boolean allSettled = !entries.isEmpty();

        for (OvertimeEntry entry : entries) {
            totalHours += entry.getOvertimeHours();
            // Apply external government API multiplier to final summary calculation
            BigDecimal adjustedAmount = entry.getAmount().multiply(externalMultiplier);
            totalAmount = totalAmount.add(adjustedAmount);

            if (entry.getSettlementStatus() != SettlementStatus.SETTLED) {
                allSettled = false;
            }
        }

        String settlementStatus = entries.isEmpty() ? "NONE" : (allSettled ? "SETTLED" : "PENDING");

        List<OvertimeBreakdownDto> breakdown = entries.stream()
                .map(e -> OvertimeBreakdownDto.builder()
                        .date(e.getDate())
                        .overtimeHours(e.getOvertimeHours())
                        .rateApplied(e.getOvertimeRateApplied())
                        .amount(e.getAmount().multiply(externalMultiplier).setScale(2, RoundingMode.HALF_UP))
                        .status(e.getSettlementStatus().name())
                        .build())
                .collect(Collectors.toList());

        return OvertimeSummaryDto.builder()
                .workerId(worker.getId())
                .month(month)
                .totalOvertimeHours(totalHours)
                .totalPayoutAmount(totalAmount.setScale(2, RoundingMode.HALF_UP))
                .settlementStatus(settlementStatus)
                .entries(breakdown)
                .build();
    }

    @Transactional
    public BigDecimal settleOvertime(Long workerId, String month) {
        // Enforce: Cannot settle current month (LF-204)
        String currentMonthStr = YearMonth.now().toString(); // "YYYY-MM"
        if (month.equals(currentMonthStr)) {
            throw new BadRequestException("INVALID_SETTLEMENT_MONTH", "Cannot settle active overtime entries for the current month");
        }

        if (!workerRepository.existsById(workerId)) {
            throw new ResourceNotFoundException("Worker not found with ID: " + workerId);
        }

        List<OvertimeEntry> entries = overtimeEntryRepository.findByWorkerIdAndMonthAndSettlementStatus(
                workerId, month, SettlementStatus.PENDING);

        if (entries.isEmpty()) {
            // Check if they are already settled or if there are no entries at all
            List<OvertimeEntry> allEntries = overtimeEntryRepository.findByWorkerIdAndMonth(workerId, month);
            if (allEntries.isEmpty()) {
                throw new ResourceNotFoundException("No overtime entries found for month: " + month);
            } else {
                throw new ConflictException("ALREADY_SETTLED", "Overtime is already settled for worker " + workerId + " in " + month);
            }
        }

        BigDecimal totalSettledAmount = BigDecimal.ZERO;
        for (OvertimeEntry entry : entries) {
            entry.setSettlementStatus(SettlementStatus.SETTLED);
            totalSettledAmount = totalSettledAmount.add(entry.getAmount());
        }

        overtimeEntryRepository.saveAll(entries);
        log.info("Atomically settled {} overtime entries for worker {}, month {}. Total: {}", 
                entries.size(), workerId, month, totalSettledAmount);

        // Publish event for asynchronous transactional SMS dispatch (LF-204)
        eventPublisher.publishEvent(new OvertimeSettledEvent(this, workerId, month, totalSettledAmount));

        return totalSettledAmount;
    }
}
