package com.example.demo.overtime;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.util.List;

@Repository
public interface OvertimeEntryRepository extends JpaRepository<OvertimeEntry, Long> {

    // Fetch all overtime entries for a worker in a specific month
    List<OvertimeEntry> findByWorkerIdAndMonth(Long workerId, String month);

    // Fetch all pending overtime entries for a worker in a specific month (for settlement)
    List<OvertimeEntry> findByWorkerIdAndMonthAndSettlementStatus(Long workerId, String month, SettlementStatus status);

    // Get the sum of overtime hours recorded for a worker in a specific month (for the 60-hour cap check)
    @Query("SELECT COALESCE(SUM(o.overtimeHours), 0.0) FROM OvertimeEntry o WHERE o.worker.id = :workerId AND o.month = :month")
    Double sumOvertimeHoursByWorkerIdAndMonth(@Param("workerId") Long workerId, @Param("month") String month);
}