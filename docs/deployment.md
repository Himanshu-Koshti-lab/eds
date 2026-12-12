# Deployment (kind)

EDS runs in the local kind cluster (`learn`) in the namespace **product-dev**, next to TaskManager. Manifests are
Kustomize: `deploy/base/` (the same in every environment) and `deploy/overlays/dev/` (what differs). See the result
with `kubectl kustomize deploy/overlays/dev`.

| Object | What it is |
|---|---|
| Deployment / Service `eds` | the app, one replica, port 8097 |
| Deployment / Service `eds-pgaas-agent` | [pgaas-agent](https://github.com/Himanshu-Koshti-lab/PGaas/tree/main/agent): receives the database credentials from PGaas and writes the Secret `eds-db` |
| Secret `eds-db` | `SPRING_DATASOURCE_*` (and `PG*`, `DATABASE_URL`), written by pgaas-agent; EDS reads it with `envFrom` |
| Secret `eds-pgaas-token` | the app token a PGaas admin issued (`make pgaas-token`) |
| Secret `eds-logins-…` | the first admin and viewer passwords (dev overlay, dev-only values) |
| `namespace.yaml` | the shared product-dev namespace, network policies and quota: kept identical in every product repo |

## Database from PGaas

1. `registry/databases.json` in the PGaas repo lists
   `{"app": "eds", "env": "dev", "url": "http://eds-pgaas-agent.product-dev.svc.cluster.local:8080"}`.
2. A PGaas admin issues an app token for eds/dev (PGaas → Registry); `make pgaas-token` stores it.
3. On `make deploy`, pgaas-agent asks PGaas for the database. PGaas creates `eds-dev-host-request-db` and POSTs
   the credentials, signed, to the agent, which writes `eds-db`. EDS starts once that Secret exists; Flyway creates
   the tables, and the test cards and first logins are seeded.

## Kafka

EDS uses Hawkeye's Kafka (Docker compose, not in kind). `make deploy` first runs `make kafka-kind`, which attaches
the three broker containers to the `kind` Docker network under the names `kafka-1..3`, so pods reach them on
`kafka-N:9092` (their internal listener). Recreating the Kafka containers drops that network: run `make kafka-kind`
again, and EDS reconnects by itself.

## Commands

```sh
make pgaas-token     # once per environment
make deploy          # Kafka on the kind network → image → load into kind → apply → wait
make status          # pods, and which database was delivered
make port-forward    # http://localhost:8197
make undeploy        # removes EDS's objects; the namespace and the database in PGaas stay
```

`ENV` picks the overlay (only `dev` exists so far).

## Local runs on the same database

`make backend`, `make run` and `make up` source `scripts/pgaas-db.sh`: it reads `eds-db` from the cluster, starts a
port-forward to PGaas's PostgreSQL on localhost:15432 (or reuses one), and exports `SPRING_DATASOURCE_*`. The
password is never printed or written to disk. The local run and the in-cluster EDS share the same data, and both
consume with the group `eds`, so they split the partitions between them.
