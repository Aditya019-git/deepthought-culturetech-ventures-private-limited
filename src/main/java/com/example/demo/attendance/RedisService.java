package com.example.demo.attendance;

import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.RedisTemplate;
import org.springframework.stereotype.Service;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

@Service
@Slf4j
public class RedisService {

    private final RedisTemplate<String, Object> redisTemplate;
    private final ObjectMapper objectMapper;
    private static final String KEY_PREFIX = "active_worker:";

    public RedisService(RedisTemplate<String, Object> redisTemplate, ObjectMapper objectMapper) {
        this.redisTemplate = redisTemplate;
        this.objectMapper = objectMapper;
    }

    public void cacheActiveWorker(ActiveWorkerDto dto) {
        try {
            String key = KEY_PREFIX + dto.getWorkerId();
            // Store active worker log with a strict 16-hour TTL safety net
            redisTemplate.opsForValue().set(key, dto, Duration.ofHours(16));
            log.info("Cached active worker {} in Redis with 16h TTL", dto.getWorkerId());
        } catch (Exception e) {
            log.error("Failed to cache active worker in Redis: {}", e.getMessage());
        }
    }

    public void removeActiveWorker(Long workerId) {
        try {
            String key = KEY_PREFIX + workerId;
            redisTemplate.delete(key);
            log.info("Removed active worker {} from Redis", workerId);
        } catch (Exception e) {
            log.error("Failed to remove active worker from Redis: {}", e.getMessage());
        }
    }

    public List<ActiveWorkerDto> getActiveWorkers() {
        try {
            Set<String> keys = redisTemplate.keys(KEY_PREFIX + "*");
            if (keys == null || keys.isEmpty()) {
                return new ArrayList<>();
            }
            List<Object> rawValues = redisTemplate.opsForValue().multiGet(keys);
            List<ActiveWorkerDto> activeWorkers = new ArrayList<>();
            if (rawValues != null) {
                for (Object value : rawValues) {
                    if (value != null) {
                        ActiveWorkerDto dto = objectMapper.convertValue(value, ActiveWorkerDto.class);
                        activeWorkers.add(dto);
                    }
                }
            }
            return activeWorkers;
        } catch (Exception e) {
            log.error("Failed to fetch active workers from Redis: {}. Degrading to DB.", e.getMessage());
            return null; // Return null so service layer triggers database fallback
        }
    }
}