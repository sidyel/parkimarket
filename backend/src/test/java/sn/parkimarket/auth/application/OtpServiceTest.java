package sn.parkimarket.auth.application;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.crypto.password.PasswordEncoder;
import sn.parkimarket.admin.application.SettingService;
import sn.parkimarket.auth.domain.OtpChannel;
import sn.parkimarket.auth.domain.OtpCode;
import sn.parkimarket.auth.domain.OtpPurpose;
import sn.parkimarket.auth.infrastructure.OtpCodeRepository;
import sn.parkimarket.common.error.ApiException;

class OtpServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-05T10:00:00Z");
    private static final String PHONE = "+221771234567";

    private final OtpCodeRepository codes = mock(OtpCodeRepository.class);
    private final SettingService settings = mock(SettingService.class);
    private final PasswordEncoder encoder = mock(PasswordEncoder.class);
    private final CodeDelivery delivery = mock(CodeDelivery.class);
    private static final String ADDRESS = "192.0.2.10";

    private final OtpService service = new OtpService(codes, settings, encoder, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void defaults() {
        when(settings.getInt(OtpService.LENGTH)).thenReturn(6);
        when(settings.getInt(OtpService.VALIDITY_MINUTES)).thenReturn(10);
        when(settings.getInt(OtpService.MAX_ATTEMPTS)).thenReturn(5);
        when(settings.getInt(OtpService.MAX_SENDS_PER_ADDRESS)).thenReturn(3);
        when(settings.getInt(OtpService.MAX_SENDS_PER_TARGET)).thenReturn(10);
        when(encoder.encode(anyString())).thenReturn("haché");
        when(codes.findBySubjectIdAndPurposeAndConsumedAtIsNull(any(), any())).thenReturn(List.of());
    }

    @Test
    void sec05_deliversSixDigitsAndStoresOnlyTheHash() {
        Instant expiresAt = issue();

        ArgumentCaptor<String> sent = ArgumentCaptor.forClass(String.class);
        verify(delivery).deliver(sent.capture(), eq(Duration.ofMinutes(10)));
        assertThat(sent.getValue()).matches("[0-9]{6}");
        ArgumentCaptor<OtpCode> stored = ArgumentCaptor.forClass(OtpCode.class);
        verify(codes).save(stored.capture());
        assertThat(stored.getValue().getCodeHash()).isEqualTo("haché");
        assertThat(expiresAt).isEqualTo(NOW.plus(Duration.ofMinutes(10)));
    }

    @Test
    void sec04_refusesAFourthCodeFromTheSameAddressWithinTheHour() {
        when(codes.countByTargetAndSenderIpAndCreatedAtAfter(PHONE, ADDRESS, NOW.minus(Duration.ofHours(1))))
                .thenReturn(3L);

        assertRateLimited();
    }

    @Test
    void sec04_refusesAnEleventhCodeForTheSameRecipientWithinTheHour() {
        when(codes.countByTargetAndCreatedAtAfter(PHONE, NOW.minus(Duration.ofHours(1))))
                .thenReturn(10L);

        assertRateLimited();
    }

    private void assertRateLimited() {
        assertThatThrownBy(this::issue).isInstanceOfSatisfying(ApiException.class, ex -> {
            assertThat(ex.getCode()).isEqualTo(OtpService.OTP_RATE_LIMITED);
            assertThat(ex.getStatus().value()).isEqualTo(429);
        });
        verify(codes, never()).save(any());
        verifyNoInteractions(delivery);
    }

    private Instant issue() {
        return service.issue(UUID.randomUUID(), PHONE, ADDRESS, OtpChannel.SMS, OtpPurpose.INSCRIPTION, delivery);
    }

    @Test
    void sec05_refusesWhenNoCodeIsPending() {
        assertThatThrownBy(() -> service.verify(UUID.randomUUID(), OtpPurpose.INSCRIPTION, "123456"))
                .isInstanceOfSatisfying(
                        OtpException.class, ex -> assertThat(ex.getCode()).isEqualTo(OtpException.OTP_INVALID));
    }
}
