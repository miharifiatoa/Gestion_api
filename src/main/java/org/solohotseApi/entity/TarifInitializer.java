package org.solohotseApi.entity;

import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.solohotseApi.repository.LicenceRepository;
import org.solohotseApi.repository.TarifBaseRepository;
import org.springframework.boot.CommandLineRunner;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.util.List;
import java.util.Map;

@Component
@RequiredArgsConstructor
public class TarifInitializer implements CommandLineRunner {
    private final LicenceRepository licenceRepo;
    private final TarifBaseRepository tarifBaseRepo;

    @Override @Transactional
    public void run(String... args) {
        if (licenceRepo.count() == 0) {
            licenceRepo.saveAll(List.of(
                    lic("WEB", "Usage web", "1", "WEB", false),
                    lic("PRESSE", "Presse et rapports", "2", "ORIGINAL", false),
                    lic("IMPRESSION", "Impression", "3", "ORIGINAL", false),
                    lic("COMMERCIAL", "Usage commercial", "5", "ORIGINAL", false),
                    lic("EXCLUSIVE", "Exclusivité", "10", "ORIGINAL", true)));
        }
        if (tarifBaseRepo.count() == 0) {
            Map.of("PHOTO", "25", "DOCUMENT", "15", "RAPPORT", "15", "MAGAZINE", "40",
                            "LIVRE", "40", "VIDEO", "80", "AUDIO", "30")
                    .forEach((t, p) -> tarifBaseRepo.save(TarifBase.builder().typeMedia(t).prix(new BigDecimal(p)).build()));
        }
    }
    private Licence lic(String c, String l, String k, String v, boolean ex) {
        return Licence.builder().code(c).libelle(l).coefficient(new BigDecimal(k)).variante(v).exclusive(ex).build();
    }
}