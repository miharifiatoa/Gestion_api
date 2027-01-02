package org.solohotseApi.dto;

import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Personne;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * F-12 : le CIN et le téléphone ne sont livrés en clair qu'au staff à portée
 * globale ; sinon valeurs masquées (suffixe court conservé), jamais complètes.
 */
class PersonneDtoMasquageTest {

    private Personne personne() {
        Personne p = new Personne();
        p.setIdPersonne(5L);
        p.setNomComplet("Rakoto Jean");
        p.setEmail("rakoto@example.mg");
        p.setCin("123456789012");
        p.setTelephone("0341234567");
        return p;
    }

    @Test
    void staffGlobal_recoitLesIdentifiantsEnClair() {
        PersonneDto d = PersonneDto.de(personne(), false);
        assertThat(d.cin()).isEqualTo("123456789012");
        assertThat(d.telephone()).isEqualTo("0341234567");
        assertThat(d.informationsMasquees()).isFalse();
    }

    @Test
    void staffPerimetre_recoitDesValeursMasquees() {
        PersonneDto d = PersonneDto.de(personne(), true);
        assertThat(d.cin()).isNotEqualTo("123456789012").endsWith("9012").contains("*");
        assertThat(d.telephone()).isNotEqualTo("0341234567").endsWith("4567").contains("*");
        assertThat(d.informationsMasquees()).isTrue();
        // Le reste du profil reste lisible (nom/email utiles au travail terrain)
        assertThat(d.nomComplet()).isEqualTo("Rakoto Jean");
        assertThat(d.email()).isEqualTo("rakoto@example.mg");
    }

    @Test
    void valeursCourtesOuVides_neSontPasNPE() {
        Personne p = personne();
        p.setCin("12");
        p.setTelephone(null);
        PersonneDto d = PersonneDto.de(p, true);
        assertThat(d.cin()).isEqualTo("******12");
        assertThat(d.telephone()).isNull();
    }
}
