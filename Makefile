.PHONY: kafka kafka-kind backend frontend build run test image up down kind-load pgaas-token check-token deploy status port-forward undeploy clean

# Recipes use bash: `source` and /dev/tcp in scripts/pgaas-db.sh.
SHELL := /bin/bash

VERSION := $(shell awk '/<artifactId>eds<\/artifactId>/{f=1} f && /<version>/{gsub(/.*<version>|<\/version>.*/, ""); print; exit}' backend/pom.xml)
IMAGE ?= eds:$(VERSION)
# EDS uses the local 3-broker Kafka from the Hawkeye repo (localhost:19092, :29092, :39092), so Hawkeye can watch its topic.
HAWKEYE_DIR ?= ../hawkeye

## Start the shared local Kafka (Hawkeye's docker compose)
kafka:
	docker compose -f $(HAWKEYE_DIR)/docker-compose.yml up -d --wait kafka-1 kafka-2 kafka-3

## Local development: `make kafka`, then `make backend` and `make frontend` in two terminals, open http://localhost:5175.
## The backend uses EDS's PGaas database from kind (scripts/pgaas-db.sh), so `make deploy` must have run once.
## Small JVMs for development: Maven only launches the app, the app gets a 256 MiB heap, serial GC and C1 only.
DEV_MAVEN_OPTS ?= -Xmx192m -XX:+UseSerialGC -XX:TieredStopAtLevel=1
DEV_JVM_ARGS ?= -Xms64m -Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k

## Development logins, shown on the sign-in page for one-click sign-in (EDS_DEV_LOGIN). Created on first start.
DEV_LOGINS ?= EDS_DEV_LOGIN=true EDS_ADMIN_PASSWORD=admin-dev-password EDS_VIEWER_PASSWORD=viewer-dev-password

backend:
	source scripts/pgaas-db.sh && cd backend && MAVEN_OPTS="$(DEV_MAVEN_OPTS)" EDS_DEV_GENERATOR=true $(DEV_LOGINS) ./mvnw spring-boot:run -Dspring-boot.run.jvmArguments="$(DEV_JVM_ARGS)"

frontend:
	cd frontend && npm install && npm run dev

## Single jar with the UI bundled in (generator and dev login off), on the PGaas database: open http://localhost:8097.
## A database without logins needs EDS_ADMIN_PASSWORD (12+ characters) to create the admin login.
build:
	cd frontend && npm ci && npm run build
	cd backend && ./mvnw -q -DskipTests package

run: build
	source scripts/pgaas-db.sh && java -jar backend/target/eds-$(VERSION).jar

## Backend tests (needs Docker: the integration test starts its own Kafka and PostgreSQL) and the UI type check + lint
test:
	cd backend && ./mvnw -q test
	cd frontend && npm run build && npm run lint

image:
	docker build -t $(IMAGE) .

## EDS in Docker on http://localhost:8097 (host network), with the shared Kafka and EDS's PGaas database.
## The port-forward to PGaas keeps running until `make down`.
up:
	source scripts/pgaas-db.sh && docker compose up -d --build --wait

down:
	docker compose down
	@PGAAS_DB_FUNCTIONS_ONLY=1 source scripts/pgaas-db.sh && pgaas_db_stop

# ---- kind --------------------------------------------------------------------------------------------------------
# EDS in the local kind cluster: namespace product-$(ENV), its database from PGaas in infra-$(ENV),
# manifests in deploy/overlays/$(ENV)/.
#   make pgaas-token    store the app token a PGaas admin issued for eds/dev (once; asks for it, does not echo it)
#   make deploy         Kafka on the kind network → image → load into kind → apply → wait for the database
#   make port-forward   open http://localhost:$(LOCAL_PORT)
#   make undeploy       delete EDS (the shared namespace and the database in PGaas stay)
KIND_CLUSTER ?= learn
ENV          ?= dev
NS           := product-$(ENV)
OVERLAY      := deploy/overlays/$(ENV)
# Local ports per environment: dev 8197 (8097 is the local run).
LOCAL_PORT   ?= 8197

## Hawkeye's Kafka containers join the kind Docker network, so EDS pods reach kafka-1..3:9092. Run again after the
## Kafka containers are recreated (docker compose up in the Hawkeye repo drops the extra network).
kafka-kind:
	@for n in 1 2 3; do 	  c=$$(docker ps -q -f label=com.docker.compose.project=hawkeye -f label=com.docker.compose.service=kafka-$$n); 	  test -n "$$c" || { echo "kafka-$$n is not running: make kafka"; exit 1; }; 	  docker network connect --alias kafka-$$n kind $$c 2>/dev/null || true; 	done; echo "Kafka reachable from kind as kafka-1..3:9092"

kind-load: image
	kind load docker-image $(IMAGE) --name $(KIND_CLUSTER)

## The token from PGaas → Registry → eds/dev → issue token. pgaas-agent uses it to ask for the database.
pgaas-token:
	@kubectl apply -f $(OVERLAY)/namespace.yaml >/dev/null
	@printf "PGaas app token for eds/$(ENV): "; stty -echo 2>/dev/null; read token; stty echo 2>/dev/null; echo; \
	  test -n "$$token" || { echo "no token given"; exit 1; }; \
	  kubectl -n $(NS) create secret generic eds-pgaas-token --from-literal=PGAAS_TOKEN="$$token" \
	    --dry-run=client -o yaml | kubectl apply -f - >/dev/null && echo "secret/eds-pgaas-token saved"
	@kubectl -n $(NS) rollout restart deploy/eds-pgaas-agent >/dev/null 2>&1 || true

check-token:
	@kubectl -n $(NS) get secret eds-pgaas-token >/dev/null 2>&1 || \
	  { echo "No PGaas app token yet: ask a PGaas admin to issue one for eds/$(ENV), then run: make pgaas-token"; exit 1; }

deploy: kafka-kind kind-load check-token
	@# Same image tag after a rebuild: if it was already running, restart it so the pod picks up the new image.
	@existed=$$(kubectl -n $(NS) get deploy/eds -o name 2>/dev/null); \
	  kubectl apply -k $(OVERLAY) && \
	  if [ -n "$$existed" ]; then kubectl -n $(NS) rollout restart deploy/eds; fi
	kubectl -n $(NS) rollout status deploy/eds-pgaas-agent --timeout=120s
	@# EDS waits for the Secret eds-db, which pgaas-agent writes once PGaas sends the credentials.
	kubectl -n $(NS) rollout status deploy/eds --timeout=300s || \
	  { echo "Still waiting for the database: kubectl -n $(NS) logs deploy/eds-pgaas-agent"; exit 1; }
	@echo "Now: make port-forward  ->  http://localhost:$(LOCAL_PORT)"

status:
	kubectl -n $(NS) get pods,svc -o wide
	@db=$$(kubectl -n $(NS) get secret eds-db -o jsonpath='{.data.PGDATABASE}' 2>/dev/null | base64 -d); \
	  echo "database: $${db:-not delivered yet (kubectl -n $(NS) logs deploy/eds-pgaas-agent)}"

port-forward:
	kubectl -n $(NS) port-forward svc/eds $(LOCAL_PORT):8097

## The namespace is shared with the other product apps, so only EDS's own objects go. The database stays in PGaas.
undeploy:
	kubectl -n $(NS) delete -k deploy/base --ignore-not-found
	kubectl -n $(NS) delete secret -l app.kubernetes.io/part-of=eds --ignore-not-found
	kubectl -n $(NS) delete secret/eds-pgaas-token secret/eds-db --ignore-not-found

clean:
	rm -rf backend/target frontend/dist
