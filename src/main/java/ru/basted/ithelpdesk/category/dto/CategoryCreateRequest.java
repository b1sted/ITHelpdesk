package ru.basted.ithelpdesk.category.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Модель данных для добавления новой категории в базу данных")
public record CategoryCreateRequest(
    @NotBlank(message = "Имя категории не может быть пустым")
    @Size(max = 255, message = "Имя категории не может быть длиннее 255 символов")
    @Schema(description = "Наименование категории", example = "Оборудование")
    String name
) {}