## Event Planner (Android + PHP)

This workspace contains a mobile Event Planner written in Android/Java with a lightweight PHP backend. The Android client features a Material-inspired interface (tool bar, empty-state messaging, cards) and talks to the PHP API, which persists events via SQLite when available or falls back to a JSON datastore automatically.

### Structure

- `android-app/` – Gradle-based Android project targeting API 34, written in Java.
- `php-backend/` – Simple PHP 8 REST-ish API backed by SQLite.

### Getting Started

1. **Backend**
   - Requires PHP 8. If the `pdo_sqlite` extension isn’t available, the API automatically stores data in `data/events.json`.
   - Start the API in `php-backend/` with `php -S localhost:8080 api.php` (leave the terminal running).
2. **Android**
   - Open `android-app/` in Android Studio (Giraffe+).
   - Sync Gradle, then run the `app` configuration on a device/emulator.
   - Update the `BASE_URL` constant in `EventService.java` if the backend runs on a different host/port.

### API Overview

| Method | Path        | Description             |
| ------ | ----------- | ----------------------- |
| GET    | `/events`   | List events             |
| POST   | `/events`   | Create event            |
| PUT    | `/events/{id}` | Update event         |
| DELETE | `/events/{id}` | Delete event         |

All request/response bodies are JSON. See `php-backend/README.md` for payload examples plus troubleshooting tips (permissions, SQLite vs JSON storage).

