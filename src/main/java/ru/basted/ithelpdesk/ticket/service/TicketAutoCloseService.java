package ru.basted.ithelpdesk.ticket.service;

import java.time.Duration;
import java.time.Instant;

import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import ru.basted.ithelpdesk.settings.service.SettingsService;
import ru.basted.ithelpdesk.ticket.entity.TicketStatus;
import ru.basted.ithelpdesk.ticket.repository.TicketRepository;

@Service
public class TicketAutoCloseService {
    private final TicketRepository ticketRepository;
    private final SettingsService settingsService;

    public TicketAutoCloseService(
            TicketRepository ticketRepository,
            SettingsService settingsService
    ) {
        this.ticketRepository = ticketRepository;
        this.settingsService = settingsService;
    }

    @Scheduled(
            initialDelayString = "${app.ticket.auto-close-check-ms:3600000}",
            fixedDelayString = "${app.ticket.auto-close-check-ms:3600000}"
    )
    @Transactional
    public void closeResolvedTickets() {
        int autoCloseHours = settingsService.getAutoCloseResolvedHours();
        if (autoCloseHours <= 0) {
            return;
        }

        Instant now = Instant.now();
        Instant cutoff = now.minus(Duration.ofHours(autoCloseHours));
        ticketRepository.closeResolvedBefore(
                TicketStatus.RESOLVED, TicketStatus.CLOSED, cutoff, now
        );
    }
}
