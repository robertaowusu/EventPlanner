<?php
declare(strict_types=1);

interface EventRepository
{
    public function all(): array;

    public function find(int $id): ?array;

    public function create(array $payload): array;

    public function update(int $id, array $payload): ?array;

    public function delete(int $id): bool;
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
            title TEXT NOT NULL,
            date TEXT NOT NULL,
            location TEXT NOT NULL,
            details TEXT DEFAULT ""
        )');
    }

    public function all(): array
    {
        $stmt = $this->pdo->query('SELECT * FROM events ORDER BY date ASC');
        return $stmt->fetchAll(\PDO::FETCH_ASSOC) ?: [];
    }

    public function find(int $id): ?array
    {
        $stmt = $this->pdo->prepare('SELECT * FROM events WHERE id = :id');
        $stmt->execute([':id' => $id]);
        $result = $stmt->fetch(\PDO::FETCH_ASSOC);
        return $result ?: null;
    }

    public function create(array $payload): array
    {
        $stmt = $this->pdo->prepare(
            'INSERT INTO events(title, date, location, details) VALUES (:title, :date, :location, :details)'
        );
        $stmt->execute([
            ':title' => $payload['title'],
            ':date' => $payload['date'],
            ':location' => $payload['location'],
            ':details' => $payload['details']
        ]);
        return $this->find((int)$this->pdo->lastInsertId());
    }

    public function update(int $id, array $payload): ?array
    {
        $stmt = $this->pdo->prepare(
            'UPDATE events SET title = :title, date = :date, location = :location, details = :details WHERE id = :id'
        );
        $stmt->execute([
            ':title' => $payload['title'],
            ':date' => $payload['date'],
            ':location' => $payload['location'],
            ':details' => $payload['details'],
            ':id' => $id
        ]);
        return $this->find($id);
    }

    public function delete(int $id): bool
    {
        $stmt = $this->pdo->prepare('DELETE FROM events WHERE id = :id');
        return $stmt->execute([':id' => $id]) && $stmt->rowCount() > 0;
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

    public function all(): array
    {
        return $this->read();
    }

    public function find(int $id): ?array
    {
        foreach ($this->read() as $event) {
            if ((int)$event['id'] === $id) {
                return $event;
            }
        }
        return null;
    }

    public function create(array $payload): array
    {
        $events = $this->read();
        $nextId = empty($events) ? 1 : (max(array_column($events, 'id')) + 1);
        $event = [
            'id' => $nextId,
            'title' => $payload['title'],
            'date' => $payload['date'],
            'location' => $payload['location'],
            'details' => $payload['details']
        ];
        $events[] = $event;
        $this->write($events);
        return $event;
    }

    public function update(int $id, array $payload): ?array
    {
        $events = $this->read();
        foreach ($events as &$event) {
            if ((int)$event['id'] === $id) {
                $event['title'] = $payload['title'];
                $event['date'] = $payload['date'];
                $event['location'] = $payload['location'];
                $event['details'] = $payload['details'];
                $this->write($events);
                return $event;
            }
        }
        return null;
    }

    public function delete(int $id): bool
    {
        $events = $this->read();
        $initialCount = count($events);
        $events = array_values(array_filter($events, fn($event) => (int)$event['id'] !== $id));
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

$repository = EventRepositoryFactory::create($dataDir);

$path = trim(parse_url($_SERVER['REQUEST_URI'], PHP_URL_PATH), '/');
$segments = array_values(array_filter(explode('/', $path)));

if (empty($segments)) {
    respond(200, ['status' => 'ok', 'message' => 'Event Planner API']);
}

if ($segments[0] !== 'events') {
    respond(404, ['error' => 'Not found']);
}

$id = $segments[1] ?? null;
$method = $_SERVER['REQUEST_METHOD'];

switch ($method) {
    case 'GET':
        if ($id) {
            $event = $repository->find((int)$id);
            if (!$event) {
                respond(404, ['error' => 'Event not found']);
            }
            respond(200, $event);
        } else {
            respond(200, $repository->all());
        }
        break;

    case 'POST':
        $payload = validatePayload(getJsonBody());
        try {
            $event = $repository->create($payload);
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
            $event = $repository->update((int)$id, $payload);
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
            $deleted = $repository->delete((int)$id);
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

    return [
        'title' => $title,
        'date' => $date,
        'location' => $location,
        'details' => trim($payload['details'] ?? '')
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


