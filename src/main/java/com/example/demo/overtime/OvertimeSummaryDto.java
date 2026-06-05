package com.example.demo.overtime;

import lombok.*;
import java.math.BigDecimal;
import java.util.List;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class OvertimeSummaryDto {
    private Long workerId;
    private String month;
    private Double totalOvertimeHours;
    private BigDecimal totalPayoutAmount;
    private String settlementStatus;
    private List<OvertimeBreakdownDto> entries;
}
