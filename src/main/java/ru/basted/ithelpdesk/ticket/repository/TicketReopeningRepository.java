package ru.basted.ithelpdesk.ticket.repository;

import java.util.List;

import org.springframework.data.jpa.repository.EntityGraph;
import org.springframework.data.jpa.repository.JpaRepository;

import ru.basted.ithelpdesk.ticket.entity.TicketReopening;

public interface TicketReopeningRepository extends JpaRepository<TicketReopening, Long> {
    @EntityGraph(attributePaths = {"reopenedBy", "reopenedBy.department"})
    List<TicketReopening> findAllByTicketIdOrderByCreatedAtAsc(Long ticketId);
}
