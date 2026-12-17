package com.example.resilient_api.infrastructure.entrypoints.dto;

import java.util.List;

public record BootcampPageResponse(List<BootcampListItemResponse> content, long totalElements,
                                   long totalPages, int page, int size, String sortBy, String direction) {}
