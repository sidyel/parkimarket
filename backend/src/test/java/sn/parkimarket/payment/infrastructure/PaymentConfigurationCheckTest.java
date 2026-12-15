package sn.parkimarket.payment.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.Test;
import org.springframework.mock.env.MockEnvironment;

/** SEC-07 : démarrage refusé hors dev et test avec le faux agrégateur ou sans secret de webhook. */
class PaymentConfigurationCheckTest {

    private static MockEnvironment profile(String... profiles) {
        MockEnvironment environment = new MockEnvironment();
        environment.setActiveProfiles(profiles);
        return environment;
    }

    @Test
    void sec07_theMockProviderIsRefusedOutsideDevAndTest() {
        assertThatThrownBy(() -> new PaymentConfigurationCheck(profile("prod"), "mock", "secret").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("mock");
        assertThatThrownBy(() -> new PaymentConfigurationCheck(profile(), "MOCK", "secret").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void sec07_aMissingWebhookSecretIsRefusedOutsideDevAndTest() {
        assertThatThrownBy(() -> new PaymentConfigurationCheck(profile("prod"), "paydunya", "").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("PAYMENT_WEBHOOK_SECRET");
        assertThatThrownBy(() -> new PaymentConfigurationCheck(profile("prod"), "paydunya", "  ").afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class);
        assertThatThrownBy(() -> new PaymentConfigurationCheck(profile("prod"), "paydunya", null).afterPropertiesSet())
                .isInstanceOf(IllegalStateException.class);
    }

    @Test
    void aRealProviderWithASecretStartsAnywhere() {
        assertThatCode(() -> new PaymentConfigurationCheck(profile("prod"), "paydunya", "secret").afterPropertiesSet())
                .doesNotThrowAnyException();
    }

    @Test
    void devAndTestKeepTheMockAndNeedNoSecret() {
        assertThatCode(() -> new PaymentConfigurationCheck(profile("dev"), "mock", "").afterPropertiesSet())
                .doesNotThrowAnyException();
        assertThatCode(() -> new PaymentConfigurationCheck(profile("test"), "mock", null).afterPropertiesSet())
                .doesNotThrowAnyException();
        assertThat(profile("dev").getActiveProfiles()).containsExactly("dev");
    }
}
