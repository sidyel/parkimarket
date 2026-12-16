package sn.parkimarket.rental.application;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.rental.domain.Reservation;
import sn.parkimarket.rental.infrastructure.ReservationRepository;

/** 13.2 : rappel au client la veille du début, puis quelques heures avant le retour ; une seule fois chacun. */
@Service
@RequiredArgsConstructor
@Transactional
public class ReservationReminderService {

    private static final int BATCH = 100;

    private final ReservationRepository reservations;
    private final ReservationNotices notices;
    private final SettingService settings;
    private final Clock clock;

    /** @return le nombre de rappels envoyés */
    public int remindStarts() {
        Instant now = clock.instant();
        Instant horizon = now.plus(Duration.ofHours(settings.getInt("notification.reminder_before_start_hours")));
        List<Reservation> due = reservations.dueForStartReminder(now, horizon, PageRequest.of(0, BATCH));
        due.forEach(reservation -> {
            reservation.startReminded(now);
            notices.startReminder(reservation);
        });
        return due.size();
    }

    public int remindReturns() {
        Instant now = clock.instant();
        Instant horizon = now.plus(Duration.ofHours(settings.getInt("notification.reminder_before_end_hours")));
        List<Reservation> due = reservations.dueForReturnReminder(horizon, PageRequest.of(0, BATCH));
        due.forEach(reservation -> {
            reservation.endReminded(now);
            notices.returnReminder(reservation);
        });
        return due.size();
    }
}
