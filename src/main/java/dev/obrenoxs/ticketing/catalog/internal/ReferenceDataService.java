package dev.obrenoxs.ticketing.catalog.internal;

import dev.obrenoxs.ticketing.platform.api.BusinessException;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
public class ReferenceDataService {

    private final JdbcClient jdbc;

    public ReferenceDataService(JdbcClient jdbc) {
        this.jdbc = jdbc;
    }

    public List<StateResponse> listStates() {
        return jdbc.sql("SELECT id, abbreviation, name FROM state ORDER BY name")
                .query((rs, n) -> new StateResponse(
                        rs.getShort("id"), rs.getString("abbreviation"), rs.getString("name")))
                .list();
    }

    public List<CityResponse> listCities(short stateId) {
        boolean exists = jdbc.sql("SELECT count(*) FROM state WHERE id = :id")
                .param("id", stateId)
                .query(Integer.class)
                .single() > 0;
        if (!exists) {
            throw new BusinessException(CatalogErrorCode.STATE_NOT_FOUND, "State not found: " + stateId);
        }
        return jdbc.sql("SELECT id, name FROM city WHERE state_id = :id ORDER BY name")
                .param("id", stateId)
                .query((rs, n) -> new CityResponse(rs.getInt("id"), rs.getString("name")))
                .list();
    }

    public List<CategoryResponse> listCategories() {
        return jdbc.sql("SELECT id, name, slug FROM category ORDER BY id")
                .query((rs, n) -> new CategoryResponse(
                        rs.getShort("id"), rs.getString("name"), rs.getString("slug")))
                .list();
    }
}
