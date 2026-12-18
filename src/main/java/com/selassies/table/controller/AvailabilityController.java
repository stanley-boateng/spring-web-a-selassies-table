package com.selassies.table.controller;

import com.selassies.table.dto.AvailabilityQuery;
import com.selassies.table.dto.TableResponse;
import com.selassies.table.service.TableAvailability;
import jakarta.validation.Valid;
import java.util.List;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
public class AvailabilityController {

    private final TableAvailability availability;

    public AvailabilityController(TableAvailability availability) {
        this.availability = availability;
    }

    @GetMapping("/api/tables/availability")
    public List<TableResponse> freeTables(@Valid AvailabilityQuery query) {
        return availability.freeTables(query);
    }
}
