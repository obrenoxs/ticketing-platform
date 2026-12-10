package dev.obrenoxs.ticketing.catalog.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;

class ReferenceDataMigrationIntegrationTest extends AbstractIntegrationTest {

    private static final String REAL_CITIES = "state_id <> 99";

    @Autowired JdbcTemplate jdbc;

    private int count(String sql) {
        return jdbc.queryForObject(sql, Integer.class);
    }

    @Test
    void shouldLoadThe27StatesKeyedByIbgeCode() {
        assertThat(count("SELECT count(*) FROM state WHERE id BETWEEN 11 AND 53")).isEqualTo(27);
        assertThat(jdbc.queryForObject("SELECT name FROM state WHERE id = 35", String.class))
                .isEqualTo("São Paulo");
        assertThat(jdbc.queryForObject("SELECT abbreviation FROM state WHERE id = 35", String.class))
                .isEqualTo("SP");
    }

    @Test
    void shouldLoadEveryMunicipality() {
        assertThat(count("SELECT count(*) FROM city WHERE " + REAL_CITIES)).isEqualTo(5571);
    }

    @Test
    void shouldGiveEveryStateAtLeastOneCity() {
        assertThat(count("""
                SELECT count(*) FROM state s
                 WHERE s.id BETWEEN 11 AND 53
                   AND NOT EXISTS (SELECT 1 FROM city c WHERE c.state_id = s.id)
                """)).isZero();
    }

    @Test
    void shouldStartEveryCityCodeWithItsStateCode() {
        assertThat(count("SELECT count(*) FROM city WHERE " + REAL_CITIES + " AND id / 100000 <> state_id"))
                .isZero();
    }

    @Test
    void shouldFindWellKnownCitiesByIbgeCode() {
        List<String> botucatu = jdbc.queryForList(
                "SELECT name FROM city WHERE id = 3507506 AND state_id = 35", String.class);
        List<String> saoPaulo = jdbc.queryForList(
                "SELECT name FROM city WHERE id = 3550308 AND state_id = 35", String.class);

        assertThat(botucatu).containsExactly("Botucatu");
        assertThat(saoPaulo).containsExactly("São Paulo");
    }

    @Test
    void shouldStoreNormalizedNamesLowercaseWithoutAccents() {
        assertThat(count("SELECT count(*) FROM city WHERE " + REAL_CITIES
                + " AND (normalized_name <> lower(normalized_name) OR normalized_name !~ '^[ -~]+$')"))
                .isZero();
        assertThat(jdbc.queryForObject("SELECT normalized_name FROM city WHERE id = 3550308", String.class))
                .isEqualTo("sao paulo");
        assertThat(jdbc.queryForObject("SELECT normalized_name FROM city WHERE id = 2510402", String.class))
                .isEqualTo("olho d'agua");
    }

    @Test
    void shouldLoadTheInitialCategories() {
        assertThat(count("SELECT count(*) FROM category WHERE id < 30000")).isEqualTo(10);
        assertThat(jdbc.queryForList("SELECT name FROM category WHERE id < 30000", String.class))
                .contains("Show", "Teatro", "Festival", "Outros");
        assertThat(count("SELECT count(*) FROM category WHERE id < 30000 "
                + "AND slug !~ '^[a-z0-9]+(-[a-z0-9]+)*$'")).isZero();
    }
}