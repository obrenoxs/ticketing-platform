package dev.obrenoxs.ticketing.catalog.internal;

import dev.obrenoxs.ticketing.AbstractIntegrationTest;
import dev.obrenoxs.ticketing.catalog.internal.dto.CategoryResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.CityResponse;
import dev.obrenoxs.ticketing.catalog.internal.dto.StateResponse;
import dev.obrenoxs.ticketing.catalog.internal.service.ReferenceDataService;
import dev.obrenoxs.ticketing.platform.api.error.BusinessException;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;

import java.text.Collator;
import java.util.List;
import java.util.Locale;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

class ReferenceDataServiceIntegrationTest extends AbstractIntegrationTest {

    @Autowired
    ReferenceDataService service;

    private static final Collator PT_BR = Collator.getInstance(Locale.forLanguageTag("pt-BR"));

    @Test
    void shouldListStatesOrderedByName() {
        List<String> names = service.listStates().stream()
                .filter(s -> s.id() != 99)
                .map(StateResponse::name)
                .toList();

        assertThat(names).hasSize(27).isSortedAccordingTo(PT_BR);
        assertThat(names.indexOf("Pará")).isLessThan(names.indexOf("Paraíba"));
        assertThat(names.indexOf("Paraíba")).isLessThan(names.indexOf("Paraná"));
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

    @Test
    void shouldServeStatesFromCache() {
        assertThat(service.listStates()).isSameAs(service.listStates());
    }

    @Test
    void shouldServeCategoriesFromCache() {
        assertThat(service.listCategories()).isSameAs(service.listCategories());
    }

    @Test
    void shouldServeCitiesFromCachePerState() {
        assertThat(service.listCities((short) 35)).isSameAs(service.listCities((short) 35));
        assertThat(service.listCities((short) 35)).isNotSameAs(service.listCities((short) 33));
    }
}
