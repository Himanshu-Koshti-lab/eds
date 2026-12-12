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
| `EDS_H2_CONSOLE` | `false` | `/h2-console` (`make backend` sets `true`; JDBC URL as above, user `sa`) |

Ports: backend 8097, Vite dev server 5175 (proxies `/api` to 8097; `API_TARGET` points it elsewhere). Hawkeye uses
8095 / 5174, so both run side by side.
