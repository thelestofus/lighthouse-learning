package com.lighthouse.learning.platform.web;

import java.util.List;
import org.springframework.data.domain.Page;

public record PageView<T>(List<T> items, int page, int size, long totalItems, int totalPages) {

    public static <T> PageView<T> of(Page<?> source, List<T> items) {
        return new PageView<>(items, source.getNumber(), source.getSize(), source.getTotalElements(), source.getTotalPages());
    }
}
