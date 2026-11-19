package ru.basted.ithelpdesk.department.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Модель данных для добавления нового департамента в базу данных")
public record DepartmentCreateRequest(
    @NotBlank(message = "Имя департамента не может быть пустым")
    @Size(max = 255, message = "Имя департамента не может быть длиннее 255 символов")
    @Schema(description = "Наименование департамента", example = "Департамент тестирования программных продуктов")
    String name
) {}