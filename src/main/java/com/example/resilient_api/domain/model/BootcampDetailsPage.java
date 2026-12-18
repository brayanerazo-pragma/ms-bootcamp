package com.example.resilient_api.domain.model;

import java.util.List;

public record BootcampDetailsPage(List<Item> content, long totalElements) {
    public record Item(Bootcamp bootcamp, List<Capacity> capacidades) {}
}
