package com.example.demo.config;

import com.example.demo.site.Site;
import com.example.demo.site.SiteRepository;
import com.example.demo.worker.Designation;
import com.example.demo.worker.Worker;
import com.example.demo.worker.WorkerRepository;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;
import java.math.BigDecimal;
import java.util.List;

@Component
@Slf4j
public class DataSeeder implements CommandLineRunner {

    private final WorkerRepository workerRepository;
    private final SiteRepository siteRepository;

    public DataSeeder(WorkerRepository workerRepository, SiteRepository siteRepository) {
        this.workerRepository = workerRepository;
        this.siteRepository = siteRepository;
    }

    @Override
    public void run(String... args) {
        if (siteRepository.count() == 0) {
            log.info("Seeding Site data...");
            Site site1 = Site.builder().siteName("Greenfield Phase 2").location("Sector 62, Noida").active(true).build();
            Site site2 = Site.builder().siteName("Metro Plaza Project").location("Indiranagar, Bangalore").active(true).build();
            siteRepository.saveAll(List.of(site1, site2));
        }

        if (workerRepository.count() == 0) {
            log.info("Seeding Worker data...");
            Worker w1 = Worker.builder().name("Ramesh Kumar").phone("9876543210").designation(Designation.MASON).dailyWageRate(new BigDecimal("800.00")).active(true).build();
            Worker w2 = Worker.builder().name("Suresh Singh").phone("9876543211").designation(Designation.ELECTRICIAN).dailyWageRate(new BigDecimal("900.00")).active(true).build();
            Worker w3 = Worker.builder().name("Amit Sharma").phone("9876543212").designation(Designation.HELPER).dailyWageRate(new BigDecimal("500.00")).active(true).build();
            workerRepository.saveAll(List.of(w1, w2, w3));
        }
    }
}
