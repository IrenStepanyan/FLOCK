# 🚨 FLOCK — Intelligent Real-Time Evacuation and Risk-Aware Routing

French University in Armenia · Faculty of Computer Science and Applied Mathematics · Project S5

> FLOCK guides every person in a large building to a safe exit on their own phone.
> It knows where each person is (BLE beacons), where the danger is (smoke and heat sensors)
> and how crowded each exit is, and it keeps guiding even when the network fails.

### 🔗 Live demo: **https://irenstepanyan.github.io/FLOCK/**

The demo runs the project's real Python code (routing, rule engine, server logic) in the browser.
Left: the rescue dashboard. Right: the occupant app's screen. Sensors, beacons and people are simulated.
The first load takes 10–20 s.

**Try it:** pick the phone's zone → *Add 40 people* → choose a zone and *Start fire* → *Raise alarm* →
lock a door on the dashboard → turn the *network* off → tick *auto-walk*.

---

## 📖 Contents

- [What FLOCK does](#what-flock-does)
- [Architecture](#architecture)
- [Repository structure](#repository-structure)
- [How to run](#how-to-run)
- [Tests](#tests)
- [Team](#team)
- [Previous phase (S4): database and algorithm prototype](#previous-phase-s4-database-and-algorithm-prototype)

---

## What FLOCK does

| Feature | How |
|---|---|
| Automatic location | BLE beacons: UUID = building, major = floor, minor = zone; signal smoothing and hysteresis so the zone does not flicker |
| Hazard detection | Simulated smoke/heat sensors → rule engine: FIRE (risk 1.0), SMOKE, risk spread to neighbouring zones |
| Risk- and crowd-aware routing | Route cost in seconds, walking speed drops with crowd density, risky zones penalised, fire zones never entered |
| Exit balancing | Capacity-aware exit assignment: up to **35 % shorter** total evacuation time than nearest-exit routing (simulation, 400 people) |
| Accessibility | Wheelchair profile (no stairs, slower speed), screen-reader support, one arrow + one instruction |
| Works offline | The app downloads the map on entry, routes on the phone if the server is unreachable, deletes the map after leaving |
| Rescue support | One-button alarm, live dashboard, people left behind flagged (no movement in danger, overdue, or "I'm trapped") |
| Privacy and security | Random anonymous IDs, each route sent only to its owner, all input validated, server routes checked on the phone |

---

## Architecture

```
 BLE beacons ──────────────► Android app (Java + HTML screen)
                               │  offline map, zone detection, local routing
                               │  HTTPS: location, "I'm trapped" ▲ WebSocket: alarm, hazards, own route
                               ▼                                 │
 Sensor simulator ─MQTT─► Rule engine ─MQTT─► Backend (FastAPI) ─┘──► Rescue dashboard
                                               │  capacity-aware routing (flock_core)
                                               ▼
                                           PostgreSQL
```

---

## Repository structure

```
FLOCK/
├── s5/                         ← Project S5 (current system)
│   ├── flock_core/             ← building model, risk/crowd/capacity-aware routing      (Lusine)
│   ├── buildings/              ← Office Tower and Medical Center floor plans (JSON)     (Lusine)
│   ├── tools/benchmark.py      ← nearest-exit vs capacity-aware benchmark              (Lusine)
│   ├── tests/                  ← routing tests                                          (Lusine)
│   ├── backend/                ← FastAPI server, alarm, rescue, dashboard, PostgreSQL   (Iren)
│   ├── sim/                    ← sensor + occupant simulators, rule engine, beacons     (Madlen)
│   ├── android/                ← occupant app: Java logic, HTML screen, 92 unit tests   (Meri)
│   ├── demo/                   ← web demo (runs the real code in the browser)           (Meri)
│   └── requirements.txt
├── .github/workflows/pages.yml ← tests + deployment of the demo on every push to main
├── docker-compose.yml          ← PostgreSQL + Mosquitto (MQTT)
├── database/  algorithm/  presentation/   ← Project S4 (see below)
└── README.md
```

---

## How to run

### Full system (backend + simulators)

Needs Python 3.11+ and Docker.

```bash
git clone https://github.com/IrenStepanyan/FLOCK.git
cd FLOCK
docker compose up -d                      # PostgreSQL + MQTT broker

cd s5
python3 -m venv .venv && source .venv/bin/activate
pip install -r requirements.txt

MQTT_HOST=localhost uvicorn backend.main:app --port 8000   # terminal 1 → http://localhost:8000/dashboard
python -m sim.rules office_tower                            # terminal 2: rule engine
python -m sim.sensor_sim office_tower                       # terminal 3: type  fire 8
python -m sim.occupant_sim office_tower --people 40 --stuck 2   # terminal 4, then raise the alarm on the dashboard
```

The backend also runs without Docker; it then works without the database and sensors and prints a warning.

### Android app

Open `s5/android` in Android Studio, run the unit tests (right-click `test` → Run Tests), then run the app on an
emulator or phone. The emulator reaches the laptop at `10.0.2.2`; for a real phone, add the laptop's IP to
`app/src/debug/res/xml/network_security_config.xml`. Release builds accept only HTTPS.

### Web demo locally

```bash
bash s5/demo/build.sh _site
cd _site && python3 -m http.server 8080   # → http://localhost:8080
```

---

## Tests

| Part | Command | Result |
|---|---|---|
| Backend + routing (Python) | `cd s5 && python -m pytest -q backend/tests tests` | 60 passed |
| Android app (JUnit) | Android Studio → Run Tests | 92 passed |
| Routing benchmark | `cd s5 && python tools/benchmark.py` | nearest exit vs capacity-aware |

Tests run automatically on GitHub for every push to `main`; the demo is deployed only if they pass.

---

## Team

| Name | Part |
|------|------|
| Lusine Stepanyan | Building model, risk-, crowd- and capacity-aware routing, benchmark |
| Iren Stepanyan | Backend, WebSocket events, alarm, detection of people left behind, rescue dashboard |
| Madlen Minasyan | Beacons, sensor and occupant simulators, fire and smoke rule engine |
| Meri Zakaryan | Android app (positioning, offline map, routing on the phone, secure screen), integration, web demo |

**French University in Armenia** · December 2026

---

## Previous phase (S4): database and algorithm prototype

FLOCK started in Semester 4 as a SQL Server database and a Python desktop prototype by
Lusine Stepanyan, Elen Yeghiazaryan and Melanya Martirosyan
(supervisors: Varazdat Avetisyan PhD, Ghevond Gevorgyan, April 2026).

### Structure

```
database/       ← SQL Server T-SQL scripts (run in order): DB_CREATE, DB_DDL, DB_DML, DB_DQL,
                  DB_Views, DB_Indexes, DB_Triggers, DB_Stored_Procedures, DB_DCL, DB_Deploy
algorithm/      ← Tkinter visualiser: main.py, algorithms.py (Dijkstra), building.py, building2.py,
                  DataStructures_Report.pdf
presentation/   ← Database_Project.pdf, Evacuation_Management_System_Report.pdf
```

### Database

| Chapter | Content |
|---------|---------|
| DDL | 15 tables with PKs, FKs, CHECK constraints |
| DML | 40+ rows inserted per table |
| DQL | 33 queries — σ Selection, π Projection, ⋈ Join, ∪ Union, ∩ Intersection, − Difference |
| Views | 7 views for dashboards and reporting |
| Indexes | 17 indexes for query optimisation |
| Triggers | 9 triggers enforcing business rules |
| Stored Procedures | 12 reusable procedures |
| DCL | 3-tier access control (`evac_admin`, `evac_occupant`, `evac_readonly`) |

Key business rules: unique beacon UUIDs across buildings; a user location can only reference a beacon on the
correct floor; non-emergency exits are blocked when an incident is active; incidents, routes and locations are
immutable audit logs; an incident's `end_time` is set automatically when it is resolved.

### How to run (S4)

- **Database:** open SQL Server Management Studio and run the scripts in `database/` in order.
- **Visualiser:** `cd algorithm && python main.py` (no extra packages). Click a room to place yourself,
  *Find Route* to show the shortest safe path, *Add Incident* to block a room and reroute, *Reset* to clear.

| Name | S4 role |
|------|------|
| Lusine Stepanyan | algorithms.py; database design, physical implementation, algorithm |
| Elen Yeghiazaryan | building.py / building2.py; conceptual & logical design, normalisation |
| Melanya Martirosyan | main.py; physical implementation, MVP design, UML diagrams |