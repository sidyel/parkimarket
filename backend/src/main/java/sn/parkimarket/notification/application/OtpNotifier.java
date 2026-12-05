package sn.parkimarket.notification.application;

import java.time.Duration;
import java.util.Locale;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.MessageSource;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;
import sn.parkimarket.common.error.ApiException;

/** Message portant un code à usage unique (cahier des charges 13.2). Un seul canal par envoi. */
@Slf4j
@Service
@RequiredArgsConstructor
public class OtpNotifier {

    public static final String OTP_DELIVERY_FAILED = "OTP_DELIVERY_FAILED";

    private final SmsSender sms;
    private final EmailSender email;
    private final MessageSource messages;

    public void sendBySms(String phone, String code, Duration validity) {
        deliver(() -> sms.send(phone, text("otp.sms", code, validity)));
    }

    public void sendByEmail(String address, String code, Duration validity) {
        deliver(() -> email.send(
                address,
                messages.getMessage("otp.email.subject", null, Locale.FRENCH),
                text("otp.email.body", code, validity)));
    }

    /** Envoyé à la place d'un code à qui tente de s'inscrire alors qu'un compte existe (F-CLI-01). */
    public void sendAccountNoticeBySms(String phone) {
        deliver(() -> sms.send(phone, messages.getMessage("account.exists", null, Locale.FRENCH)));
    }

    public void sendAccountNoticeByEmail(String address) {
        deliver(() -> email.send(
                address,
                messages.getMessage("account.exists.subject", null, Locale.FRENCH),
                messages.getMessage("account.exists", null, Locale.FRENCH)));
    }

    private String text(String key, String code, Duration validity) {
        return messages.getMessage(key, new Object[] {code, String.valueOf(validity.toMinutes())}, Locale.FRENCH);
    }

    private void deliver(Runnable send) {
        try {
            send.run();
        } catch (RuntimeException ex) {
            // Ni message ni trace : ils pourraient contenir le code (SEC-10).
            log.error("Échec d'envoi d'un code ({})", ex.getClass().getSimpleName());
            throw new ApiException(
                    HttpStatus.SERVICE_UNAVAILABLE,
                    OTP_DELIVERY_FAILED,
                    "Le code n'a pas pu être envoyé. Réessayez dans un instant.");
        }
    }
}
