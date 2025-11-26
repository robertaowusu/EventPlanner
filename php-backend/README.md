## PHP Backend

Simple REST-ish API used by the Android client. It prefers SQLite for persistence but automatically falls back to a JSON file store (`data/events.json`) whenever the `pdo_sqlite` extension is unavailable, so it works out-of-the-box on most PHP installations.

### Running Locally

```bash
cd php-backend
php -S localhost:8080 api.php
```

First run creates `data/events.sqlite` (or `data/events.json` when SQLite isn’t available). Watch the terminal for helpful error messages if you run into permissions or validation issues—those responses are also forwarded to the Android client.

### Endpoints

- `POST /auth/register` – create account (`email`, `password`)
- `POST /auth/login` – obtain token (`email`, `password`)
- `GET /events` – list events (requires `Authorization: Bearer <token>`)
- `GET /events/{id}` – fetch one
- `POST /events` – create (`title`, `date`, `location`, `details`)
- `PUT /events/{id}` – update the same fields
- `DELETE /events/{id}` – remove

All bodies/responses are JSON. Example request:

```bash
TOKEN=$(curl -s -X POST http://localhost:8080/auth/login \
  -H 'Content-Type: application/json' \
  -d '{"email":"me@example.com","password":"secret123"}' | jq -r .token)

curl -X POST http://localhost:8080/events \
  -H "Authorization: Bearer $TOKEN" \
  -H 'Content-Type: application/json' \
  -d '{"title":"Sprint Demo","date":"2025-12-01","location":"HQ","details":"Share roadmap"}'
```

