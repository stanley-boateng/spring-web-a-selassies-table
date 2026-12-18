package com.selassies.table.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

/** A request to add or change a table; it needs a label, an area and at least one seat. */
public record TableRequest(@NotBlank String label, @Min(1) int seats, @NotBlank String area) {
}
