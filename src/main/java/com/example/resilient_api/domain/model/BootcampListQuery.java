package com.example.resilient_api.domain.model;

public record BootcampListQuery(int page, int size, SortBy sortBy, Direction direction) {
    public enum SortBy { NOMBRE, CANTIDAD_CAPACIDADES }
    public enum Direction { ASC, DESC }
}
