package sn.parkimarket.admin.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import sn.parkimarket.admin.domain.Feature;

class ImplementedFeaturesTest {

    private final ImplementedFeatures implemented = new ImplementedFeatures();

    @Test
    void feature_launchStateKeepsTheFutureModulesClosed() {
        assertThat(implemented.isImplemented(Feature.SUBSCRIPTIONS)).isFalse();
        assertThat(implemented.isImplemented(Feature.PROMOTIONS)).isFalse();
        assertThat(implemented.isImplemented(Feature.TENDERS)).isFalse();
        assertThat(implemented.isImplemented(Feature.IMPORTS)).isFalse();
        assertThat(implemented.isImplemented(Feature.PAYMENT_SECURE)).isTrue();
        assertThat(implemented.isImplemented(Feature.PAYMENT_DIRECT)).isTrue();
    }

    @Test
    void feature_everyModuleNamesTheLotThatBuildsIt() {
        assertThat(Feature.TENDERS.lot()).isEqualTo(7);
        assertThat(Feature.IMPORTS.lot()).isEqualTo(8);
        assertThat(Feature.SUBSCRIPTIONS.lot()).isEqualTo(6);
        assertThat(Feature.PROMOTIONS.lot()).isEqualTo(6);
    }
}
