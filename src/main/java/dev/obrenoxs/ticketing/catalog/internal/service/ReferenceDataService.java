package dev.obrenoxs.ticketing.catalog.internal.service;

import dev.obrenoxs.ticketing.catalog.internal.config.CatalogProperties;
import dev.obrenoxs.ticketing.catalog.internal.error.CatalogErrorCode;
import dev.obrenoxs.ticketing.catalog.internal.dto.CategoryResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.CityResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.StateResponse;
import dev.obrenoxs.ticketing.platform.api.cache.SoftHardCache;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.text.Collator;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

@Service
public class ReferenceDataService {

    private static final Collator PT_BR = Collator.getInstance(Locale.forLanguageTag("pt-BR"));
    private static final String ALL = "all";
    private static final int STATE_COUNT = 27;

    private final JdbcClient jdbc;
    private final SoftHardCache<String, List<StateResponse>> states;
    private final SoftHardCache<String, List<CategoryResponse>> categories;
    private final SoftHardCache<Short, List<CityResponse>> cities;

    public ReferenceDataService(JdbcClient jdbc, CatalogProperties properties) {
        this.jdbc = jdbc;
        CatalogProperties.ReferenceCache ttl = properties.referenceCache();
        this.states = new SoftHardCache<>(ttl.softTtl(), ttl.hardTtl(), 1, key -> loadStates());
        this.categories = new SoftHardCache<>(ttl.softTtl(), ttl.hardTtl(), 1, key -> loadCategories());
        this.cities = new SoftHardCache<>(ttl.softTtl(), ttl.hardTtl(), STATE_COUNT,
                stateId -> loadCities(stateId));
    }

    public List<StateResponse> listStates() {
        return states.get(ALL);
    }

    public List<CategoryResponse> listCategories() {
        return categories.get(ALL);
    }

    public List<CityResponse> listCities(short stateId) {
        boolean exists = states.get(ALL).stream().anyMatch(s -> s.id() == stateId);
        if (!exists) {
            throw new BusinessException(CatalogErrorCode.STATE_NOT_FOUND, "State not found: " + stateId);
        }
        return cities.get(stateId);
    }

    boolean categoryExists(short categoryId) {
        return categories.get(ALL).stream().anyMatch(c -> c.id() == categoryId);
    }

    boolean cityExists(int cityId) {
        short stateId = (short) (cityId / 100_000);
        boolean stateExists = states.get(ALL).stream().anyMatch(s -> s.id() == stateId);
        return stateExists && cities.get(stateId).stream().anyMatch(c -> c.id() == cityId);
    }

    private List<StateResponse> loadStates() {
        return jdbc.sql("SELECT id, abbreviation, name FROM state")
                .query((rs, n) -> new StateResponse(
                        rs.getShort("id"), rs.getString("abbreviation"), rs.getString("name")))
                .list().stream()
                .sorted(Comparator.comparing(StateResponse::name, PT_BR))
                .toList();
    }

    private List<CategoryResponse> loadCategories() {
        return jdbc.sql("SELECT id, name, slug FROM category ORDER BY id")
                .query((rs, n) -> new CategoryResponse(
                        rs.getShort("id"), rs.getString("name"), rs.getString("slug")))
                .list();
    }

    private List<CityResponse> loadCities(short stateId) {
        return jdbc.sql("SELECT id, name FROM city WHERE state_id = :id")
                .param("id", stateId)
                .query((rs, n) -> new CityResponse(rs.getInt("id"), rs.getString("name")))
                .list().stream()
                .sorted(Comparator.comparing(CityResponse::name, PT_BR))
                .toList();
    }
}