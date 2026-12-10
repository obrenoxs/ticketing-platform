package dev.obrenoxs.ticketing.catalog.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.platform.api.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReferenceDataServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    ReferenceDataService service;

    @Test
    void shouldListStatesOrderedByName() {
        List<String> names = service.listStates().stream()
                .filter(s -> s.id() != 99)
                .map(StateResponse::name)
                .toList();

        assertThat(names).hasSize(27).isSorted();
        assertThat(names).contains("São Paulo");
    }

    @Test
    void shouldListCitiesOfAState() {
        List<CityResponse> cities = service.listCities((short) 35);

        assertThat(cities).hasSize(645);
        assertThat(cities).anyMatch(c -> c.id() == 3507506 && c.name().equals("Botucatu"));
    }

    @Test
    void shouldFailWhenStateDoesNotExist() {
        assertThatThrownBy(() -> service.listCities((short) 1))
                .isInstanceOf(BusinessException.class);
    }

    @Test
    void shouldListCategoriesWithOthersLast() {
        List<CategoryResponse> categories = service.listCategories().stream()
                .filter(c -> c.id() < 30000)
                .toList();

        assertThat(categories).hasSize(10);
        assertThat(categories.getLast().name()).isEqualTo("Outros");
    }
}
