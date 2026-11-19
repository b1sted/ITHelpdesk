package ru.basted.ithelpdesk.ticket.service;

import java.util.List;

import ru.basted.ithelpdesk.core.dto.PageResponse;
import ru.basted.ithelpdesk.ticket.dto.TicketCreateRequest;
import ru.basted.ithelpdesk.ticket.dto.TicketDeadlineExtensionRequest;
import ru.basted.ithelpdesk.ticket.dto.TicketResponse;
import ru.basted.ithelpdesk.ticket.dto.TicketScope;
import ru.basted.ithelpdesk.ticket.dto.TicketStatusChangeRequest;
import ru.basted.ithelpdesk.ticket.entity.TicketStatus;

public interface TicketService {
    TicketResponse createTicket(TicketCreateRequest createRequest);

    PageResponse<TicketResponse> getAllTickets(
            TicketStatus status,
            TicketScope scope,
            int page,
            int size
    );

    TicketResponse getTicketDetails(Long id);

    TicketResponse assignTicket(Long id);

    TicketResponse changeStatus(Long id, TicketStatusChangeRequest changeRequest);

    TicketResponse extendDeadline(Long id, TicketDeadlineExtensionRequest extensionRequest);
}