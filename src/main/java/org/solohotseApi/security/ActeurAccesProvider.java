package org.solohotseApi.security;

import java.util.List;

public interface ActeurAccesProvider {

    Acces load();

    record Acces(boolean global, List<AccesView> entries) {}
    record AccesView(String type, Long idCible, boolean inclureEnfants) {}
}