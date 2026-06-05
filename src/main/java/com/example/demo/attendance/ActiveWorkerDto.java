package com.example.demo.attendance;

import lombok.*;
import java.io.Serializable;
import java.time.LocalDateTime;

@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ActiveWorkerDto implements Serializable {
    private Long workerId;
    private String workerName;
    private String designation;
    private Long siteId;
    private String siteName;
    private LocalDateTime clockInTime;
}