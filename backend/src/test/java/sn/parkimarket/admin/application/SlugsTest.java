package sn.parkimarket.admin.application;

import static org.assertj.core.api.Assertions.assertThat;

import org.junit.jupiter.api.Test;
import sn.parkimarket.admin.domain.Slugs;

class SlugsTest {

    @Test
    void seo02_makesReadableFrenchAddresses() {
        assertThat(Slugs.of("Saint-Louis")).isEqualTo("saint-louis");
        assertThat(Slugs.of("Sacré-Cœur")).isEqualTo("sacre-coeur");
        assertThat(Slugs.of("Liberté 6")).isEqualTo("liberte-6");
        assertThat(Slugs.of("Patte d'Oie")).isEqualTo("patte-d-oie");
        assertThat(Slugs.of(" -- ")).isEmpty();
    }
}
