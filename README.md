## Event Planner (Android + PHP)

This workspace contains a mobile Event Planner written in Android/Java with a lightweight PHP backend. The Android client now includes an email/password login screen and a rich dashboard that surfaces today’s events, upcoming items, and category-based carousels with search/filter controls, while the PHP API handles user accounts, issues auth tokens, and persists event data in SQLite (with a JSON fallback when SQLite isn’t available).

### Structure

- `android-app/` – Gradle-based Android project targeting API 34, written in Java.
- `php-backend/` – Simple PHP 8 REST-ish API backed by SQLite.

### Getting Started

1. **Backend**
   - Requires PHP 8. If the `pdo_sqlite` extension isn’t available, the API automatically stores data (users, tokens, events) in JSON files under `php-backend/data/`.
   - Start the API in `php-backend/` with `php -S 0.0.0.0:8080 api.php` (leave the terminal running and allow macOS firewall access if prompted).
2. **Android**
   - Open `android-app/` in Android Studio (Giraffe+), sync Gradle, then run the `app` configuration.
   - On first launch you’ll be prompted to register or log in. Successful auth stores a token locally and all subsequent API calls include it automatically.
   - Update the `BASE_URL` constant in `ApiClient.java` if the backend runs on a different host/port (e.g., physical device on the same LAN).

### API Overview

| Method | Path              | Description                                   |
| ------ | ----------------- | --------------------------------------------- |
| POST   | `/auth/register`  | Register with `email` / `password`            |
| POST   | `/auth/login`     | Login with `email` / `password`               |
| GET    | `/events`         | List events (Authorization: `Bearer <token>`) |
| POST   | `/events`         | Create event (title, date, location, details) |
| PUT    | `/events/{id}`    | Update event                                  |
| DELETE | `/events/{id}`    | Delete event                                  |

All request/response bodies are JSON. See `php-backend/README.md` for payload examples plus troubleshooting tips (permissions, SQLite vs JSON storage).

