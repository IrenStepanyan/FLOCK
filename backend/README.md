docker-compose.yml        PostgreSQL 16 + Mosquitto (MQTT) in Docker

s5/backend/

  main.py                 the server: state, REST endpoints, WebSocket, MQTT bridge
  
  validation.py           NEW: UUID and profile rules
  
  db.py                   PostgreSQL logging, best-effort (server keeps working if the DB is down)
  
  rescue.py               decides who is "left behind" for the rescue panel
  
  schema.sql              3 tables: events, building_versions, locations
  
  static/dashboard.html   operator page: map, alarm button, rescue panel, alerts
  
  tests/                  conftest + validation tests + WebSocket privacy tests
