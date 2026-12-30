package org.solohotseApi.service;

import org.junit.jupiter.api.Test;
import org.solohotseApi.entity.Acteur;
import org.solohotseApi.entity.Beneficiaire;
import org.solohotseApi.entity.Personne;
import org.solohotseApi.entity.RoleActeur;
import org.solohotseApi.repository.ActeurAccesRepository;
import org.solohotseApi.repository.ActeurRepository;
import org.solohotseApi.repository.BeneficiaireRepository;
import org.solohotseApi.repository.PersonneRepository;
import org.solohotseApi.repository.RoleActeurRepository;
import org.solohotseApi.service.impl.ActeurServiceImpl;
import org.springframework.http.HttpStatus;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;

import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Suppression d'un acteur :
 * <ul>
 *   <li>le DERNIER admin-sys ne peut pas être supprimé (perte d'administration) ;</li>
 *   <li>une Personne partagée (bénéficiaire de terrain ou autre acteur) est
 *       détachée et conservée — {@code Acteur.personne} étant en cascade ALL,
 *       un {@code deleteById} brut la supprimait et cassait le bénéficiaire.</li>
 * </ul>
 */
class ActeurSuppressionProtectionTest {

    private final ActeurRepository acteurRepository = mock(ActeurRepository.class);
    private final RoleActeurRepository roleActeurRepository = mock(RoleActeurRepository.class);
    private final PasswordEncoder passwordEncoder = mock(PasswordEncoder.class);
    private final AccesService accesService = mock(AccesService.class);
    private final ActeurAccesRepository acteurAccesRepository = mock(ActeurAccesRepository.class);
    private final BeneficiaireRepository beneficiaireRepository = mock(BeneficiaireRepository.class);
    private final PersonneRepository personneRepository = mock(PersonneRepository.class);

    private final ActeurServiceImpl service = new ActeurServiceImpl(
            acteurRepository, roleActeurRepository, passwordEncoder, accesService,
            acteurAccesRepository, beneficiaireRepository, personneRepository);

    private Acteur acteurAvecPersonne(Long id, String codeRole, Personne pers) {
        RoleActeur r = RoleActeur.builder().idRoleActeur(9L).code(codeRole).build();
        Acteur a = Acteur.builder().idActeur(id).nomUtilisateur("user" + id).actif(true).role(r).build();
        a.setPersonne(pers);
        when(acteurRepository.findById(id)).thenReturn(Optional.of(a));
        return a;
    }

    @Test
    void dernierAdminSys_estRefuse() {
        Personne p = Personne.builder().idPersonne(50L).nomComplet("Admin Unique").build();
        acteurAvecPersonne(1L, "ADMIN_SYS", p);
        when(acteurRepository.countByRole_CodeIgnoreCaseAndIdActeurNot("ADMIN_SYS", 1L)).thenReturn(0L);

        assertThatThrownBy(() -> service.delete(1L))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("dernier admin-sys");

        verify(acteurRepository, never()).delete(any(Acteur.class));
        verify(personneRepository, never()).delete(any(Personne.class));
    }

    @Test
    void adminSysAvecUnAutreAdmin_estSupprime() {
        Personne p = Personne.builder().idPersonne(50L).nomComplet("Admin A").build();
        Acteur a = acteurAvecPersonne(1L, "ADMIN_SYS", p);
        when(acteurRepository.countByRole_CodeIgnoreCaseAndIdActeurNot("ADMIN_SYS", 1L)).thenReturn(1L);
        when(beneficiaireRepository.findByPersonne_IdPersonne(50L)).thenReturn(Optional.empty());
        when(acteurRepository.existsByPersonne_IdPersonneAndIdActeurNot(50L, 1L)).thenReturn(false);

        service.delete(1L);

        verify(acteurRepository).delete(a);
        verify(personneRepository).delete(p);            // personne propre : supprimée avec l'acteur
    }

    @Test
    void personnePartageeAvecUnBeneficiaire_estConservee() {
        Personne p = Personne.builder().idPersonne(50L).nomComplet("Terrain").build();
        Acteur a = acteurAvecPersonne(1L, "STAFF", p);   // pas admin : pas de check dernier admin
        when(beneficiaireRepository.findByPersonne_IdPersonne(50L))
                .thenReturn(Optional.of(new Beneficiaire()));

        service.delete(1L);

        verify(acteurRepository).delete(a);
        verify(personneRepository, never()).delete(any(Personne.class));  // protégée
        assertThat(a.getPersonne()).isNull();            // détachée de l'acteur supprimé
    }

    @Test
    void personnePartageeAvecUnAutreActeur_estConservee() {
        Personne p = Personne.builder().idPersonne(50L).nomComplet("Partagée").build();
        Acteur a = acteurAvecPersonne(1L, "STAFF", p);
        when(beneficiaireRepository.findByPersonne_IdPersonne(50L)).thenReturn(Optional.empty());
        when(acteurRepository.existsByPersonne_IdPersonneAndIdActeurNot(50L, 1L)).thenReturn(true);

        service.delete(1L);

        verify(acteurRepository).delete(a);
        verify(personneRepository, never()).delete(any(Personne.class));
    }

    @Test
    void acteurSansRole_estSupprimeSansCheckAdmin() {
        Acteur a = Acteur.builder().idActeur(3L).nomUtilisateur("sans-role").actif(true).build();
        a.setPersonne(null);
        when(acteurRepository.findById(3L)).thenReturn(Optional.of(a));

        service.delete(3L);

        verify(acteurRepository).delete(a);
        verify(acteurRepository, never()).countByRole_CodeIgnoreCaseAndIdActeurNot(any(), eq(3L));
    }

    @Test
    void acteurIntrouvable_repond404() {
        when(acteurRepository.findById(404L)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.delete(404L))
                .isInstanceOf(ResponseStatusException.class)
                .satisfies(e -> assertThat(((ResponseStatusException) e).getStatusCode())
                        .isEqualTo(HttpStatus.NOT_FOUND));
    }
}
