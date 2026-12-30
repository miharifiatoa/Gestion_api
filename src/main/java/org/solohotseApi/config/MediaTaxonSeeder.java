package org.solohotseApi.config;

import lombok.RequiredArgsConstructor;
import org.solohotseApi.entity.MediaTaxon;
import org.solohotseApi.repository.MediaTaxonRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.context.annotation.Configuration;

@Configuration
@RequiredArgsConstructor
public class MediaTaxonSeeder implements CommandLineRunner {

    private final MediaTaxonRepository repo;

    @Override
    public void run(String... args) {
        if (repo.count() > 0) return; // déjà peuplé

        seed(MediaTaxon.Axe.CATEGORIE, "AGRONOMIE",    "Agronomie",           10);
        seed(MediaTaxon.Axe.CATEGORIE, "SOCIO_CULT",   "Socio-culturel",      20);
        seed(MediaTaxon.Axe.CATEGORIE, "BIODIVERSITE", "Biodiversité du Sud", 30);
        seed(MediaTaxon.Axe.CATEGORIE, "AUTRE",        "Autre",               99);

        seed(MediaTaxon.Axe.NATURE, "PAYSAGE",   "Paysage",          10);
        seed(MediaTaxon.Axe.NATURE, "PORTRAIT",  "Portrait",         20);
        seed(MediaTaxon.Axe.NATURE, "FAUNE",     "Faune",            30);
        seed(MediaTaxon.Axe.NATURE, "FLORE",     "Flore",            40);
        seed(MediaTaxon.Axe.NATURE, "SCENE_VIE", "Scène de vie",     50);
        seed(MediaTaxon.Axe.NATURE, "OBJET",     "Objet / artefact", 60);
        seed(MediaTaxon.Axe.NATURE, "DOCUMENT",  "Document",         70);
    }

    private void seed(MediaTaxon.Axe axe, String code, String libelle, int ordre) {
        if (repo.existsByAxeAndCodeIgnoreCase(axe, code)) return;
        repo.save(MediaTaxon.builder()
                .axe(axe).code(code).libelle(libelle).ordre(ordre).actif(true)
                .build());
    }
}