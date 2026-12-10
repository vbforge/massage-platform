CREATE TABLE users (
                       id            BIGINT       NOT NULL AUTO_INCREMENT,
                       email         VARCHAR(190) NOT NULL,
                       password_hash VARCHAR(100) NOT NULL,
                       full_name     VARCHAR(120) NOT NULL,
                       phone         VARCHAR(30),
                       role          VARCHAR(10)  NOT NULL,
                       created_at    DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                       PRIMARY KEY (id),
                       CONSTRAINT uk_users_email UNIQUE (email),
                       CONSTRAINT ck_users_role CHECK (role IN ('CLIENT', 'OWNER'))
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE salons (
                        id          BIGINT       NOT NULL AUTO_INCREMENT,
                        owner_id    BIGINT       NOT NULL,
                        name        VARCHAR(120) NOT NULL,
                        city        VARCHAR(80)  NOT NULL,
                        description VARCHAR(2000),
                        phone       VARCHAR(30),
                        created_at  DATETIME(6)  NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                        PRIMARY KEY (id),
                        CONSTRAINT uk_salons_owner UNIQUE (owner_id),
                        CONSTRAINT fk_salons_owner FOREIGN KEY (owner_id) REFERENCES users (id)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_salons_city ON salons (city);

CREATE TABLE services (
                          id               BIGINT         NOT NULL AUTO_INCREMENT,
                          salon_id         BIGINT         NOT NULL,
                          name             VARCHAR(120)   NOT NULL,
                          description      VARCHAR(1000),
                          duration_minutes INT            NOT NULL,
                          price            DECIMAL(10, 2) NOT NULL,
                          active           BOOLEAN        NOT NULL DEFAULT TRUE,
                          created_at       DATETIME(6)    NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                          PRIMARY KEY (id),
                          CONSTRAINT fk_services_salon FOREIGN KEY (salon_id) REFERENCES salons (id) ON DELETE CASCADE,
                          CONSTRAINT ck_services_duration CHECK (duration_minutes BETWEEN 15 AND 480),
                          CONSTRAINT ck_services_price CHECK (price >= 0)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_services_salon ON services (salon_id);

-- day_of_week: 1 = Monday ... 7 = Sunday (java.time.DayOfWeek)
CREATE TABLE working_hours (
                               id          BIGINT   NOT NULL AUTO_INCREMENT,
                               salon_id    BIGINT   NOT NULL,
                               day_of_week TINYINT  NOT NULL,
                               open_time   TIME     NOT NULL,
                               close_time  TIME     NOT NULL,
                               PRIMARY KEY (id),
                               CONSTRAINT uk_working_hours_day UNIQUE (salon_id, day_of_week),
                               CONSTRAINT fk_working_hours_salon FOREIGN KEY (salon_id) REFERENCES salons (id) ON DELETE CASCADE,
                               CONSTRAINT ck_working_hours_day CHECK (day_of_week BETWEEN 1 AND 7),
                               CONSTRAINT ck_working_hours_range CHECK (open_time < close_time)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE subscriptions (
                               id         BIGINT      NOT NULL AUTO_INCREMENT,
                               client_id  BIGINT      NOT NULL,
                               salon_id   BIGINT      NOT NULL,
                               created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                               PRIMARY KEY (id),
                               CONSTRAINT uk_subscriptions UNIQUE (client_id, salon_id),
                               CONSTRAINT fk_subscriptions_client FOREIGN KEY (client_id) REFERENCES users (id) ON DELETE CASCADE,
                               CONSTRAINT fk_subscriptions_salon FOREIGN KEY (salon_id) REFERENCES salons (id) ON DELETE CASCADE
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE TABLE reservations (
                              id         BIGINT      NOT NULL AUTO_INCREMENT,
                              salon_id   BIGINT      NOT NULL,
                              client_id  BIGINT      NOT NULL,
                              service_id BIGINT      NOT NULL,
                              start_at   DATETIME(6) NOT NULL,
                              end_at     DATETIME(6) NOT NULL,
                              status     VARCHAR(12) NOT NULL DEFAULT 'PENDING',
                              note       VARCHAR(500),
                              created_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6),
                              updated_at DATETIME(6) NOT NULL DEFAULT CURRENT_TIMESTAMP(6) ON UPDATE CURRENT_TIMESTAMP(6),
                              PRIMARY KEY (id),
                              CONSTRAINT fk_reservations_salon FOREIGN KEY (salon_id) REFERENCES salons (id),
                              CONSTRAINT fk_reservations_client FOREIGN KEY (client_id) REFERENCES users (id) ON DELETE CASCADE,
                              CONSTRAINT fk_reservations_service FOREIGN KEY (service_id) REFERENCES services (id),
                              CONSTRAINT ck_reservations_status CHECK (status IN ('PENDING', 'CONFIRMED', 'DENIED', 'CANCELLED')),
                              CONSTRAINT ck_reservations_range CHECK (start_at < end_at)
) ENGINE = InnoDB DEFAULT CHARSET = utf8mb4;

CREATE INDEX idx_reservations_salon_start ON reservations (salon_id, start_at);
CREATE INDEX idx_reservations_client ON reservations (client_id);