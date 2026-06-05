package com.example.demo.overtime;

import lombok.*;
import java.math.BigDecimal;
import java.time.LocalDate;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OvertimeBreakdownDto {
    private LocalDate date;
    private Double overtimeHours;
    private BigDecimal rateApplied;
    private BigDecimal amount;
    private String status;
}
