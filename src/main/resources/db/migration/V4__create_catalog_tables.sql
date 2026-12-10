CREATE TABLE state (
    id           smallint    PRIMARY KEY,
    abbreviation char(2)     NOT NULL,
    name         varchar(60) NOT NULL,
    CONSTRAINT uq_state_abbreviation UNIQUE (abbreviation)
);

CREATE TABLE city (
    id              integer      PRIMARY KEY,
    state_id        smallint     NOT NULL REFERENCES state (id),
    name            varchar(120) NOT NULL,
    normalized_name varchar(120) NOT NULL
);

CREATE INDEX idx_city_state_normalized_name ON city (state_id, normalized_name);

CREATE TABLE category (
    id   smallint    PRIMARY KEY,
    name varchar(60) NOT NULL,
    slug varchar(60) NOT NULL,
    CONSTRAINT uq_category_name UNIQUE (name),
    CONSTRAINT uq_category_slug UNIQUE (slug)
);

CREATE TABLE event (
    id              uuid         PRIMARY KEY,
    organizer_id    uuid         NOT NULL REFERENCES organizer_profile (account_id),
    name            varchar(150) NOT NULL,
    normalized_name varchar(150) NOT NULL,
    description     text,
    image_key       varchar(255),
    category_id     smallint     NOT NULL REFERENCES category (id),
    city_id         integer      NOT NULL REFERENCES city (id),
    venue_name      varchar(150) NOT NULL,
    venue_address   varchar(255) NOT NULL,
    starts_at       timestamptz  NOT NULL,
    status          varchar(20)  NOT NULL,
    first_sale_at   timestamptz,
    created_at      timestamptz  NOT NULL DEFAULT now(),
    updated_at      timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_event_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CANCELED'))
);

CREATE INDEX idx_event_organizer ON event (organizer_id);

CREATE TABLE lot (
    id                uuid         PRIMARY KEY,
    event_id          uuid         NOT NULL REFERENCES event (id),
    name              varchar(100) NOT NULL,
    price_cents       integer      NOT NULL,
    total_quantity    integer      NOT NULL,
    reserved_quantity integer      NOT NULL DEFAULT 0,
    sold_quantity     integer      NOT NULL DEFAULT 0,
    sales_start_at    timestamptz,
    sales_end_at      timestamptz,
    status            varchar(20)  NOT NULL,
    version           integer      NOT NULL DEFAULT 0,
    created_at        timestamptz  NOT NULL DEFAULT now(),
    updated_at        timestamptz  NOT NULL DEFAULT now(),
    CONSTRAINT ck_lot_status CHECK (status IN ('DRAFT', 'PUBLISHED', 'CLOSED', 'CANCELED')),
    CONSTRAINT ck_lot_price_positive CHECK (price_cents > 0),
    CONSTRAINT ck_lot_total_positive CHECK (total_quantity > 0),
    CONSTRAINT ck_lot_reserved_not_negative CHECK (reserved_quantity >= 0),
    CONSTRAINT ck_lot_sold_not_negative CHECK (sold_quantity >= 0),
    CONSTRAINT ck_lot_stock CHECK (reserved_quantity + sold_quantity <= total_quantity),
    CONSTRAINT ck_lot_period_order CHECK (
    sales_start_at IS NULL OR sales_end_at IS NULL OR sales_start_at < sales_end_at),
    CONSTRAINT ck_lot_period_required CHECK (
    status = 'DRAFT' OR (sales_start_at IS NOT NULL AND sales_end_at IS NOT NULL))
);

CREATE INDEX idx_lot_event ON lot (event_id);