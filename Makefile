.PHONY: kafka backend frontend build run test image up down clean reset-db

VERSION := $(shell awk '/<artifactId>eds<\/artifactId>/{f=1} f && /<version>/{gsub(/.*<version>|<\/version>.*/, ""); print; exit}' backend/pom.xml)
IMAGE ?= eds:$(VERSION)
# EDS uses the local 3-broker Kafka from the Hawkeye repo (localhost:19092, :29092, :39092), so Hawkeye can watch its topic.
HAWKEYE_DIR ?= ../hawkeye

## Start the shared local Kafka (Hawkeye's docker compose)
kafka:
	docker compose -f $(HAWKEYE_DIR)/docker-compose.yml up -d --wait kafka-1 kafka-2 kafka-3

## Local development: `make kafka`, then `make backend` and `make frontend` in two terminals, open http://localhost:5175
## Small JVMs for development: Maven only launches the app, the app gets a 256 MiB heap, serial GC and C1 only.
DEV_MAVEN_OPTS ?= -Xmx192m -XX:+UseSerialGC -XX:TieredStopAtLevel=1
DEV_JVM_ARGS ?= -Xms64m -Xmx256m -XX:+UseSerialGC -XX:TieredStopAtLevel=1 -Xss512k

## Development logins, shown on the sign-in page for one-click sign-in (EDS_DEV_LOGIN). Created on first start.
DEV_LOGINS ?= EDS_DEV_LOGIN=true EDS_ADMIN_PASSWORD=admin-dev-password EDS_VIEWER_PASSWORD=viewer-dev-password

backend:
	cd backend && MAVEN_OPTS="$(DEV_MAVEN_OPTS)" EDS_DEV_GENERATOR=true EDS_H2_CONSOLE=true $(DEV_LOGINS) ./mvnw spring-boot:run -Dspring-boot.run.jvmArguments="$(DEV_JVM_ARGS)"

frontend:
	cd frontend && npm install && npm run dev

## Single jar with the UI bundled in (generator and dev login off): open http://localhost:8097.
## The first start needs EDS_ADMIN_PASSWORD (12+ characters) to create the admin login.
build:
	cd frontend && npm ci && npm run build
	cd backend && ./mvnw -q -DskipTests package

run: build
	java -jar backend/target/eds-$(VERSION).jar

## Backend tests (needs Docker: the integration test starts its own Kafka) and the UI type check + lint
test:
	cd backend && ./mvnw -q test
	cd frontend && npm run build && npm run lint

image:
	docker build -t $(IMAGE) .

## EDS in Docker on http://localhost:8097, on the shared Kafka's network (run `make kafka` first)
up:
	docker compose up -d --build --wait

down:
	docker compose down

## Deletes the local H2 database (~/.eds): swipe history, cards and logins; seeded again on the next start
reset-db:
	rm -f $(HOME)/.eds/eds.mv.db $(HOME)/.eds/eds.trace.db

clean:
	rm -rf backend/target frontend/dist
