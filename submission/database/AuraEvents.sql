BEGIN;

CREATE SCHEMA aura_events;
SET LOCAL search_path TO aura_events, public;

CREATE TABLE "user" (
    user_id integer GENERATED ALWAYS AS IDENTITY (START WITH 1000000000) PRIMARY KEY,
    first_name text NOT NULL,
    last_name text NOT NULL,
    email text NOT NULL UNIQUE,
    phone text NOT NULL,
    password_hash text NOT NULL,
    hire_date date NOT NULL,
    role text NOT NULL,
    is_active boolean NOT NULL DEFAULT TRUE,
    CONSTRAINT user_role_chk CHECK (role IN ('Manager', 'Organizer', 'Accountant', 'Employee'))
);

CREATE TABLE client (
    client_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    client_name text NOT NULL,
    contact_person text NOT NULL,
    phone text NOT NULL,
    email text NOT NULL,
    address text NOT NULL
);

CREATE TABLE venue (
    venue_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    venue_name text NOT NULL,
    city text NOT NULL,
    address text NOT NULL,
    capacity integer NOT NULL CHECK (capacity > 0),
    rental_cost numeric(12, 2) NOT NULL CHECK (rental_cost >= 0)
);

CREATE TABLE speaker (
    speaker_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    name text NOT NULL,
    specialty text NOT NULL,
    phone text NOT NULL,
    email text NOT NULL,
    organization text
);

CREATE TABLE dj (
    dj_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    full_name text NOT NULL,
    stage_name text NOT NULL,
    phone text NOT NULL,
    music_genre text NOT NULL,
    hourly_rate numeric(12, 2) NOT NULL CHECK (hourly_rate >= 0)
);

CREATE TABLE food (
    food_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    menu_name text NOT NULL,
    category text NOT NULL CHECK (category IN ('Breakfast', 'Lunch', 'Dinner', 'Snacks')),
    cost_per_person numeric(12, 2) NOT NULL CHECK (cost_per_person >= 0),
    description text
);

CREATE TABLE event (
    event_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    client_id integer NOT NULL,
    venue_id integer NOT NULL,
    organizer_id integer NOT NULL,
    title text NOT NULL,
    event_date date NOT NULL,
    start_time time NOT NULL,
    end_time time NOT NULL,
    budget numeric(12, 2) NOT NULL CHECK (budget >= 0),
    agreed_venue_cost numeric(12, 2) NOT NULL CHECK (agreed_venue_cost >= 0),
    client_paid_amount numeric(12, 2) NOT NULL DEFAULT 0 CHECK (client_paid_amount >= 0),
    status text NOT NULL DEFAULT 'Planning',
    CONSTRAINT event_time_chk CHECK (end_time > start_time),
    CONSTRAINT event_venue_date_uq UNIQUE (venue_id, event_date),
    CONSTRAINT event_status_chk CHECK (status IN ('Planning', 'Confirmed', 'Completed', 'Cancelled'))
);

CREATE TABLE ticket (
    ticket_id integer GENERATED ALWAYS AS IDENTITY PRIMARY KEY,
    event_id integer NOT NULL,
    sold_by_user_id integer NOT NULL,
    ticket_barcode text NOT NULL UNIQUE,
    ticket_type text NOT NULL CHECK (ticket_type IN ('Regular', 'VIP', 'Student')),
    price numeric(12, 2) NOT NULL CHECK (price >= 0),
    buyer_name text NOT NULL,
    buyer_phone text NOT NULL,
    payment_method text NOT NULL CHECK (payment_method IN ('Cash', 'POS', 'Cheque')),
    sale_timestamp timestamp NOT NULL DEFAULT CURRENT_TIMESTAMP,
    check_in_time timestamp,
	    CONSTRAINT ticket_check_in_chk CHECK (
        check_in_time IS NULL OR check_in_time >= sale_timestamp
    )
);

CREATE TABLE event_speaker (
    event_id integer NOT NULL,
    speaker_id integer NOT NULL,
    session_time time NOT NULL,
    topic text NOT NULL,
    agreed_fee numeric(12, 2) NOT NULL CHECK (agreed_fee >= 0),
    PRIMARY KEY (event_id, speaker_id, session_time)
);

CREATE TABLE event_dj (
    event_id integer NOT NULL,
    dj_id integer NOT NULL,
    performance_start time NOT NULL,
    performance_end time NOT NULL,
    agreed_cost numeric(12, 2) NOT NULL CHECK (agreed_cost >= 0),
    PRIMARY KEY (event_id, dj_id),
    CONSTRAINT event_dj_time_chk CHECK (performance_end > performance_start)
);

CREATE TABLE event_food (
    event_id integer NOT NULL,
    food_id integer NOT NULL,
    serving_time time NOT NULL,
    servings_count integer NOT NULL CHECK (servings_count > 0),
    agreed_unit_cost numeric(12, 2) NOT NULL CHECK (agreed_unit_cost >= 0),
    special_notes text,
    PRIMARY KEY (event_id, food_id, serving_time)
);

ALTER TABLE event
    ADD CONSTRAINT event_client_fk FOREIGN KEY (client_id) REFERENCES client (client_id),
    ADD CONSTRAINT event_venue_fk FOREIGN KEY (venue_id) REFERENCES venue (venue_id),
    ADD CONSTRAINT event_organizer_fk FOREIGN KEY (organizer_id) REFERENCES "user" (user_id);

ALTER TABLE ticket
    ADD CONSTRAINT ticket_event_fk FOREIGN KEY (event_id) REFERENCES event (event_id),
    ADD CONSTRAINT ticket_seller_fk FOREIGN KEY (sold_by_user_id) REFERENCES "user" (user_id);

ALTER TABLE event_speaker
    ADD CONSTRAINT event_speaker_event_fk FOREIGN KEY (event_id) REFERENCES event (event_id),
    ADD CONSTRAINT event_speaker_speaker_fk FOREIGN KEY (speaker_id) REFERENCES speaker (speaker_id);

ALTER TABLE event_dj
    ADD CONSTRAINT event_dj_event_fk FOREIGN KEY (event_id) REFERENCES event (event_id),
    ADD CONSTRAINT event_dj_dj_fk FOREIGN KEY (dj_id) REFERENCES dj (dj_id);

ALTER TABLE event_food
    ADD CONSTRAINT event_food_event_fk FOREIGN KEY (event_id) REFERENCES event (event_id),
    ADD CONSTRAINT event_food_food_fk FOREIGN KEY (food_id) REFERENCES food (food_id);

CREATE FUNCTION check_staff_assignment() RETURNS trigger
LANGUAGE plpgsql
SET search_path = aura_events, pg_catalog
AS $$
DECLARE
    staff_id integer;
    required_role text;
    actual_role text;
BEGIN
    IF TG_TABLE_NAME = 'event' THEN
        staff_id := NEW.organizer_id;
        required_role := 'Organizer';
    ELSE
        staff_id := NEW.sold_by_user_id;
        required_role := 'Employee';
    END IF;

    SELECT role INTO actual_role
    FROM "user"
    WHERE user_id = staff_id
    FOR SHARE;

    IF actual_role IS DISTINCT FROM required_role THEN
        RAISE EXCEPTION 'User % must have role %', staff_id, required_role
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER event_check_organizer
BEFORE INSERT OR UPDATE OF organizer_id ON event
FOR EACH ROW EXECUTE FUNCTION check_staff_assignment();

CREATE TRIGGER ticket_check_seller
BEFORE INSERT OR UPDATE OF sold_by_user_id ON ticket
FOR EACH ROW EXECUTE FUNCTION check_staff_assignment();

CREATE FUNCTION protect_assigned_staff_role() RETURNS trigger
LANGUAGE plpgsql
SET search_path = aura_events, pg_catalog
AS $$
BEGIN
    IF (OLD.role = 'Organizer' AND EXISTS (
        SELECT 1 FROM event WHERE organizer_id = OLD.user_id
    )) OR (OLD.role = 'Employee' AND EXISTS (
        SELECT 1 FROM ticket WHERE sold_by_user_id = OLD.user_id
    )) THEN
        RAISE EXCEPTION 'User % has records tied to role %', OLD.user_id, OLD.role
            USING ERRCODE = '23514';
    END IF;

    RETURN NEW;
END;
$$;

CREATE TRIGGER user_protect_assigned_role
BEFORE UPDATE OF role ON "user"
FOR EACH ROW WHEN (OLD.role IS DISTINCT FROM NEW.role)
EXECUTE FUNCTION protect_assigned_staff_role();

CREATE VIEW vw_event_financial_summary AS
WITH speaker_costs AS (
    SELECT event_id, SUM(agreed_fee) AS total
    FROM event_speaker GROUP BY event_id
), dj_costs AS (
    SELECT event_id, SUM(agreed_cost) AS total
    FROM event_dj GROUP BY event_id
), food_costs AS (
    SELECT event_id, SUM(servings_count * agreed_unit_cost) AS total
    FROM event_food GROUP BY event_id
), ticket_sales AS (
    SELECT event_id, SUM(price) AS total
    FROM ticket GROUP BY event_id
), summary AS (
    SELECT e.event_id, e.title,
           e.end_time - e.start_time AS duration,
           e.budget, e.client_paid_amount,
           e.budget - e.client_paid_amount AS remaining_balance,
           e.agreed_venue_cost
               + COALESCE(s.total, 0)
               + COALESCE(d.total, 0)
               + COALESCE(f.total, 0) AS total_expenses,
           COALESCE(t.total, 0) AS ticket_revenue
    FROM event AS e
    LEFT JOIN speaker_costs AS s ON s.event_id = e.event_id
    LEFT JOIN dj_costs AS d ON d.event_id = e.event_id
    LEFT JOIN food_costs AS f ON f.event_id = e.event_id
    LEFT JOIN ticket_sales AS t ON t.event_id = e.event_id
)
SELECT summary.*,
       client_paid_amount + ticket_revenue - total_expenses AS net_profit
FROM summary;

INSERT INTO "user" (first_name, last_name, email, phone, password_hash, hire_date, role) VALUES
    ('Yasmeen', 'Arafat', 'yasmeen.arafat@gmail.com', '0590000001', 'demo-hash-1', '2025-01-10', 'Manager'),
    ('Meera', 'Dwikat', 'meera.dwikat@gmail.com', '0590000002', 'demo-hash-2', '2025-02-11', 'Organizer'),
    ('Ahmad', 'Khalil', 'ahmad.khalil@gmail.com', '0590000003', 'demo-hash-3', '2025-03-12', 'Employee'),
    ('Nagham', 'Dwikat', 'nagham.dwikat@gmail.com', '0590000004', 'demo-hash-4', '2025-04-13', 'Accountant'),
    ('Mohammad', 'Ali', 'mohammad.ali@gmail.com', '0590000005', 'demo-hash-5', '2025-05-14', 'Employee');

INSERT INTO client (client_name, contact_person, phone, email, address) VALUES
        ('Lana Shouli', 'Lana Shouli', '0591000001', 'lana.shouli@gmail.com', 'Nablus'),
    ('Green Circle', 'Fadi', '0591000002', 'greencircle@gmail.com', 'Ramallah'),
    ('Campus Club', 'Hala', '0591000003', 'campusclub@gmail.com', 'Nablus'),
    ('Olive Studio', 'Sami', '0591000004', 'olivestudio@gmail.com', 'Tulkarm'),
    ('Horizon Group', 'Dina', '0591000005', 'horizongroup@gmail.com', 'Jenin');

INSERT INTO venue (venue_name, city, address, capacity, rental_cost) VALUES
    ('Cedar Hall', 'Nablus', 'Main Street', 150, 800),
    ('Olive Hall', 'Ramallah', 'Garden Street', 200, 1000),
    ('Campus Auditorium', 'Nablus', 'University Street', 250, 600),
    ('Sunset Center', 'Tulkarm', 'Market Street', 120, 450),
    ('Horizon Hall', 'Jenin', 'Station Street', 180, 700);

INSERT INTO speaker (name, specialty, phone, email, organization) VALUES
    ('Mellisa Odeh', 'Software', '0592000001', 'mellisa.odeh@gmail.com', 'North Tech'),
    ('Farah Jawabreh', 'Sustainability', '0592000002', 'farah.jawabreh@gmail.com', 'Green Circle'),
    ('Mayar', 'Career Planning', '0592000003', 'mayar@gmail.com', 'Campus Club'),
    ('Suha', 'Design', '0592000004', 'suha@gmail.com', 'Olive Studio'),
    ('Angham', 'Entrepreneurship', '0592000005', 'angham@gmail.com', 'Horizon Group');

INSERT INTO dj (full_name, stage_name, phone, music_genre, hourly_rate) VALUES
    ('Thaer Saleh', 'DJ Thaer', '0593000001', 'Pop', 160),
    ('Mona Saad', 'DJ Mona', '0593000002', 'House', 140),
        ('Sohaib Eid', 'DJ Sohaib', '0593000003', 'Hip Hop', 110),
    ('Leen Musa', 'DJ Leen', '0593000004', 'Indie', 140),
    ('Samir Nasser', 'DJ Samir', '0593000005', 'Electronic', 180);

INSERT INTO food (menu_name, category, cost_per_person, description) VALUES
    ('Morning Buffet', 'Breakfast', 8, 'Pastries, fruit and coffee'),
    ('Garden Lunch', 'Lunch', 15, 'Sandwiches and salads'),
    ('Olive Dinner', 'Dinner', 24, 'Rice, chicken and vegetables'),
    ('Snack Box', 'Snacks', 5, 'Juice and cookies'),
    ('Evening Buffet', 'Dinner', 20, 'Mixed hot dishes');

INSERT INTO event (
    client_id, venue_id, organizer_id, title, event_date, start_time, end_time,
    budget, agreed_venue_cost, client_paid_amount, status
) VALUES
    (1, 1, 1000000001, 'Tech Meetup', '2026-11-10', '09:00', '14:00', 2500, 750, 2500, 'Completed'),
    (2, 2, 1000000001, 'Green Forum', '2026-11-20', '10:00', '16:00', 3500, 950, 1700, 'Completed'),
    (3, 3, 1000000001, 'Career Day', '2026-12-02', '09:00', '15:00', 2800, 550, 2800, 'Confirmed'),
    (4, 4, 1000000001, 'Design Showcase', '2026-12-10', '17:00', '22:00', 3200, 420, 1000, 'Confirmed'),
    (5, 5, 1000000001, 'Founder Night', '2026-12-18', '18:00', '23:00', 4500, 650, 0, 'Planning');

INSERT INTO event_speaker (event_id, speaker_id, session_time, topic, agreed_fee) VALUES
    (1, 1, '10:00', 'Building a First App', 200),
    (2, 2, '11:00', 'Sustainable Events', 250),
    (3, 3, '10:30', 'Preparing for Interviews', 175),
    (4, 4, '18:00', 'Visual Identity', 225),
    (5, 5, '19:00', 'From Idea to Launch', 300);

INSERT INTO event_dj (event_id, dj_id, performance_start, performance_end, agreed_cost) VALUES
    (1, 1, '12:30', '13:30', 150),
    (2, 2, '14:00', '15:30', 200),
    (3, 3, '13:30', '14:30', 100),
    (4, 4, '20:00', '22:00', 260),
    (5, 5, '21:00', '23:00', 320);

INSERT INTO event_food (
    event_id, food_id, serving_time, servings_count, agreed_unit_cost, special_notes
) VALUES
    (1, 1, '09:15', 70, 7.50, 'Include coffee'),
    (2, 2, '12:30', 100, 14.00, 'Include vegetarian options'),
    (3, 4, '11:45', 120, 4.50, NULL),
    (4, 3, '19:00', 75, 22.00, 'Keep sauces separate'),
    (5, 5, '20:00', 105, 18.00, NULL);

INSERT INTO ticket (
    event_id, sold_by_user_id, ticket_barcode, ticket_type, price,
    buyer_name, buyer_phone, payment_method, sale_timestamp
) VALUES
    (1, 1000000002, 'AURA-0001', 'Regular', 25, 'Majd', '0594000001', 'Cash', '2026-11-08 12:30'),
    (1, 1000000004, 'AURA-0002', 'VIP', 60, 'Yazan Issa', '0594000002', 'POS', '2026-11-09 13:00'),
    (2, 1000000004, 'AURA-0003', 'Regular', 30, 'Hind Jamal', '0594000003', 'Cheque', '2026-11-18 16:30'),
    (3, 1000000002, 'AURA-0004', 'Student', 12, 'Noor Ahmad', '0594000004', 'Cash', '2026-11-25 11:00'),
    (4, 1000000004, 'AURA-0005', 'VIP', 70, 'Sara Saad', '0594000005', 'POS', '2026-11-27 15:45');

UPDATE ticket
SET check_in_time = '2026-11-10 09:00'
WHERE ticket_barcode = 'AURA-0001';

-- Historical examples are loaded before operational triggers.
-- Business rule constraints
CREATE FUNCTION aura_events.clean_text(value text) RETURNS text
LANGUAGE sql IMMUTABLE STRICT AS $$
    SELECT regexp_replace(value, '^[[:space:]]+|[[:space:]]+$', '', 'g')
$$;

CREATE FUNCTION aura_events.valid_text(value text, maximum integer) RETURNS boolean
LANGUAGE sql IMMUTABLE STRICT AS $$
    SELECT value = aura_events.clean_text(value) AND char_length(value) BETWEEN 1 AND maximum
$$;

CREATE FUNCTION aura_events.valid_email(value text) RETURNS boolean
LANGUAGE sql IMMUTABLE STRICT AS $$
    SELECT aura_events.valid_text(value, 100) AND value ~ '^[^[:space:]@]+@[^[:space:]@]+[.][^[:space:]@]+$'
$$;

CREATE FUNCTION aura_events.valid_phone(value text) RETURNS boolean
LANGUAGE sql IMMUTABLE STRICT AS $$
    SELECT value = aura_events.clean_text(value) AND value ~ '^[+]?[0-9 ()-]+$'
       AND char_length(regexp_replace(value, '[^0-9]', '', 'g')) BETWEEN 7 AND 10
$$;

CREATE FUNCTION aura_events.normal_barcode(value text) RETURNS text
LANGUAGE sql IMMUTABLE STRICT AS $$
    SELECT upper(aura_events.clean_text(value))
$$;

ALTER TABLE aura_events."user" ADD CONSTRAINT user_text_rules_chk CHECK (
    aura_events.valid_text(first_name, 100) AND aura_events.valid_text(last_name, 100)
    AND aura_events.valid_email(email) AND aura_events.valid_phone(phone)
    AND aura_events.clean_text(password_hash) <> '');
CREATE UNIQUE INDEX user_email_case_uq ON aura_events."user" (lower(email));
ALTER TABLE aura_events.client ADD CONSTRAINT client_text_rules_chk CHECK (
    aura_events.valid_text(client_name, 100) AND aura_events.valid_text(contact_person, 100)
    AND aura_events.valid_text(address, 255) AND aura_events.valid_email(email) AND aura_events.valid_phone(phone));
ALTER TABLE aura_events.venue ADD CONSTRAINT venue_text_rules_chk CHECK (
    aura_events.valid_text(venue_name, 100) AND aura_events.valid_text(city, 100)
    AND aura_events.valid_text(address, 255));
ALTER TABLE aura_events.speaker ADD CONSTRAINT speaker_text_rules_chk CHECK (
    aura_events.valid_text(name, 100) AND aura_events.valid_text(specialty, 100)
    AND aura_events.valid_email(email) AND aura_events.valid_phone(phone)
    AND (organization IS NULL OR aura_events.valid_text(organization, 100)));
ALTER TABLE aura_events.dj ADD CONSTRAINT dj_text_rules_chk CHECK (
    aura_events.valid_text(full_name, 100) AND aura_events.valid_text(stage_name, 100)
    AND aura_events.valid_text(music_genre, 100) AND aura_events.valid_phone(phone));
ALTER TABLE aura_events.food ADD CONSTRAINT food_text_rules_chk CHECK (
    aura_events.valid_text(menu_name, 100) AND (description IS NULL OR aura_events.valid_text(description, 255)));
ALTER TABLE aura_events.event_speaker ADD CONSTRAINT event_speaker_topic_chk CHECK (aura_events.valid_text(topic, 100));
ALTER TABLE aura_events.event_food ADD CONSTRAINT event_food_notes_chk CHECK (
    special_notes IS NULL OR aura_events.valid_text(special_notes, 255));
ALTER TABLE aura_events.event
    ADD CONSTRAINT event_title_text_chk CHECK (aura_events.valid_text(title, 100)),
    ADD CONSTRAINT event_paid_within_budget_chk CHECK (client_paid_amount <= budget);
ALTER TABLE aura_events.ticket
    ADD CONSTRAINT ticket_buyer_text_chk CHECK (
        aura_events.valid_text(buyer_name, 100) AND aura_events.valid_phone(buyer_phone)),
    ADD CONSTRAINT ticket_normal_barcode_chk CHECK (
        ticket_barcode <> '' AND ticket_barcode = aura_events.normal_barcode(ticket_barcode));

CREATE FUNCTION aura_events.normalize_optional_text() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    CASE TG_TABLE_NAME
        WHEN 'speaker' THEN NEW.organization := nullif(aura_events.clean_text(NEW.organization), '');
        WHEN 'food' THEN NEW.description := nullif(aura_events.clean_text(NEW.description), '');
        WHEN 'event_food' THEN NEW.special_notes := nullif(aura_events.clean_text(NEW.special_notes), '');
    END CASE;
    RETURN NEW;
END;
$$;
CREATE TRIGGER speaker_optional_text BEFORE INSERT OR UPDATE OF organization ON aura_events.speaker
FOR EACH ROW EXECUTE FUNCTION aura_events.normalize_optional_text();
CREATE TRIGGER food_optional_text BEFORE INSERT OR UPDATE OF description ON aura_events.food
FOR EACH ROW EXECUTE FUNCTION aura_events.normalize_optional_text();
CREATE TRIGGER event_food_optional_text BEFORE INSERT OR UPDATE OF special_notes ON aura_events.event_food
FOR EACH ROW EXECUTE FUNCTION aura_events.normalize_optional_text();

CREATE FUNCTION aura_events.enforce_event_rules() RETURNS trigger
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
CREATE TRIGGER event_business_rules BEFORE INSERT OR UPDATE OR DELETE ON aura_events.event
FOR EACH ROW EXECUTE FUNCTION aura_events.enforce_event_rules();

CREATE FUNCTION aura_events.lock_vendor_booking() RETURNS trigger
LANGUAGE plpgsql AS $$
DECLARE
    linked_event record;
    old_id integer;
    new_id integer;
BEGIN
    IF TG_OP <> 'INSERT' THEN old_id := OLD.event_id; END IF;
    IF TG_OP <> 'DELETE' THEN new_id := NEW.event_id; END IF;
    FOR linked_event IN
        SELECT status, event_date FROM aura_events.event WHERE event_id IN (old_id, new_id)
        ORDER BY event_id FOR NO KEY UPDATE
    LOOP
        IF linked_event.status <> 'Planning' OR linked_event.event_date < CURRENT_DATE THEN
            RAISE EXCEPTION 'Vendor bookings can be changed only for current Planning events.';
        END IF;
    END LOOP;
    IF TG_OP = 'DELETE' THEN RETURN OLD; END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER event_speaker_lock BEFORE INSERT OR UPDATE OR DELETE ON aura_events.event_speaker
FOR EACH ROW EXECUTE FUNCTION aura_events.lock_vendor_booking();
CREATE TRIGGER event_dj_lock BEFORE INSERT OR UPDATE OR DELETE ON aura_events.event_dj
FOR EACH ROW EXECUTE FUNCTION aura_events.lock_vendor_booking();
CREATE TRIGGER event_food_lock BEFORE INSERT OR UPDATE OR DELETE ON aura_events.event_food
FOR EACH ROW EXECUTE FUNCTION aura_events.lock_vendor_booking();

CREATE FUNCTION aura_events.protect_active_organizer() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF OLD.role = 'Organizer' AND OLD.is_active AND NOT NEW.is_active
        AND EXISTS (SELECT 1 FROM aura_events.event WHERE organizer_id = OLD.user_id AND status IN ('Planning', 'Confirmed')) THEN
        RAISE EXCEPTION 'Reassign their events first.';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER user_active_organizer BEFORE UPDATE OF is_active ON aura_events."user"
FOR EACH ROW EXECUTE FUNCTION aura_events.protect_active_organizer();

CREATE FUNCTION aura_events.enforce_ticket_rules() RETURNS trigger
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
CREATE TRIGGER ticket_business_rules BEFORE INSERT OR UPDATE ON aura_events.ticket
FOR EACH ROW EXECUTE FUNCTION aura_events.enforce_ticket_rules();

CREATE FUNCTION aura_events.protect_venue_capacity() RETURNS trigger
LANGUAGE plpgsql AS $$
BEGIN
    IF NEW.capacity < OLD.capacity AND EXISTS (
        SELECT 1 FROM aura_events.event e JOIN aura_events.ticket t ON t.event_id = e.event_id
        WHERE e.venue_id = OLD.venue_id GROUP BY e.event_id HAVING count(*) > NEW.capacity
    ) THEN
        RAISE EXCEPTION 'Capacity must cover the tickets already sold.';
    END IF;
    RETURN NEW;
END;
$$;
CREATE TRIGGER venue_capacity_guard BEFORE UPDATE OF capacity ON aura_events.venue
FOR EACH ROW EXECUTE FUNCTION aura_events.protect_venue_capacity();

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

SELECT *
FROM aura_events.vw_event_financial_summary
ORDER BY event_id;