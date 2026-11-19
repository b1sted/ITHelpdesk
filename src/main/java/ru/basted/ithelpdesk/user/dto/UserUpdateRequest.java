package ru.basted.ithelpdesk.user.dto;

import jakarta.validation.constraints.Email;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

import ru.basted.ithelpdesk.user.entity.UserRole;

@Schema(description = "Модель данных для частичного обновления информации о пользователе")
public record UserUpdateRequest(
    @Size(min = 1, max = 150, message = "Полное имя должно содержать от 1 до 150 символов")
    @Schema(description = "Полное имя пользователя", example = "Иванов Иван Иванович")
    String fullName,

    @Email(message = "Некорректный формат электронной почты")
    @Size(min = 1, max = 100, message = "Электронная почта должна содержать от 1 до 100 символов")
    @Schema(description = "Электронная почта пользователя", example = "ivanov.ii@company.ru")
    String email,

    @Schema(description = "Роль пользователя", example = "EMPLOYEE")
    UserRole role,

    @Schema(description = "Признак активной учётной записи. false блокирует вход и использование API",
            example = "true")
    Boolean enabled,

    @Schema(description = "Идентификатор департамента", example = "1")
    Long departmentId
) {}