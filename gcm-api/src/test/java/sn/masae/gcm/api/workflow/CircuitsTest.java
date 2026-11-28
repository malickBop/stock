package sn.masae.gcm.api.workflow;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import java.util.Set;
import org.junit.jupiter.api.Test;
import sn.masae.gcm.domain.enums.TypeService;
import sn.masae.gcm.domain.enums.TypeVisa;

class CircuitsTest {

    @Test
    void cbmPourLesServicesCentrauxEtCrfPourLesServicesDeconcentres() {
        assertThat(Circuits.visasExternes(1, TypeService.CENTRAL)).containsExactly(Set.of(TypeVisa.CBM));
        assertThat(Circuits.visasExternes(1, TypeService.DECONCENTRE)).containsExactly(Set.of(TypeVisa.CRF));
        assertThat(Circuits.visasExternes(5, TypeService.DECONCENTRE)).isEqualTo(List.of(Set.of(TypeVisa.CRF), Set.of(TypeVisa.DGB)));
        assertThat(Circuits.visasExternes(3, TypeService.CENTRAL)).containsExactly(Set.of(TypeVisa.RECEPTIONNAIRE));
    }
}
