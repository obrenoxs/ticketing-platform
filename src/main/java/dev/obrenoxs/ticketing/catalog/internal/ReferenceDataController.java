package dev.obrenoxs.ticketing.catalog.internal;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

@RestController
@RequestMapping("/reference")
public class ReferenceDataController {

    private final ReferenceDataService service;

    public ReferenceDataController(ReferenceDataService service) {
        this.service = service;
    }

    @GetMapping("/states")
    public List<StateResponse> states() {
        return service.listStates();
    }

    @GetMapping("/states/{stateId}/cities")
    public List<CityResponse> cities(@PathVariable short stateId) {
        return service.listCities(stateId);
    }

    @GetMapping("/categories")
    public List<CategoryResponse> categories() {
        return service.listCategories();
    }
}
