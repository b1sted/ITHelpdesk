package ru.basted.ithelpdesk.ticket.service;

import static org.mockito.ArgumentMatchers.any;import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import ru.basted.ithelpdesk.settings.service.SettingsService;
import ru.basted.ithelpdesk.ticket.entity.TicketStatus;
import ru.basted.ithelpdesk.ticket.repository.TicketRepository;

@ExtendWith(MockitoExtension.class)
class TicketAutoCloseServiceTest {
    @Mock
    private TicketRepository ticketRepository;
    @Mock
    private SettingsService settingsService;

    private TicketAutoCloseService service;

    @BeforeEach
    void setUp() {
        service = new TicketAutoCloseService(ticketRepository, settingsService);
    }

    @Test
    void closesResolvedTicketsPastDeadline() {
        when(settingsService.getAutoCloseResolvedHours()).thenReturn(24);
        when(ticketRepository.closeResolvedBefore(
                eq(TicketStatus.RESOLVED),
                eq(TicketStatus.CLOSED),
                any(LocalDateTime.class),
                any(LocalDateTime.class)
        )).thenReturn(3);

        service.closeResolvedTickets();

        verify(ticketRepository).closeResolvedBefore(
                eq(TicketStatus.RESOLVED),
                eq(TicketStatus.CLOSED),
                any(LocalDateTime.class),
                any(LocalDateTime.class)
        );
    }

    @Test
    void doesNothingWhenAutoCloseDisabled() {
        when(settingsService.getAutoCloseResolvedHours()).thenReturn(0);

        service.closeResolvedTickets();

        verifyNoInteractions(ticketRepository);
    }
}
