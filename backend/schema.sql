CREATE TABLE IF NOT EXISTS events (
    id          BIGSERIAL PRIMARY KEY,
    building_id TEXT NOT NULL,
    type        TEXT NOT NULL,
    payload     JSONB NOT NULL,
    ts          TIMESTAMPTZ DEFAULT now()
);
CREATE TABLE IF NOT EXISTS building_versions (
    building_id TEXT NOT NULL,
    version     INT  NOT NULL,
    data        JSONB NOT NULL,          -- closed edges + blocked exits at this version
    created     TIMESTAMPTZ DEFAULT now(),
    PRIMARY KEY (building_id, version)
);
CREATE TABLE IF NOT EXISTS locations (   -- live only during an emergency, wiped on ALARM_CLEARED
    user_id     TEXT PRIMARY KEY,
    building_id TEXT NOT NULL,
    node        INT,
    floor       INT,
    profile     TEXT,
    status      TEXT,                    -- ACTIVE | SAFE | TRAPPED
    updated     TIMESTAMPTZ DEFAULT now()
);
