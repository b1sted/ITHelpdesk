package ru.basted.ithelpdesk.core.exception;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import org.junit.jupiter.api.Test;
import org.springframework.http.HttpMethod;
import org.springframework.orm.ObjectOptimisticLockingFailureException;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.web.servlet.resource.NoResourceFoundException;

import ru.basted.ithelpdesk.ticket.entity.Ticket;

class ApiExceptionHandlerTest {
    private final ApiExceptionHandler handler = new ApiExceptionHandler();

    @Test
    void badRequestIsReportedAsBadRequest() {
        var response = handler.handleBadRequest(new BadRequestException("Некорректный статус"));

        assertEquals(400, response.getStatusCode().value());
        assertEquals("Некорректный статус", response.getBody().message());
    }

    @Test
    void optimisticLockConflictIsReportedAsConflict() {
        var response = handler.handleOptimisticLock(
                new ObjectOptimisticLockingFailureException(Ticket.class, 1L)
        );

        assertEquals(409, response.getStatusCode().value());
        assertEquals(
                "Заявка или запрос уже изменены другим пользователем. "
                        + "Обновите данные и повторите действие",
                response.getBody().message()
        );
    }

    @Test
    void unknownResourceIsReportedAsMaskedNotFound() {
        var response = handler.handleNoResource(
                new NoResourceFoundException(HttpMethod.GET, "/api/v1/missing", "")
        );

        assertEquals(404, response.getStatusCode().value());
        assertEquals("Ресурс не найден", response.getBody().message());
    }

    @Test
    void unexpectedErrorIsReportedAsInternalError() {
        var response = handler.handleUnexpected(new IllegalStateException("boom"));

        assertEquals(500, response.getStatusCode().value());
        assertEquals("Внутренняя ошибка сервера", response.getBody().message());
    }

    @Test
    void accessDeniedIsPropagatedForResourceMasking() {
        assertThrows(
                AccessDeniedException.class,
                () -> handler.handleUnexpected(new AccessDeniedException("forbidden"))
        );
    }
}
