package com.example.demo.attendance;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

@Repository
public interface AttendanceLogRepository extends JpaRepository<AttendanceLog, Long> {

    // Find active (clocked-in but not clocked-out) log for a worker
    Optional<AttendanceLog> findByWorkerIdAndClockOutTimeIsNull(Long workerId);

    // List all active logs from DB (for fallback if Redis is down)
    @EntityGraph(attributePaths = {"worker", "site"})
    @Query("SELECT al FROM AttendanceLog al WHERE al.clockOutTime IS NULL")
    List<AttendanceLog> findAllActiveFromDb();

    // Paginated history of worker logs - N+1 query resolved via @EntityGraph (LF-203)
    // Using EntityGraph forces Hibernate to perform an SQL JOIN, fetching the worker and site in one query.
    @EntityGraph(attributePaths = {"worker", "site"})
    @Query("SELECT al FROM AttendanceLog al WHERE al.worker.id = :workerId AND al.clockInTime >= :from AND al.clockInTime <= :to")
    Page<AttendanceLog> findByWorkerIdAndClockInTimeBetween(
            @Param("workerId") Long workerId,
            @Param("from") LocalDateTime from,
            @Param("to") LocalDateTime to,
            Pageable pageable
    );

    // Find any open logs that are older than 16 hours (for the daily cron job cleanup)
    @Query("SELECT al FROM AttendanceLog al WHERE al.clockOutTime IS NULL AND al.clockInTime < :threshold")
    List<AttendanceLog> findOverdueOpenLogs(@Param("threshold") LocalDateTime threshold);
}