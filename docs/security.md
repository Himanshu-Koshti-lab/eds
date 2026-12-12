# Sign-in and roles

EDS has its own logins, kept in its database (H2 for now), with the same design as PGaas.

![Sign-in](screenshots/login.png)

## Roles

| | viewer | admin |
|---|:-:|:-:|
| Dashboard, swipes, cards, consumer status, generator status | ✓ | ✓ |
| Change a card's status or limit, add cards | | ✓ |
| Clear swipe history | | ✓ |
| Pause / resume the consumer | | ✓ |
| Start / stop the generator, send test events | | ✓ |
| Manage logins (add, role, reset password, delete) | | ✓ |
| Change your own password | ✓ | ✓ |

The server enforces this (viewers may only `GET` under `/api`); the UI also hides what a viewer cannot do. EDS always
keeps at least one admin.

## First logins

On start, EDS creates the logins configured by `EDS_ADMIN_PASSWORD` (role admin, username `EDS_ADMIN_USERNAME`,
default `admin`) and `EDS_VIEWER_PASSWORD` (role viewer, username `EDS_VIEWER_USERNAME`, default `viewer`) when those
usernames do not exist yet. An existing login is never changed by this; change passwords in the UI. With no logins at
all and no `EDS_ADMIN_PASSWORD`, EDS does not start.

## Dev login

`EDS_DEV_LOGIN=true` lists the configured admin and viewer, with their passwords, on the sign-in page for one-click
sign-in, but only while each password still matches. `make backend` and docker compose turn it on with
`admin` / `admin-dev-password` and `viewer` / `viewer-dev-password`. **Development only**: never turn it on where
others can reach EDS.

## How it works

- **Passwords**: bcrypt (cost 12), 12 to 72 bytes. Five wrong passwords in a row lock a login for 15 minutes;
  an admin's password reset unlocks it. A wrong username takes as long as a wrong password.
- **Passwords never travel in plain text**, even on plain HTTP: the browser fetches `/api/auth/challenge` (an RSA
  public key and a single-use nonce, valid 60 s), encrypts `nonce + "\n" + password` with RSA-OAEP / SHA-256 (Web
  Crypto) and sends only that. The nonce is burnt on use, so a captured request cannot be replayed. Plain-text
  `password` fields are refused. The key pair and nonces are in memory (one EDS instance); a restart makes a new key.
- **Sessions**: a random 256-bit token in the `EDS_SESSION` cookie (HttpOnly, SameSite=Strict, Secure on HTTPS or
  with `EDS_SECURE_COOKIE=true`). The `login_session` table holds only its SHA-256. A session ends after 60 minutes
  without requests or 12 hours after sign-in (`EDS_SESSION_IDLE_MINUTES`, `EDS_SESSION_MAX_HOURS`), on sign-out, on a
  password change (other devices) or when the login is deleted.
- **CSRF**: double-submit cookie (`XSRF-TOKEN` cookie, `X-XSRF-TOKEN` header) on every change.
- **Public without sign-in**: the UI's static files (no data), `/api/auth/{csrf,challenge,login,logout,dev-accounts}`
  and `/actuator/health`. Other actuator endpoints need an admin.
- **H2 console** (`EDS_H2_CONSOLE=true`, `make backend` only) has its own JDBC login and is outside this scheme; keep
  it off anywhere but your laptop.
