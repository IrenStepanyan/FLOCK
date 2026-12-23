# Madlen's part: beacons, simulators, fire and smoke rules

These modules let the team test FLOCK without real smoke or a crowd.

## File layout (new files only)

    FLOCK/
    └── s5/
        ├── sim/                       feature code
        │   ├── __init__.py            marks the folder as a Python package
        │   ├── beacon_calibration.py  finds beacons and measures their signal at 1 m
        │   ├── rules.py               sensor readings -> SAFE / SMOKE / FIRE + risk
        │   ├── sensor_sim.py          one virtual smoke/heat sensor per zone
        │   └── occupant_sim.py        virtual people who walk their routes
        ├── docs/README.md             this file
        └── requirements/sim.txt       Python packages for sim/

## How it connects

    sensor_sim --SENSOR_READING--> rules --ZONE_STATE--> backend --> app, dashboard
    occupant_sim <---- location and route requests ----> backend

The first two arrows go through the MQTT broker (Mosquitto).

## Rules

| Reading                               | State | Zone risk           | Direct neighbours |
|---------------------------------------|-------|---------------------|-------------------|
| smoke >= 0.6 and temperature >= 60 °C | FIRE  | 1.0                 | half of the risk  |
| smoke >= 0.3                          | SMOKE | smoke value, max 0.7 | half of the risk |
| smoke below 0.3                       | SAFE  | 0.0                 | none              |

A neighbour keeps the larger of its own risk and the spread value. It is labelled
SMOKE if that value is 0.3 or more. Zones with risk 0.8 or more are closed to routes.

## Changes to existing code

No existing file was modified. The simulators only use `flock_core`, the building
files and the backend's endpoints.

Differences from the implementation guide, inside the new files:

1. `occupant_sim.py` uses a random UUID for each person. The backend refuses
   other IDs (HTTP 422), so the guide's `sim-00` IDs would fail.
2. `occupant_sim.py` stops with a clear error if the server refuses a location,
   and waits at most 5 s for each request.
3. `sensor_sim.py` ignores a bare `clear` instead of crashing.
4. The guide's single `s5/requirements.txt` is replaced by `requirements/sim.txt`,
   which lists only what these modules need.

## Known issue outside this part (for Iren)

The server is in `FLOCK/backend/`, but its code, its tests and `docker-compose.yml`
expect `s5/backend/`. Until the folder is moved, the server cannot load the
buildings and `occupant_sim` has nothing to talk to. Suggested fix, in its own
pull request and agreed with Iren: `git mv backend s5/backend`

## Run

Needs Python 3.11+, an MQTT broker on localhost:1883 and, for `occupant_sim`,
the backend on port 8000 with `MQTT_HOST=localhost`. All commands run from `s5/`.

    pip install -r requirements/sim.txt
    python -m sim.rules office_tower          # terminal 1
    python -m sim.sensor_sim office_tower     # terminal 2, then type: fire 0
    python -m sim.occupant_sim office_tower   # terminal 3, then raise the alarm
    python -m sim.beacon_calibration list     # needs real beacons and Bluetooth

Expected after `fire 0`: Main Lobby FIRE 1.0, neighbouring zones SMOKE 0.5.
A person who is stuck appears on the rescue panel after 20 s without moving in a
risky zone, or 90 s after the alarm.

## Limits

Thresholds are not validated against real sensors. The rule engine does not check
incoming messages or notice a sensor that has stopped reporting.
