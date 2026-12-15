package dev.obrenoxs.ticketing.catalog.internal.domain;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.jdbc.core.JdbcTemplate;

import java.util.List;

import static org.assertj.core.api.AssertionsForInterfaceTypes.assertThat;

class TextNormalizerConsistencyIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    JdbcTemplate jdbc;

    @Test
    void shouldMatchTheNormalizedNamesLoadedBySql() {
        List<String> mismatches = jdbc.query(
                        "SELECT name, normalized_name FROM city WHERE state_id <> 99",
                        (rs, n) -> new String[]{rs.getString("name"), rs.getString("normalized_name")})
                .stream()
                .filter(row -> !TextNormalizer.normalize(row[0]).equals(row[1]))
                .map(row -> row[0] + " -> " + row[1])
                .toList();

        assertThat(mismatches).isEmpty();
    }
}
