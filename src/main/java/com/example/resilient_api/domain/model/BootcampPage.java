package com.example.resilient_api.domain.model;

import java.util.List;

public record BootcampPage(List<Bootcamp> content, long totalElements) {}
