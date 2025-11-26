<?php
declare(strict_types=1);

interface EventRepository
{
    public function all(int $userId): array;

    public function find(int $id, int $userId): ?array;

    public function create(array $payload, int $userId): array;

    public function update(int $id, array $payload, int $userId): ?array;

    public function delete(int $id, int $userId): bool;
}

final class EventRepositoryFactory
{
    public static function create(string $dataDir): EventRepository
    {
        $sqliteAvailable = class_exists(\PDO::class) && in_array('sqlite', \PDO::getAvailableDrivers(), true);
        if ($sqliteAvailable) {
            $dbPath = $dataDir . '/events.sqlite';
            return new SqliteEventRepository($dbPath);
        }

        return new JsonEventRepository($dataDir . '/events.json');
    }
}

final class SqliteEventRepository implements EventRepository
{
    private \PDO $pdo;

    public function __construct(string $databasePath)
    {
        $this->pdo = new \PDO('sqlite:' . $databasePath);
        $this->pdo->setAttribute(\PDO::ATTR_ERRMODE, \PDO::ERRMODE_EXCEPTION);
        $this->pdo->exec('CREATE TABLE IF NOT EXISTS events (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            user_id INTEGER NOT NULL DEFAULT 0,
            title TEXT NOT NULL,
            date TEXT NOT NULL,
            location TEXT NOT NULL,
            details TEXT DEFAULT "",
            category TEXT DEFAULT "General"
        )');
        $this->ensureColumns();
    }

    private function ensureColumns(): void
    {
        $columns = $this->pdo->query('PRAGMA table_info(events)')->fetchAll(\PDO::FETCH_ASSOC);
        $hasUser = array_reduce($columns, static function ($carry, $column) {
            return $carry || strtolower($column['name']) === 'user_id';
        }, false);
        if (!$hasUser) {
            $this->pdo->exec('ALTER TABLE events ADD COLUMN user_id INTEGER NOT NULL DEFAULT 0');
        }
        $hasCategory = array_reduce($columns, static function ($carry, $column) {
            return $carry || strtolower($column['name']) === 'category';
        }, false);
        if (!$hasCategory) {
            $this->pdo->exec('ALTER TABLE events ADD COLUMN category TEXT DEFAULT "General"');
        }
    }

    public function all(int $userId): array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM events WHERE user_id = :user_id ORDER BY date ASC');
        $stmt->execute([':user_id' => $userId]);
        return $stmt->fetchAll(\PDO::FETCH_ASSOC) ?: [];
    }

    public function find(int $id, int $userId): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM events WHERE id = :id AND user_id = :user_id');
        $stmt->execute([':id' => $id, ':user_id' => $userId]);
        $result = $stmt->fetch(\PDO::FETCH_ASSOC);
        return $result ?: null;
    }

    public function create(array $payload, int $userId): array
    {
        $stmt = $this->pdo->prepare(
            'INSERT INTO events(user_id, title, date, location, details, category) VALUES (:user_id, :title, :date, :location, :details, :category)'
        );
        $stmt->execute([
            ':user_id' => $userId,
            ':title' => $payload['title'],
            ':date' => $payload['date'],
            ':location' => $payload['location'],
            ':details' => $payload['details'],
            ':category' => $payload['category']
        ]);
        return $this->find((int)$this->pdo->lastInsertId(), $userId);
    }

    public function update(int $id, array $payload, int $userId): ?array
    {
        $stmt = $this->pdo->prepare(
            'UPDATE events SET title = :title, date = :date, location = :location, details = :details, category = :category WHERE id = :id AND user_id = :user_id'
        );
        $stmt->execute([
            ':title' => $payload['title'],
            ':date' => $payload['date'],
            ':location' => $payload['location'],
            ':details' => $payload['details'],
            ':category' => $payload['category'],
            ':id' => $id,
            ':user_id' => $userId
        ]);
        return $this->find($id, $userId);
    }

    public function delete(int $id, int $userId): bool
    {
        $stmt = $this->pdo->prepare('DELETE FROM events WHERE id = :id AND user_id = :user_id');
        return $stmt->execute([':id' => $id, ':user_id' => $userId]) && $stmt->rowCount() > 0;
    }
}

final class JsonEventRepository implements EventRepository
{
    private string $filePath;

    public function __construct(string $filePath)
    {
        $this->filePath = $filePath;
        if (!file_exists($filePath)) {
            file_put_contents($filePath, json_encode([]));
        }
    }

    public function all(int $userId): array
    {
        return array_values(array_filter($this->read(), static fn($event) => (int)($event['user_id'] ?? 0) === $userId));
    }

    public function find(int $id, int $userId): ?array
    {
        foreach ($this->read() as $event) {
            if ((int)$event['id'] === $id && (int)($event['user_id'] ?? 0) === $userId) {
                return $event;
            }
        }
        return null;
    }

    public function create(array $payload, int $userId): array
    {
        $events = $this->read();
        $nextId = empty($events) ? 1 : (max(array_column($events, 'id')) + 1);
        $event = [
            'id' => $nextId,
            'user_id' => $userId,
            'title' => $payload['title'],
            'date' => $payload['date'],
            'location' => $payload['location'],
            'details' => $payload['details'],
            'category' => $payload['category']
        ];
        $events[] = $event;
        $this->write($events);
        return $event;
    }

    public function update(int $id, array $payload, int $userId): ?array
    {
        $events = $this->read();
        foreach ($events as &$event) {
            if ((int)$event['id'] === $id && (int)($event['user_id'] ?? 0) === $userId) {
                $event['title'] = $payload['title'];
                $event['date'] = $payload['date'];
                $event['location'] = $payload['location'];
                $event['details'] = $payload['details'];
                $event['category'] = $payload['category'];
                $this->write($events);
                return $event;
            }
        }
        return null;
    }

    public function delete(int $id, int $userId): bool
    {
        $events = $this->read();
        $initialCount = count($events);
        $events = array_values(array_filter($events, fn($event) => (int)$event['id'] !== $id || (int)($event['user_id'] ?? 0) !== $userId));
        $this->write($events);
        return count($events) < $initialCount;
    }

    private function read(): array
    {
        $contents = file_get_contents($this->filePath);
        $data = json_decode($contents, true);
        return $data ?: [];
    }

    private function write(array $events): void
    {
        file_put_contents($this->filePath, json_encode($events, JSON_PRETTY_PRINT));
    }
}

interface UserRepository
{
    public function create(string $email, string $passwordHash): array;

    public function findByEmail(string $email): ?array;

    public function findById(int $id): ?array;

    public function issueToken(int $userId): string;

    public function findUserByToken(string $token): ?array;

    public function revokeToken(string $token): void;
}

final class UserRepositoryFactory
{
    public static function create(string $dataDir): UserRepository
    {
        $sqliteAvailable = class_exists(\PDO::class) && in_array('sqlite', \PDO::getAvailableDrivers(), true);
        if ($sqliteAvailable) {
            $dbPath = $dataDir . '/events.sqlite';
            return new SqliteUserRepository($dbPath);
        }

        return new JsonUserRepository($dataDir . '/users.json');
    }
}

final class SqliteUserRepository implements UserRepository
{
    private \PDO $pdo;

    public function __construct(string $databasePath)
    {
        $this->pdo = new \PDO('sqlite:' . $databasePath);
        $this->pdo->setAttribute(\PDO::ATTR_ERRMODE, \PDO::ERRMODE_EXCEPTION);
        $this->pdo->exec('CREATE TABLE IF NOT EXISTS users (
            id INTEGER PRIMARY KEY AUTOINCREMENT,
            email TEXT NOT NULL UNIQUE,
            password_hash TEXT NOT NULL,
            created_at TEXT DEFAULT CURRENT_TIMESTAMP
        )');
        $this->pdo->exec('CREATE TABLE IF NOT EXISTS tokens (
            token TEXT PRIMARY KEY,
            user_id INTEGER NOT NULL,
            created_at TEXT DEFAULT CURRENT_TIMESTAMP
        )');
        $this->ensureColumns();
    }

    private function ensureColumns(): void
    {
        // placeholder for migrations if needed later
    }

    public function create(string $email, string $passwordHash): array
    {
        $stmt = $this->pdo->prepare('INSERT INTO users(email, password_hash) VALUES (:email, :password_hash)');
        $stmt->execute([
            ':email' => $email,
            ':password_hash' => $passwordHash
        ]);
        return $this->findById((int)$this->pdo->lastInsertId());
    }

    public function findByEmail(string $email): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM users WHERE email = :email');
        $stmt->execute([':email' => $email]);
        $user = $stmt->fetch(\PDO::FETCH_ASSOC);
        return $user ?: null;
    }

    public function findById(int $id): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM users WHERE id = :id');
        $stmt->execute([':id' => $id]);
        $user = $stmt->fetch(\PDO::FETCH_ASSOC);
        return $user ?: null;
    }

    public function issueToken(int $userId): string
    {
        $token = bin2hex(random_bytes(32));
        $stmt = $this->pdo->prepare('INSERT INTO tokens(token, user_id) VALUES (:token, :user_id)');
        $stmt->execute([
            ':token' => $token,
            ':user_id' => $userId
        ]);
        return $token;
    }

    public function findUserByToken(string $token): ?array
    {
        $stmt = $this->pdo->prepare('SELECT users.* FROM tokens JOIN users ON tokens.user_id = users.id WHERE tokens.token = :token');
        $stmt->execute([':token' => $token]);
        $user = $stmt->fetch(\PDO::FETCH_ASSOC);
        return $user ?: null;
    }

    public function revokeToken(string $token): void
    {
        $stmt = $this->pdo->prepare('DELETE FROM tokens WHERE token = :token');
        $stmt->execute([':token' => $token]);
    }
}

final class JsonUserRepository implements UserRepository
{
    private string $userFile;
    private string $tokenFile;

    public function __construct(string $userFile)
    {
        $this->userFile = $userFile;
        $this->tokenFile = dirname($userFile) . '/tokens.json';
        if (!file_exists($this->userFile)) {
            file_put_contents($this->userFile, json_encode([]));
        }
        if (!file_exists($this->tokenFile)) {
            file_put_contents($this->tokenFile, json_encode([]));
        }
    }

    public function create(string $email, string $passwordHash): array
    {
        $users = $this->readUsers();
        $nextId = empty($users) ? 1 : (max(array_column($users, 'id')) + 1);
        $user = [
            'id' => $nextId,
            'email' => $email,
            'password_hash' => $passwordHash,
            'created_at' => date(DATE_ATOM)
        ];
        $users[] = $user;
        $this->writeUsers($users);
        return $user;
    }

    public function findByEmail(string $email): ?array
    {
        foreach ($this->readUsers() as $user) {
            if (strcasecmp($user['email'], $email) === 0) {
                return $user;
            }
        }
        return null;
    }

    public function findById(int $id): ?array
    {
        foreach ($this->readUsers() as $user) {
            if ((int)$user['id'] === $id) {
                return $user;
            }
        }
        return null;
    }

    public function issueToken(int $userId): string
    {
        $tokens = $this->readTokens();
        $token = bin2hex(random_bytes(32));
        $tokens[] = [
            'token' => $token,
            'user_id' => $userId,
            'created_at' => date(DATE_ATOM)
        ];
        $this->writeTokens($tokens);
        return $token;
    }

    public function findUserByToken(string $token): ?array
    {
        foreach ($this->readTokens() as $entry) {
            if (hash_equals($entry['token'], $token)) {
                return $this->findById((int)$entry['user_id']);
            }
        }
        return null;
    }

    public function revokeToken(string $token): void
    {
        $tokens = array_values(array_filter($this->readTokens(), fn($entry) => !hash_equals($entry['token'], $token)));
        $this->writeTokens($tokens);
    }

    private function readUsers(): array
    {
        return json_decode(file_get_contents($this->userFile), true) ?: [];
    }

    private function writeUsers(array $users): void
    {
        file_put_contents($this->userFile, json_encode($users, JSON_PRETTY_PRINT));
    }

    private function readTokens(): array
    {
        return json_decode(file_get_contents($this->tokenFile), true) ?: [];
    }

    private function writeTokens(array $tokens): void
    {
        file_put_contents($this->tokenFile, json_encode($tokens, JSON_PRETTY_PRINT));
    }
}

final class AuthService
{
    private UserRepository $users;

    public function __construct(UserRepository $users)
    {
        $this->users = $users;
    }

    public function register(array $payload): array
    {
        $email = $this->validateEmail($payload['email'] ?? null);
        $password = $this->validatePassword($payload['password'] ?? null);

        if ($this->users->findByEmail($email)) {
            respond(409, ['error' => 'Email already registered']);
        }

        $user = $this->users->create($email, password_hash($password, PASSWORD_DEFAULT));
        $token = $this->issueToken($user['id']);

        return ['token' => $token, 'user' => $this->publicUser($user)];
    }

    public function login(array $payload): array
    {
        $email = $this->validateEmail($payload['email'] ?? null);
        $password = $payload['password'] ?? '';
        $user = $this->users->findByEmail($email);
        if (!$user || !password_verify($password, $user['password_hash'])) {
            respond(401, ['error' => 'Invalid credentials']);
        }
        $token = $this->issueToken($user['id']);
        return ['token' => $token, 'user' => $this->publicUser($user)];
    }

    public function requireUser(): array
    {
        $header = $_SERVER['HTTP_AUTHORIZATION'] ?? '';
        if (!preg_match('/Bearer\s+(\S+)/', $header, $matches)) {
            respond(401, ['error' => 'Missing Authorization header']);
        }
        $token = $matches[1];
        $user = $this->users->findUserByToken($token);
        if (!$user) {
            respond(401, ['error' => 'Invalid or expired token']);
        }
        return $user;
    }

    private function validateEmail(?string $email): string
    {
        $normalized = strtolower(trim((string)$email));
        if (!filter_var($normalized, FILTER_VALIDATE_EMAIL)) {
            respond(422, ['error' => 'A valid email is required']);
        }
        return $normalized;
    }

    private function validatePassword(?string $password): string
    {
        $password = (string)$password;
        if (strlen($password) < 6) {
            respond(422, ['error' => 'Password must be at least 6 characters']);
        }
        return $password;
    }

    private function publicUser(array $user): array
    {
        return [
            'id' => (int)$user['id'],
            'email' => $user['email']
        ];
    }

    private function issueToken(int $userId): string
    {
        return $this->users->issueToken($userId);
    }
}

header('Content-Type: application/json');
header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: GET, POST, PUT, DELETE, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type');

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    http_response_code(204);
    exit;
}

$dataDir = __DIR__ . '/data';
if (!is_dir($dataDir)) {
    mkdir($dataDir, 0777, true);
}

$eventRepository = EventRepositoryFactory::create($dataDir);
$userRepository = UserRepositoryFactory::create($dataDir);
$authService = new AuthService($userRepository);

$path = trim(parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH), '/');
$segments = array_values(array_filter(explode('/', $path)));

if (empty($segments)) {
    respond(200, ['status' => 'ok', 'message' => 'Event Planner API']);
}

$method = $_SERVER['REQUEST_METHOD'];
$resource = $segments[0];

if ($resource === 'auth') {
    if ($method !== 'POST' || empty($segments[1])) {
        respond(405, ['error' => 'Method not allowed']);
    }
    $payload = getJsonBody();
    switch ($segments[1]) {
        case 'register':
            respond(201, $authService->register($payload));
            break;
        case 'login':
            respond(200, $authService->login($payload));
            break;
        default:
            respond(404, ['error' => 'Not found']);
    }
}

if ($resource !== 'events') {
    respond(404, ['error' => 'Not found']);
}

$user = $authService->requireUser();
$userId = (int)$user['id'];
$id = $segments[1] ?? null;

switch ($method) {
    case 'GET':
        if ($id) {
            $event = $eventRepository->find((int)$id, $userId);
            if (!$event) {
                respond(404, ['error' => 'Event not found']);
            }
            respond(200, $event);
        } else {
            respond(200, $eventRepository->all($userId));
        }
        break;

    case 'POST':
        $payload = validatePayload(getJsonBody());
        try {
            $event = $eventRepository->create($payload, $userId);
            respond(201, $event);
        } catch (\Throwable $e) {
            respond(500, ['error' => 'Failed to save event', 'detail' => $e->getMessage()]);
        }
        break;

    case 'PUT':
        if (!$id) {
            respond(400, ['error' => 'Missing event id']);
        }
        $payload = validatePayload(getJsonBody());
        try {
            $event = $eventRepository->update((int)$id, $payload, $userId);
            if (!$event) {
                respond(404, ['error' => 'Event not found']);
            }
            respond(200, $event);
        } catch (\Throwable $e) {
            respond(500, ['error' => 'Failed to update event', 'detail' => $e->getMessage()]);
        }
        break;

    case 'DELETE':
        if (!$id) {
            respond(400, ['error' => 'Missing event id']);
        }
        try {
            $deleted = $eventRepository->delete((int)$id, $userId);
            if (!$deleted) {
                respond(404, ['error' => 'Event not found']);
            }
            respond(204, null);
        } catch (\Throwable $e) {
            respond(500, ['error' => 'Failed to delete event', 'detail' => $e->getMessage()]);
        }
        break;

    default:
        respond(405, ['error' => 'Method not allowed']);
}

function getJsonBody(): array
{
    $input = file_get_contents('php://input');
    $data = json_decode($input, true);
    if (json_last_error() !== JSON_ERROR_NONE) {
        respond(400, ['error' => 'Invalid JSON payload']);
    }
    return $data ?? [];
}

function validatePayload(array $payload): array
{
    $title = trim($payload['title'] ?? '');
    $date = trim($payload['date'] ?? '');
    $location = trim($payload['location'] ?? '');
    $category = trim($payload['category'] ?? 'General');
    $allowedCategories = ['General', 'Work', 'Personal', 'Travel', 'Learning', 'Errand'];
    if ($title === '') {
        respond(422, ['error' => 'An event title is required']);
    }
    if ($date === '') {
        respond(422, ['error' => 'An event date is required']);
    }
    if (!preg_match('/^\d{4}-\d{2}-\d{2}$/', $date)) {
        respond(422, ['error' => 'Date must match YYYY-MM-DD']);
    }
    if ($location === '') {
        respond(422, ['error' => 'An event location is required']);
    }
    if (!in_array($category, $allowedCategories, true)) {
        respond(422, ['error' => 'Invalid category']);
    }

    return [
        'title' => $title,
        'date' => $date,
        'location' => $location,
        'details' => trim($payload['details'] ?? ''),
        'category' => $category
    ];
}

function respond(int $status, ?array $body): void
{
    http_response_code($status);
    if ($body !== null) {
        echo json_encode($body);
    }
    exit;
}


