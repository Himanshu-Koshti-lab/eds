# Configuration

Environment variables (defaults in `backend/src/main/resources/application.yml`):

| Variable | Default | |
|---|---|---|
| `PORT` | `8097` | HTTP port |
| `KAFKA_BOOTSTRAP_SERVERS` | `localhost:19092,localhost:29092,localhost:39092` | the shared local Kafka |
| `EDS_TOPIC` | `card-swipes` | topic to consume |
| `EDS_TOPIC_PARTITIONS` | `3` | used only when EDS creates the topic |
| `EDS_TOPIC_REPLICATION` | `3` | used only when EDS creates the topic |
| `EDS_GROUP_ID` | `eds` | consumer group |
| `EDS_CONCURRENCY` | `3` | consumer threads (one per partition is best) |
| `EDS_DB_URL` | `jdbc:h2:file:${user.home}/.eds/eds` | `jdbc:h2:mem:eds` keeps everything in memory |
| `EDS_DB_USER` / `EDS_DB_PASSWORD` | `sa` / empty | |
| `EDS_SEED_CARDS` | `true` | seed the test cards into an empty database |
| `EDS_DEV_GENERATOR` | `false` | the test generator (`make backend` and docker compose set `true`) |
| `EDS_ADMIN_USERNAME` / `EDS_ADMIN_PASSWORD` | `admin` / empty | admin login created at start when missing; required when there are no logins |
| `EDS_VIEWER_USERNAME` / `EDS_VIEWER_PASSWORD` | `viewer` / empty | optional viewer login, created the same way |
| `EDS_SESSION_IDLE_MINUTES` | `60` | session ends after this long without requests |
| `EDS_SESSION_MAX_HOURS` | `12` | … or this long after sign-in |
| `EDS_SECURE_COOKIE` | `false` | mark the session cookie Secure (behind an HTTPS proxy) |
| `EDS_DEV_LOGIN` | `false` | one-click logins on the sign-in page (`make backend` and docker compose set `true`); development only |
| `EDS_H2_CONSOLE` | `false` | `/h2-console` (`make backend` sets `true`; JDBC URL as above, user `sa`) |

Ports: backend 8097, Vite dev server 5175 (proxies `/api` to 8097; `API_TARGET` points it elsewhere). Hawkeye uses
8095 / 5174, so both run side by side.
