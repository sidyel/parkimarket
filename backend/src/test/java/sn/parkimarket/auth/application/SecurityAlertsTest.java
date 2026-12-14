package sn.parkimarket.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import java.util.Optional;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.context.ApplicationEventPublisher;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.user.domain.User;

/** F-ADM-10 : le message de suspension dit comment joindre l'assistance. */
class SecurityAlertsTest {

    private final ContactChannels contacts = mock(ContactChannels.class);
    private final ApplicationEventPublisher events = mock(ApplicationEventPublisher.class);
    private final SettingService settings = mock(SettingService.class);
    private final SecurityAlerts alerts = new SecurityAlerts(contacts, events, settings);
    private final User user = User.register("Awa", "Diop", "+221771234567", null, "hash");

    @Test
    void fAdm10_givesTheSupportContactFromTheSettings() {
        assertThat(raised("assistance@example.sn", "+221338000000").support())
                .isEqualTo("assistance@example.sn, +221338000000");
    }

    @Test
    void fAdm10_keepsOnlyWhatIsFilledIn() {
        assertThat(raised(null, "+221338000000").support()).isEqualTo("+221338000000");
    }

    @Test
    void fAdm10_sendsWithoutContactWhenNothingIsFilledIn() {
        assertThat(raised(null, null).support()).isNull();
    }

    private SecurityAlertRaised raised(String email, String phone) {
        when(contacts.verifiedEmail(user)).thenReturn(Optional.empty());
        when(contacts.smsNumber(user)).thenReturn(Optional.of(user.getPhone()));
        when(settings.getText(SecurityAlerts.SUPPORT_EMAIL)).thenReturn(Optional.ofNullable(email));
        when(settings.getText(SecurityAlerts.SUPPORT_PHONE)).thenReturn(Optional.ofNullable(phone));
        alerts.accountSuspended(user);
        ArgumentCaptor<SecurityAlertRaised> captor = ArgumentCaptor.forClass(SecurityAlertRaised.class);
        verify(events).publishEvent(captor.capture());
        return captor.getValue();
    }
}
