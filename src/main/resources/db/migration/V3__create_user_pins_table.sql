CREATE TABLE user_pins (
    user_id          INTEGER      NOT NULL,
    pin_hash         VARCHAR(100) NOT NULL,
    failed_attempts  INTEGER      NOT NULL DEFAULT 0,
    locked_until     TIMESTAMPTZ,
    version          BIGINT       NOT NULL DEFAULT 0,
    created_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),
    updated_at       TIMESTAMPTZ  NOT NULL DEFAULT now(),

    CONSTRAINT pk_user_pins          PRIMARY KEY (user_id),
    CONSTRAINT fk_user_pins_user     FOREIGN KEY (user_id) REFERENCES users (id),
    CONSTRAINT ck_user_pins_attempts CHECK (failed_attempts >= 0)
);