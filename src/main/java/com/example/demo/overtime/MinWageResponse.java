package com.example.demo.overtime;

import lombok.Getter;
import lombok.Setter;
import java.math.BigDecimal;

@Getter
@Setter
public class MinWageResponse {
    private String status;
    private BigDecimal multiplier;
}
