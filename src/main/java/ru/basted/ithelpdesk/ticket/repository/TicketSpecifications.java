package ru.basted.ithelpdesk.ticket.repository;

import java.util.ArrayList;
import java.util.List;

import jakarta.persistence.criteria.JoinType;
import jakarta.persistence.criteria.Predicate;

import org.springframework.data.jpa.domain.Specification;

import ru.basted.ithelpdesk.ticket.dto.TicketScope;
import ru.basted.ithelpdesk.ticket.entity.Ticket;
import ru.basted.ithelpdesk.ticket.entity.TicketStatus;
import ru.basted.ithelpdesk.user.entity.User;
import ru.basted.ithelpdesk.user.entity.UserRole;

public final class TicketSpecifications {
    private TicketSpecifications() {
    }

    public static Specification<Ticket> forViewer(
            User viewer,
            TicketStatus status,
            TicketScope scope
    ) {
        return (root, query, builder) -> {
            if (query != null && query.getResultType() != Long.class) {
                root.fetch("creator", JoinType.INNER).fetch("department", JoinType.INNER);
                root.fetch("category", JoinType.INNER);
                root.fetch("assignee", JoinType.LEFT).fetch("department", JoinType.LEFT);
                query.orderBy(
                        builder.asc(builder.selectCase()
                                .when(builder.equal(root.get("status"), TicketStatus.NEW), 1)
                                .when(builder.equal(root.get("status"), TicketStatus.IN_PROGRESS), 2)
                                .when(builder.equal(root.get("status"), TicketStatus.WAITING_USER), 3)
                                .when(builder.equal(root.get("status"), TicketStatus.ANSWERED), 4)
                                .when(builder.equal(root.get("status"), TicketStatus.RESOLVED), 5)
                                .otherwise(6)),
                        builder.asc(root.get("id"))
                );
            }

            List<Predicate> predicates = new ArrayList<>();

            if (viewer.getRole() == UserRole.EMPLOYEE) {
                predicates.add(builder.equal(root.get("creator").get("id"), viewer.getId()));
                if (status != null) {
                    predicates.add(builder.equal(root.get("status"), status));
                }
            } else if (viewer.getRole() == UserRole.AGENT) {
                if (status == null) {
                    predicates.add(builder.or(
                            builder.equal(root.get("assignee").get("id"), viewer.getId()),
                            builder.equal(root.get("status"), TicketStatus.NEW)
                    ));
                } else if (status == TicketStatus.NEW) {
                    predicates.add(builder.equal(root.get("status"), TicketStatus.NEW));
                } else {
                    predicates.add(builder.and(
                            builder.equal(root.get("assignee").get("id"), viewer.getId()),
                            builder.equal(root.get("status"), status)
                    ));
                }
            } else if (status != null) {
                predicates.add(builder.equal(root.get("status"), status));
            }

            if (scope == TicketScope.ACTIVE) {
                predicates.add(builder.notEqual(root.get("status"), TicketStatus.CLOSED));
            } else if (scope == TicketScope.ARCHIVE) {
                predicates.add(builder.equal(root.get("status"), TicketStatus.CLOSED));
            }

            return builder.and(predicates.toArray(Predicate[]::new));
        };
    }
}
