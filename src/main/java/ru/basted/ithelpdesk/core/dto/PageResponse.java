package ru.basted.ithelpdesk.core.dto;

import java.util.List;

import org.springframework.data.domain.Page;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Страница результатов с метаданными пагинации")
public record PageResponse<T>(
    @Schema(description = "Элементы текущей страницы")
    List<T> content,

    @Schema(description = "Номер страницы, начиная с 0", example = "0")
    int page,

    @Schema(description = "Размер страницы", example = "20")
    int size,

    @Schema(description = "Общее количество элементов", example = "42")
    long totalElements,

    @Schema(description = "Общее количество страниц", example = "3")
    int totalPages
) {
    public static <T> PageResponse<T> of(Page<T> page) {
        return new PageResponse<>(
                page.getContent(),
                page.getNumber(),
                page.getSize(),
                page.getTotalElements(),
                page.getTotalPages()
        );
    }
}
