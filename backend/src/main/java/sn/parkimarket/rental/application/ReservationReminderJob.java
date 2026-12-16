package sn.parkimarket.rental.application;

import lombok.RequiredArgsConstructor;
import net.javacrumbs.shedlock.spring.annotation.SchedulerLock;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

/** 13.2 : rappels de début et de retour. */
@Component
@RequiredArgsConstructor
@ConditionalOnProperty(name = "app.jobs.enabled", havingValue = "true", matchIfMissing = true)
class ReservationReminderJob {

    private final ReservationReminderService reminders;
    private final CommissionReminderService commissionReminders;

    @Scheduled(fixedDelayString = "${app.jobs.reminders-delay:PT10M}", initialDelayString = "PT3M")
    @SchedulerLock(name = "reservation-reminders", lockAtMostFor = "PT9M", lockAtLeastFor = "PT30S")
    void run() {
        reminders.remindStarts();
        reminders.remindReturns();
        commissionReminders.remind();
    }
}
