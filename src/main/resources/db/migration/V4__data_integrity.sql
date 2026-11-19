CREATE UNIQUE INDEX ux_ticket_requests_one_pending
    ON ticket_requests (ticket_id)
    WHERE status = 'PENDING';

CREATE UNIQUE INDEX ux_categories_name_lower ON categories (lower(name));
CREATE UNIQUE INDEX ux_support_settings_singleton ON support_settings ((true));

ALTER TABLE users
    ADD CONSTRAINT ck_users_ticket_limit_positive CHECK (ticket_limit > 0),
    ADD CONSTRAINT ck_users_time_limit_positive CHECK (time_limit_hours > 0);

ALTER TABLE tickets
    ADD CONSTRAINT ck_tickets_extension_hours_non_negative CHECK (extension_hours >= 0);

ALTER TABLE ticket_deadline_extensions
    ADD CONSTRAINT ck_ticket_deadline_extensions_hours_positive CHECK (hours > 0);

ALTER TABLE support_settings
    ADD CONSTRAINT ck_support_settings_auto_close_non_negative
        CHECK (auto_close_resolved_hours >= 0);
