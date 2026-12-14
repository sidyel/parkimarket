package sn.parkimarket.notification.infrastructure;

import java.util.UUID;
import org.springframework.data.jpa.repository.JpaRepository;
import sn.parkimarket.notification.domain.Notification;

public interface NotificationRepository extends JpaRepository<Notification, UUID> {}
