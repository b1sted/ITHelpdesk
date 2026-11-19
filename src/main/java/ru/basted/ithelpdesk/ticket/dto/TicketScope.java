package ru.basted.ithelpdesk.ticket.dto;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "Область списка заявок: все, активные или архив")
public enum TicketScope {
    ALL,
    ACTIVE,
    ARCHIVE
}
