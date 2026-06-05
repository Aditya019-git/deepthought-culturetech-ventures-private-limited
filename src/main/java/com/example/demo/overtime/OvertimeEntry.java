package com.example.demo.overtime;

import com.example.demo.attendance.AttendanceLog;
import com.example.demo.worker.Worker;
import jakarta.persistence.*;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Entity
@Table(name = "overtime_entries", indexes = {
        @Index(name = "idx_overtime_worker_month", columnList = "worker_id, month"),
        @Index(name = "idx_overtime_attendance", columnList = "attendance_id")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
@ToString
public class OvertimeEntry {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @NotNull(message = "Worker reference is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "worker_id", nullable = false)
    @ToString.Exclude
    private Worker worker;

    @NotNull(message = "Attendance log reference is required")
    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "attendance_id", nullable = false)
    @ToString.Exclude
    private AttendanceLog attendance;

    @NotNull(message = "Overtime date is required")
    @Column(nullable = false)
    private LocalDate date;

    @NotNull(message = "Overtime hours is required")
    @Column(name = "overtime_hours", nullable = false)
    private Double overtimeHours;

    @NotNull(message = "Overtime rate applied is required")
    @Column(name = "overtime_rate_applied", nullable = false)
    private BigDecimal overtimeRateApplied;

    @NotNull(message = "Amount is required")
    @Column(nullable = false)
    private BigDecimal amount;

    @NotNull(message = "Settlement status is required")
    @Enumerated(EnumType.STRING)
    @Column(name = "settlement_status", nullable = false)
    private SettlementStatus settlementStatus;

    @NotBlank(message = "Month identifier (YYYY-MM) is required")
    @Column(nullable = false, length = 7)
    private String month; // E.g., "2026-05"
}