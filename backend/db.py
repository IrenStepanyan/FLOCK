"""PostgreSQL access. Storage is best-effort: if the database is missing or down,
the backend keeps guiding people and only prints a warning (safety first, logging second)."""
import json
import os

DSN = os.getenv("DATABASE_URL")          # e.g. postgresql://flock:flock@localhost:5432/flock
_conn = None


def _exec(sql, params):
    global _conn
    if not DSN:
        return
    try:
        if _conn is None or _conn.closed:
            import psycopg
            _conn = psycopg.connect(DSN, autocommit=True, connect_timeout=2)
        _conn.execute(sql, params)
    except Exception as ex:
        _conn = None
        print("WARNING: database unavailable:", ex)


def log_event(e):
    _exec("INSERT INTO events (building_id, type, payload) VALUES (%s, %s, %s)",
          (e.building_id, e.type.value, e.to_json()))


def save_location(bid, user_id, node, floor, profile, status):
    _exec("""INSERT INTO locations (user_id, building_id, node, floor, profile, status, updated)
             VALUES (%s, %s, %s, %s, %s, %s, now())
             ON CONFLICT (user_id) DO UPDATE SET node = EXCLUDED.node, floor = EXCLUDED.floor,
               profile = EXCLUDED.profile, status = EXCLUDED.status, updated = now()""",
          (user_id, bid, node, floor, profile, status))


def delete_locations(bid):
    """Privacy rule: locations exist only during an emergency."""
    _exec("DELETE FROM locations WHERE building_id = %s", (bid,))


def save_layout_version(bid, version, data):
    _exec("INSERT INTO building_versions (building_id, version, data) VALUES (%s, %s, %s) "
          "ON CONFLICT DO NOTHING", (bid, version, json.dumps(data)))
