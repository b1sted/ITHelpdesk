package ru.basted.ithelpdesk.ticket.dto;

import java.time.Instant;

import io.swagger.v3.oas.annotations.media.Schema;

import ru.basted.ithelpdesk.user.dto.UserSummary;

@Schema(description = "Запись о возврате заявки на доработку")
public record TicketReopeningResponse(
    @Schema(description = "Уникальный идентификатор записи", example = "1")
    Long id,

    @Schema(description = "Причина возврата заявки на доработку",
            example = "Проблема воспроизводится повторно")
    String reason,

    @Schema(description = "Дата и время возврата заявки", example = "2026-10-18T10:15:30")
    Instant createdAt,

    @Schema(description = "Пользователь, вернувший заявку на доработку")
    UserSummary reopenedBy
) {}
