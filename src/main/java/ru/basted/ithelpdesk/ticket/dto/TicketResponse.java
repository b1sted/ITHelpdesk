package ru.basted.ithelpdesk.ticket.dto;

import java.time.LocalDateTime;
import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

import ru.basted.ithelpdesk.message.dto.MessageResponse;
import ru.basted.ithelpdesk.ticket.entity.TicketStatus;
import ru.basted.ithelpdesk.user.dto.UserSummary;

@Schema(description = "Модель данных, возвращаемая при создании или получении информации о заявке")
public record TicketResponse(
    @Schema(description = "Уникальный идентификатор заявки", example = "1")
    Long id,

    @Schema(description = "Заголовок заявки", example = "Не работает корпоративная почта")
    String title,

    @Schema(description = "Описание проблемы", example = "С утра не могу войти в почтовый клиент")
    String description,

    @Schema(description = "Статус заявки", example = "NEW")
    TicketStatus status,

    @Schema(description = "Дата и время создания заявки", example = "2026-10-18T10:15:30")
    LocalDateTime createdAt,

    @Schema(description = "Автор заявки")
    UserSummary creator,

    @Schema(description = "Исполнитель заявки", nullable = true)
    UserSummary assignee,

    @Schema(description = "Название категории инцидента", example = "Оборудование")
    String categoryName,

    @Schema(description = "Признак превышения допустимого времени решения заявки", example = "false")
    boolean overdue,

    @Schema(description = "Крайний срок решения заявки", example = "2026-10-19T10:15:30")
    LocalDateTime dueAt,

    @Schema(description = "Дата и время перевода заявки в статус RESOLVED", nullable = true)
    LocalDateTime resolvedAt,

    @Schema(description = "Дата и время окончательного закрытия заявки", nullable = true)
    LocalDateTime closedAt,

    @Schema(description = "Суммарное продление крайнего срока в часах", example = "0")
    Integer extensionHours,

    @Schema(description = "История продления крайнего срока")
    List<TicketDeadlineExtensionResponse> deadlineExtensions,

    @Schema(description = "История возвратов заявки на доработку")
    List<TicketReopeningResponse> reopenings,

    @Schema(description = "Сообщения по заявке, перечисленные в хронологическом порядке")
    List<MessageResponse> messages,

    @Schema(description = "Сведения о закрытии заявки специалистом, если заявку нельзя выполнить",
            nullable = true)
    TicketClosureResponse closure
) {}