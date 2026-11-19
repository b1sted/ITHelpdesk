package ru.basted.ithelpdesk.ticket.service;

import java.util.Set;

import org.springframework.stereotype.Component;

import ru.basted.ithelpdesk.core.exception.ConflictException;
import ru.basted.ithelpdesk.core.exception.NotFoundException;
import ru.basted.ithelpdesk.ticket.entity.TicketStatus;
import ru.basted.ithelpdesk.ticket.repository.TicketRepository;
import ru.basted.ithelpdesk.user.entity.User;
import ru.basted.ithelpdesk.user.repository.UserRepository;

@Component
public class AgentCapacityPolicy {
    public static final Set<TicketStatus> ACTIVE_STATUSES =
            Set.of(TicketStatus.IN_PROGRESS, TicketStatus.WAITING_USER, TicketStatus.ANSWERED);

    private final TicketRepository ticketRepository;
    private final UserRepository userRepository;

    public AgentCapacityPolicy(TicketRepository ticketRepository, UserRepository userRepository) {
        this.ticketRepository = ticketRepository;
        this.userRepository = userRepository;
    }

    /**
     * Блокирует строку специалиста до конца транзакции, чтобы параллельные назначения
     * на одного агента не могли одновременно пройти проверку лимита.
     */
    public void lockAgent(Long agentId) {
        userRepository.lockById(agentId)
                .orElseThrow(() -> new NotFoundException(
                        "Не найден пользователь с ID %d".formatted(agentId)
                ));
    }

    public void checkCanAssign(User agent) {
        int limit = resolveLimit(agent);
        long activeTickets = ticketRepository.countByAssigneeIdAndStatusIn(agent.getId(), ACTIVE_STATUSES);

        if (activeTickets >= limit) {
            throw new ConflictException(
                    "Достигнут предел активных заявок специалиста (%d). Освободите заявку или измените предел"
                            .formatted(limit)
            );
        }
    }

    public int resolveLimit(User agent) {
        return agent.getTicketLimit();
    }
}
