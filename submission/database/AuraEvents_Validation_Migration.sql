-- Apply once to the D1–D11 schema with stored payment_status and is_attended.
BEGIN;
LOCK TABLE aura_events.event, aura_events.ticket IN ACCESS EXCLUSIVE MODE;

-- Report record identifiers and their incompatible stored values before any DDL.
SELECT event_id, budget, client_paid_amount, payment_status
FROM aura_events.event
WHERE payment_status IS DISTINCT FROM CASE WHEN client_paid_amount = 0 THEN 'Unpaid'
    WHEN client_paid_amount < budget THEN 'Partial' ELSE 'Paid' END;

SELECT ticket_id, is_attended, check_in_time, sale_timestamp
FROM aura_events.ticket
WHERE is_attended IS DISTINCT FROM (check_in_time IS NOT NULL)
    OR check_in_time < sale_timestamp;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM aura_events.event
        WHERE payment_status IS DISTINCT FROM CASE WHEN client_paid_amount = 0 THEN 'Unpaid'
            WHEN client_paid_amount < budget THEN 'Partial' ELSE 'Paid' END)
        OR EXISTS (SELECT 1 FROM aura_events.ticket
            WHERE is_attended IS DISTINCT FROM (check_in_time IS NOT NULL)
                OR check_in_time < sale_timestamp) THEN
        RAISE EXCEPTION 'Inconsistent derived values. Review the reported records before migration.';
    END IF;
END;
$$;

ALTER TABLE aura_events.event
    DROP CONSTRAINT event_derived_payment_status_chk,
    DROP CONSTRAINT event_payment_status_chk,
    DROP COLUMN payment_status;

ALTER TABLE aura_events.ticket
    DROP CONSTRAINT ticket_check_in_chk,
    DROP COLUMN is_attended,
    ADD CONSTRAINT ticket_check_in_chk CHECK (check_in_time IS NULL OR check_in_time >= sale_timestamp);

CREATE OR REPLACE FUNCTION aura_events.enforce_event_rules() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    capacity_limit integer;
    organizer_active boolean;
BEGIN
    IF TG_OP = 'DELETE' THEN
        IF OLD.client_paid_amount > 0
            OR EXISTS (SELECT 1 FROM aura_events.ticket WHERE event_id = OLD.event_id)
            OR EXISTS (SELECT 1 FROM aura_events.event_speaker WHERE event_id = OLD.event_id)
            OR EXISTS (SELECT 1 FROM aura_events.event_dj WHERE event_id = OLD.event_id)
            OR EXISTS (SELECT 1 FROM aura_events.event_food WHERE event_id = OLD.event_id) THEN
            IF OLD.status IN ('Planning', 'Confirmed') THEN
                RAISE EXCEPTION 'This event has tickets, bookings, or payments. You can cancel the event instead.';
            END IF;
            RAISE EXCEPTION 'This event has tickets, bookings, or payments.';
        END IF;
        RETURN OLD;
    END IF;
    IF TG_OP = 'INSERT' THEN
        IF NEW.status <> 'Planning' THEN RAISE EXCEPTION 'New events must start in Planning.'; END IF;
        IF NEW.event_date < CURRENT_DATE THEN RAISE EXCEPTION 'A new event cannot be scheduled before today.'; END IF;
        IF NEW.client_paid_amount <> 0 THEN RAISE EXCEPTION 'Planning events cannot receive payments.'; END IF;
    ELSE
        IF NEW.status <> OLD.status AND NOT (
            (OLD.status = 'Planning' AND NEW.status IN ('Confirmed', 'Cancelled'))
            OR (OLD.status = 'Confirmed' AND NEW.status IN ('Completed', 'Cancelled'))) THEN
            RAISE EXCEPTION 'Cannot change event from % to %.', OLD.status, NEW.status;
        END IF;
        IF NEW.client_paid_amount < OLD.client_paid_amount THEN
            RAISE EXCEPTION 'Payment reversals are not supported.';
        END IF;
        IF NEW.client_paid_amount > OLD.client_paid_amount
            AND (OLD.status NOT IN ('Confirmed', 'Completed') OR NEW.status NOT IN ('Confirmed', 'Completed')) THEN
            RAISE EXCEPTION 'Payments are allowed only for Confirmed or Completed events.';
        END IF;
        IF OLD.status <> 'Planning' AND (NEW.venue_id <> OLD.venue_id OR NEW.agreed_venue_cost <> OLD.agreed_venue_cost) THEN
            RAISE EXCEPTION 'Venue and agreed prices are locked after Planning.';
        END IF;
        IF (NEW.event_date, NEW.start_time, NEW.end_time) IS DISTINCT FROM (OLD.event_date, OLD.start_time, OLD.end_time)
            AND (EXISTS (SELECT 1 FROM aura_events.ticket WHERE event_id = OLD.event_id)
                OR EXISTS (SELECT 1 FROM aura_events.event_speaker WHERE event_id = OLD.event_id)
                OR EXISTS (SELECT 1 FROM aura_events.event_dj WHERE event_id = OLD.event_id)
                OR EXISTS (SELECT 1 FROM aura_events.event_food WHERE event_id = OLD.event_id)) THEN
            RAISE EXCEPTION 'The schedule cannot change while the event has tickets or vendor bookings.';
        END IF;
        IF NEW.venue_id <> OLD.venue_id THEN
            SELECT capacity INTO capacity_limit FROM aura_events.venue WHERE venue_id = NEW.venue_id FOR NO KEY UPDATE;
            IF (SELECT count(*) FROM aura_events.ticket WHERE event_id = OLD.event_id) > capacity_limit THEN
                RAISE EXCEPTION 'This venue cannot accommodate all sold tickets.';
            END IF;
        END IF;
    END IF;
    IF NEW.status IN ('Planning', 'Confirmed') THEN
        SELECT is_active INTO organizer_active FROM aura_events."user" WHERE user_id = NEW.organizer_id FOR SHARE;
        IF organizer_active IS DISTINCT FROM TRUE THEN RAISE EXCEPTION 'Select an active organizer.'; END IF;
    END IF;
    RETURN NEW;
END;
$$;

CREATE OR REPLACE FUNCTION aura_events.enforce_ticket_rules() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    scheduled aura_events.event%ROWTYPE;
    capacity_limit integer;
    sale_changed boolean;
    check_changed boolean;
BEGIN
    NEW.ticket_barcode := aura_events.normal_barcode(NEW.ticket_barcode);
    sale_changed := TG_OP = 'INSERT';
    check_changed := NEW.check_in_time IS NOT NULL;
    IF TG_OP = 'UPDATE' THEN
        IF NEW.event_id IS DISTINCT FROM OLD.event_id THEN RAISE EXCEPTION 'A sold ticket cannot change events.'; END IF;
        IF NEW.sale_timestamp IS DISTINCT FROM OLD.sale_timestamp THEN RAISE EXCEPTION 'A sale timestamp cannot be changed.'; END IF;
        check_changed := NEW.check_in_time IS DISTINCT FROM OLD.check_in_time;
        IF OLD.check_in_time IS NOT NULL AND check_changed THEN RAISE EXCEPTION 'Ticket already checked in.'; END IF;
    END IF;
    IF NOT sale_changed AND NOT check_changed THEN RETURN NEW; END IF;
    SELECT * INTO scheduled FROM aura_events.event WHERE event_id = NEW.event_id FOR NO KEY UPDATE;
    IF scheduled.status IS DISTINCT FROM 'Confirmed' THEN
        RAISE EXCEPTION 'Choose an eligible confirmed event.';
    END IF;
    IF sale_changed THEN
        IF NEW.sale_timestamp >= scheduled.event_date + scheduled.end_time THEN
            RAISE EXCEPTION 'Ticket sales end at the scheduled event end time.';
        END IF;
        SELECT capacity INTO capacity_limit FROM aura_events.venue WHERE venue_id = scheduled.venue_id FOR NO KEY UPDATE;
        IF (SELECT count(*) FROM aura_events.ticket WHERE event_id = scheduled.event_id) >= capacity_limit THEN
            RAISE EXCEPTION 'This event is sold out.';
        END IF;
    END IF;
    IF check_changed AND (NEW.check_in_time < scheduled.event_date + scheduled.start_time
        OR NEW.check_in_time >= scheduled.event_date + scheduled.end_time OR NEW.check_in_time < NEW.sale_timestamp) THEN
        RAISE EXCEPTION 'Check-in must be within the event schedule and at or after sale.';
    END IF;
    RETURN NEW;
END;
$$;

-- Derived attributes exposed without storing duplicate values in the base tables.
CREATE VIEW aura_events.vw_event_payment_status AS
SELECT event_id,
       CASE WHEN client_paid_amount = 0 THEN 'Unpaid'
            WHEN client_paid_amount < budget THEN 'Partial'
            ELSE 'Paid' END AS payment_status
FROM aura_events.event;

CREATE VIEW aura_events.vw_ticket_attendance AS
SELECT ticket_id, (check_in_time IS NOT NULL) AS is_attended
FROM aura_events.ticket;

COMMIT;
