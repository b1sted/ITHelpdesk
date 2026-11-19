package ru.basted.ithelpdesk.user.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Модель данных для смены собственного пароля пользователя")
public record UserPasswordChangeRequest(
    @NotBlank(message = "Текущий пароль не может быть пустым")
    @Size(max = 255, message = "Текущий пароль не может быть длиннее 255 символов")
    @Schema(description = "Текущий пароль пользователя", example = "P@ssw0rd2024")
    String currentPassword,

    @NotBlank(message = "Новый пароль не может быть пустым")
    @Size(min = 8, max = 255, message = "Новый пароль должен содержать от 8 до 255 символов")
    @Schema(description = "Новый пароль пользователя", example = "N3wP@ssw0rd2024")
    String newPassword
) {}
