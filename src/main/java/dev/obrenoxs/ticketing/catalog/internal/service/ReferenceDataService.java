package dev.obrenoxs.ticketing.catalog.internal.service;

import dev.obrenoxs.ticketing.catalog.internal.error.CatalogErrorCode;
import dev.obrenoxs.ticketing.catalog.internal.dto.CategoryResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.CityResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.StateResponse;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class ReferenceDataService {

    private final JdbcClient jdbc;
    private static final Collator PT_BR = Collator.getInstance(Locale.forLanguageTag("pt-BR"));

    public ReferenceDataService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<StateResponse> listStates() {
        return jdbc.sql("SELECT id, abbreviation, name FROM state")
                .query((rs, n) -> new StateResponse(
                        rs.getShort("id"), rs.getString("abbreviation"), rs.getString("name")))
                .list().stream()
                .sorted(Comparator.comparing(StateResponse::name, PT_BR))
                .toList();
    }

    public List<CityResponse> listCities(short stateId) {
        boolean exists = jdbc.sql("SELECT count(*) FROM state WHERE id = :id")
                .param("id", stateId)
                .query(Integer.class)
                .single() > 0;
        if (!exists) {
            throw new BusinessException(CatalogErrorCode.STATE_NOT_FOUND, "State not found: " + stateId);
        }
        return jdbc.sql("SELECT id, name FROM city WHERE state_id = :id")
                .param("id", stateId)
                .query((rs, n) -> new CityResponse(rs.getInt("id"), rs.getString("name")))
                .list().stream()
                .sorted(Comparator.comparing(CityResponse::name, PT_BR))
                .toList();
    }

    public List<CategoryResponse> listCategories() {
        return jdbc.sql("SELECT id, name, slug FROM category ORDER BY id")
                .query((rs, n) -> new CategoryResponse(
                        rs.getShort("id"), rs.getString("name"), rs.getString("slug")))
                .list();
    }
}
