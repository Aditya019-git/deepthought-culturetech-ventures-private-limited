package com.example.demo.overtime;

import lombok.extern.slf4j.Slf4j;
import org.springframework.scheduling.annotation.Async;
import org.springframework.stereotype.Component;
import org.springframework.transaction.event.TransactionPhase;
import org.springframework.transaction.event.TransactionalEventListener;

@Component
@Slf4j
public class OvertimeSettlementEventListener {

    @Async
    @TransactionalEventListener(phase = TransactionPhase.AFTER_COMMIT)
    public void handleOvertimeSettled(OvertimeSettledEvent event) {
        // Simulating SMS Dispatch
        log.info("--------------------------------------------------------------------------------");
        log.info("SMS DISPATCHED: Worker ID {}, Month {}, Total Settled: INR {}",
                event.getWorkerId(), event.getMonth(), event.getTotalAmount());
        log.info("Message Content: Your {} overtime settlement of INR {} has been processed successfully.",
                event.getMonth(), event.getTotalAmount());
        log.info("--------------------------------------------------------------------------------");
    }
}
