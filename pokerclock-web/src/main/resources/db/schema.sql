PRAGMA foreign_keys = ON;

CREATE TABLE IF NOT EXISTS blind_structure (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    name        TEXT    NOT NULL,
    description TEXT,
    builtin     INTEGER NOT NULL DEFAULT 0,
    level_count INTEGER NOT NULL DEFAULT 0,
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS blind_level (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    structure_id     INTEGER NOT NULL,
    level_order      INTEGER NOT NULL,
    is_break         INTEGER NOT NULL DEFAULT 0,
    small_blind      INTEGER NOT NULL DEFAULT 0,
    big_blind        INTEGER NOT NULL DEFAULT 0,
    ante             INTEGER NOT NULL DEFAULT 0,
    duration_seconds INTEGER NOT NULL,
    label            TEXT,
    FOREIGN KEY (structure_id) REFERENCES blind_structure (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_blind_level_structure ON blind_level (structure_id, level_order);

CREATE TABLE IF NOT EXISTS payout_template (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    name        TEXT    NOT NULL,
    description TEXT,
    builtin     INTEGER NOT NULL DEFAULT 0,
    created_at  INTEGER NOT NULL,
    updated_at  INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS payout_template_item (
    id          INTEGER PRIMARY KEY AUTOINCREMENT,
    template_id INTEGER NOT NULL,
    player_min  INTEGER NOT NULL,
    player_max  INTEGER NOT NULL,
    rank_no     INTEGER NOT NULL,
    percentage  REAL    NOT NULL,
    FOREIGN KEY (template_id) REFERENCES payout_template (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_payout_item_template ON payout_template_item (template_id, player_min, player_max, rank_no);

CREATE TABLE IF NOT EXISTS tournament (
    id                     INTEGER PRIMARY KEY AUTOINCREMENT,
    name                   TEXT    NOT NULL,
    status                 TEXT    NOT NULL DEFAULT 'DRAFT',
    structure_id           INTEGER,
    payout_template_id     INTEGER,
    buy_in_cents           INTEGER NOT NULL DEFAULT 0,
    fee_cents              INTEGER NOT NULL DEFAULT 0,
    bounty_cents           INTEGER NOT NULL DEFAULT 0,
    add_on_cents           INTEGER NOT NULL DEFAULT 0,
    add_on_chips           INTEGER NOT NULL DEFAULT 0,
    starting_stack         INTEGER NOT NULL DEFAULT 10000,
    currency_symbol        TEXT    NOT NULL DEFAULT '¥',
    table_count            INTEGER NOT NULL DEFAULT 1,
    seats_per_table        INTEGER NOT NULL DEFAULT 9,
    late_entry_until_level INTEGER NOT NULL DEFAULT 6,
    max_reentries          INTEGER NOT NULL DEFAULT 2,
    rebuy_until_level      INTEGER NOT NULL DEFAULT 8,
    addon_until_level      INTEGER NOT NULL DEFAULT 6,
    registration_closed    INTEGER NOT NULL DEFAULT 0,
    start_time             INTEGER,
    end_time               INTEGER,
    note                   TEXT,
    created_at             INTEGER NOT NULL,
    updated_at             INTEGER NOT NULL,
    FOREIGN KEY (structure_id) REFERENCES blind_structure (id),
    FOREIGN KEY (payout_template_id) REFERENCES payout_template (id)
);

CREATE INDEX IF NOT EXISTS idx_tournament_status ON tournament (status, created_at);

CREATE TABLE IF NOT EXISTS tournament_level (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    tournament_id    INTEGER NOT NULL,
    level_order      INTEGER NOT NULL,
    is_break         INTEGER NOT NULL DEFAULT 0,
    small_blind      INTEGER NOT NULL DEFAULT 0,
    big_blind        INTEGER NOT NULL DEFAULT 0,
    ante             INTEGER NOT NULL DEFAULT 0,
    duration_seconds INTEGER NOT NULL,
    label            TEXT,
    FOREIGN KEY (tournament_id) REFERENCES tournament (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_tournament_level ON tournament_level (tournament_id, level_order);

CREATE TABLE IF NOT EXISTS player (
    id         INTEGER PRIMARY KEY AUTOINCREMENT,
    name       TEXT    NOT NULL,
    phone      TEXT,
    note       TEXT,
    created_at INTEGER NOT NULL,
    updated_at INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_player_name ON player (name);

CREATE TABLE IF NOT EXISTS tournament_entry (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    tournament_id  INTEGER NOT NULL,
    player_id      INTEGER NOT NULL,
    name_snapshot  TEXT    NOT NULL,
    status         TEXT    NOT NULL DEFAULT 'ACTIVE',
    table_no       INTEGER,
    seat_no        INTEGER,
    chips          INTEGER NOT NULL DEFAULT 0,
    bounty_cents   INTEGER NOT NULL DEFAULT 0,
    rebuy_count    INTEGER NOT NULL DEFAULT 0,
    addon_count    INTEGER NOT NULL DEFAULT 0,
    entry_no       INTEGER NOT NULL DEFAULT 1,
    finish_rank    INTEGER,
    eliminated_at  INTEGER,
    created_at     INTEGER NOT NULL,
    updated_at     INTEGER NOT NULL,
    FOREIGN KEY (tournament_id) REFERENCES tournament (id) ON DELETE CASCADE,
    FOREIGN KEY (player_id) REFERENCES player (id)
);

CREATE INDEX IF NOT EXISTS idx_entry_tournament ON tournament_entry (tournament_id, status);
CREATE INDEX IF NOT EXISTS idx_entry_player ON tournament_entry (player_id);

CREATE TABLE IF NOT EXISTS ledger_entry (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    direction     TEXT    NOT NULL,
    category      TEXT    NOT NULL,
    tournament_id INTEGER NOT NULL,
    entry_id      INTEGER,
    player_id     INTEGER,
    amount_cents  INTEGER NOT NULL,
    paid          INTEGER NOT NULL DEFAULT 1,
    cancelled     INTEGER NOT NULL DEFAULT 0,
    ref_id        INTEGER,
    note          TEXT,
    created_at    INTEGER NOT NULL,
    updated_at    INTEGER NOT NULL,
    FOREIGN KEY (tournament_id) REFERENCES tournament (id) ON DELETE CASCADE,
    FOREIGN KEY (entry_id) REFERENCES tournament_entry (id) ON DELETE CASCADE,
    FOREIGN KEY (player_id) REFERENCES player (id)
);

CREATE INDEX IF NOT EXISTS idx_ledger_tournament ON ledger_entry (tournament_id, cancelled, direction);
CREATE INDEX IF NOT EXISTS idx_ledger_entry ON ledger_entry (entry_id);

CREATE TABLE IF NOT EXISTS knockout (
    id                  INTEGER PRIMARY KEY AUTOINCREMENT,
    tournament_id       INTEGER NOT NULL,
    eliminated_entry_id INTEGER NOT NULL,
    eliminator_entry_id INTEGER,
    bounty_type         TEXT    NOT NULL DEFAULT 'STANDARD',
    immediate_cents     INTEGER NOT NULL DEFAULT 0,
    carried_cents       INTEGER NOT NULL DEFAULT 0,
    created_at          INTEGER NOT NULL,
    FOREIGN KEY (tournament_id) REFERENCES tournament (id) ON DELETE CASCADE,
    FOREIGN KEY (eliminated_entry_id) REFERENCES tournament_entry (id) ON DELETE CASCADE,
    FOREIGN KEY (eliminator_entry_id) REFERENCES tournament_entry (id)
);

CREATE INDEX IF NOT EXISTS idx_knockout_tournament ON knockout (tournament_id, id);

CREATE TABLE IF NOT EXISTS timer_state (
    id               INTEGER PRIMARY KEY AUTOINCREMENT,
    tournament_id    INTEGER NOT NULL UNIQUE,
    status           TEXT    NOT NULL DEFAULT 'IDLE',
    current_level_id INTEGER,
    elapsed_ms       INTEGER NOT NULL DEFAULT 0,
    started_at       INTEGER,
    auto_advance     INTEGER NOT NULL DEFAULT 1,
    version          INTEGER NOT NULL DEFAULT 0,
    updated_at       INTEGER NOT NULL,
    FOREIGN KEY (tournament_id) REFERENCES tournament (id) ON DELETE CASCADE,
    FOREIGN KEY (current_level_id) REFERENCES tournament_level (id) ON DELETE SET NULL
);

CREATE TABLE IF NOT EXISTS event_log (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    tournament_id INTEGER,
    type          TEXT    NOT NULL,
    message       TEXT    NOT NULL,
    created_at    INTEGER NOT NULL,
    FOREIGN KEY (tournament_id) REFERENCES tournament (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_event_tournament ON event_log (tournament_id, id);

CREATE TABLE IF NOT EXISTS app_setting (
    setting_key   TEXT PRIMARY KEY,
    setting_value TEXT,
    updated_at    INTEGER NOT NULL
);

CREATE TABLE IF NOT EXISTS registration_request (
    id             INTEGER PRIMARY KEY AUTOINCREMENT,
    tournament_id  INTEGER NOT NULL,
    name           TEXT    NOT NULL,
    phone          TEXT,
    note           TEXT,
    status         TEXT    NOT NULL DEFAULT 'PENDING',
    entry_id       INTEGER,
    decision_note  TEXT,
    created_at     INTEGER NOT NULL,
    decided_at     INTEGER,
    FOREIGN KEY (tournament_id) REFERENCES tournament (id) ON DELETE CASCADE,
    FOREIGN KEY (entry_id) REFERENCES tournament_entry (id)
);

CREATE INDEX IF NOT EXISTS idx_registration_request_tournament
    ON registration_request (tournament_id, status, id);
CREATE INDEX IF NOT EXISTS idx_registration_request_phone
    ON registration_request (tournament_id, phone);

CREATE TABLE IF NOT EXISTS points_user (
    id           INTEGER PRIMARY KEY AUTOINCREMENT,
    name         TEXT    NOT NULL,
    phone        TEXT,
    note         TEXT,
    public_token TEXT    NOT NULL UNIQUE,
    balance      INTEGER NOT NULL DEFAULT 0,
    active       INTEGER NOT NULL DEFAULT 1,
    created_at   INTEGER NOT NULL,
    updated_at   INTEGER NOT NULL
);

CREATE INDEX IF NOT EXISTS idx_points_user_name ON points_user (name);

CREATE TABLE IF NOT EXISTS points_transaction (
    id            INTEGER PRIMARY KEY AUTOINCREMENT,
    user_id       INTEGER NOT NULL,
    delta         INTEGER NOT NULL,
    balance_after INTEGER NOT NULL,
    reason        TEXT,
    created_at    INTEGER NOT NULL,
    FOREIGN KEY (user_id) REFERENCES points_user (id) ON DELETE CASCADE
);

CREATE INDEX IF NOT EXISTS idx_points_transaction_user
    ON points_transaction (user_id, id);
