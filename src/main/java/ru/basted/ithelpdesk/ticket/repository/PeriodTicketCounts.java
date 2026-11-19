package ru.basted.ithelpdesk.ticket.repository;

import java.time.Instant;

public interface PeriodTicketCounts {
    Instant getBucket();

    long getTotal();
}
