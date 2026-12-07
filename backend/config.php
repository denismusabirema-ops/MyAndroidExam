<?php
/**
 * Campus Print Centre (24RP01094) - Shared API Configuration & Security Helpers
 *
 * Deployment Note (AwardSpace / Shared Hosting):
 * Update DB_HOST, DB_NAME, DB_USER, DB_PASS, and APP_SECRET below
 * with your hosted MySQL database credentials before uploading.
 */

declare(strict_types=1);

header('Access-Control-Allow-Origin: *');
header('Access-Control-Allow-Methods: GET, POST, OPTIONS');
header('Access-Control-Allow-Headers: Content-Type, Authorization, X-Auth-Token');

if ($_SERVER['REQUEST_METHOD'] === 'OPTIONS') {
    http_response_code(204);
    exit;
}

// Optional local override file for testing without editing tracked defaults
if (file_exists(__DIR__ . '/config.local.php')) {
    require_once __DIR__ . '/config.local.php';
}

if (!defined('DB_HOST')) define('DB_HOST', 'fdb1030.awardspace.net');
if (!defined('DB_NAME')) define('DB_NAME', 'your_awardspace_db_name');
if (!defined('DB_USER')) define('DB_USER', 'your_awardspace_db_user');
if (!defined('DB_PASS')) define('DB_PASS', 'your_awardspace_db_password');
if (!defined('DB_CHARSET')) define('DB_CHARSET', 'utf8mb4');

if (!defined('APP_SECRET')) {
    define('APP_SECRET', '24RP01094_InkFlow_PrintCentre_HMAC_Key_ChangeInProd_2026!');
}
if (!defined('TOKEN_TTL_SECONDS')) {
    define('TOKEN_TTL_SECONDS', 86400 * 7); // 7 days
}
if (!defined('MAX_PDF_BYTES')) {
    define('MAX_PDF_BYTES', 10 * 1024 * 1024); // 10 MB
}
if (!defined('UPLOAD_DIR')) {
    define('UPLOAD_DIR', __DIR__ . DIRECTORY_SEPARATOR . 'uploads');
}

/**
 * Create a UTF-8 PDO connection to MySQL.
 */
function getDbConnection(): PDO
{
    static $pdo = null;
    if ($pdo instanceof PDO) {
        return $pdo;
    }

    $dsn = sprintf(
        'mysql:host=%s;dbname=%s;charset=%s',
        DB_HOST,
        DB_NAME,
        DB_CHARSET
    );

    try {
        $pdo = new PDO($dsn, DB_USER, DB_PASS, [
            PDO::ATTR_ERRMODE => PDO::ERRMODE_EXCEPTION,
            PDO::ATTR_DEFAULT_FETCH_MODE => PDO::FETCH_ASSOC,
            PDO::ATTR_EMULATE_PREPARES => false,
        ]);
        return $pdo;
    } catch (PDOException $e) {
        jsonResponse(500, [
            'success' => false,
            'message' => 'Database connection failed. Please check server configuration.'
        ]);
    }
}

/**
 * Send a JSON response and terminate execution.
 */
function jsonResponse(int $statusCode, array $payload): void
{
    http_response_code($statusCode);
    header('Content-Type: application/json; charset=utf-8');
    echo json_encode($payload, JSON_UNESCAPED_SLASHES | JSON_UNESCAPED_UNICODE);
    exit;
}

/**
 * Require a specific HTTP method.
 */
function requireMethod(string $expectedMethod): void
{
    if (strtoupper($_SERVER['REQUEST_METHOD'] ?? '') !== strtoupper($expectedMethod)) {
        jsonResponse(405, [
            'success' => false,
            'message' => "Method not allowed. Expected {$expectedMethod}."
        ]);
    }
}

/**
 * Parse JSON body or standard POST form fields uniformly.
 */
function getRequestData(): array
{
    if (!empty($_POST)) {
        return $_POST;
    }
    $raw = file_get_contents('php://input');
    if ($raw === false || trim($raw) === '') {
        return [];
    }
    $decoded = json_decode($raw, true);
    return is_array($decoded) ? $decoded : [];
}

/**
 * Base64URL helpers for stateless HMAC tokens.
 */
function base64UrlEncode(string $data): string
{
    return rtrim(strtr(base64_encode($data), '+/', '-_'), '=');
}

function base64UrlDecode(string $data): string
{
    $remainder = strlen($data) % 4;
    if ($remainder > 0) {
        $data .= str_repeat('=', 4 - $remainder);
    }
    $decoded = base64_decode(strtr($data, '-_', '+/'), true);
    return $decoded === false ? '' : $decoded;
}

/**
 * Generate a signed HMAC-SHA256 authentication token.
 */
function generateAuthToken(array $user): string
{
    $payload = [
        'uid' => (int)$user['user_id'],
        'usr' => $user['username'],
        'rol' => $user['role'],
        'exp' => time() + TOKEN_TTL_SECONDS
    ];
    $encoded = base64UrlEncode(json_encode($payload));
    $sig = base64UrlEncode(hash_hmac('sha256', $encoded, APP_SECRET, true));
    return $encoded . '.' . $sig;
}

/**
 * Extract authentication token from X-Auth-Token, Authorization Bearer, or query param.
 */
function extractBearerToken(): ?string
{
    $headers = function_exists('getallheaders') ? getallheaders() : [];
    $normalized = [];
    foreach ($headers as $k => $v) {
        $normalized[strtolower((string)$k)] = trim((string)$v);
    }

    if (!empty($normalized['x-auth-token'])) {
        return $normalized['x-auth-token'];
    }
    if (!empty($_SERVER['HTTP_X_AUTH_TOKEN'])) {
        return trim((string)$_SERVER['HTTP_X_AUTH_TOKEN']);
    }

    $authHeader = $normalized['authorization']
        ?? $_SERVER['HTTP_AUTHORIZATION']
        ?? $_SERVER['REDIRECT_HTTP_AUTHORIZATION']
        ?? '';
    if (preg_match('/^Bearer\s+(.+)$/i', trim((string)$authHeader), $matches)) {
        return trim($matches[1]);
    }

    if (!empty($_GET['token'])) {
        return trim((string)$_GET['token']);
    }
    return null;
}

/**
 * Verify the caller's token against the database and optional role whitelist.
 */
function requireAuth(?array $allowedRoles = null): array
{
    $token = extractBearerToken();
    if ($token === null || $token === '') {
        jsonResponse(401, [
            'success' => false,
            'message' => 'Authentication required. Please sign in.'
        ]);
    }

    $parts = explode('.', $token);
    if (count($parts) !== 2) {
        jsonResponse(401, [
            'success' => false,
            'message' => 'Invalid authentication token.'
        ]);
    }

    [$encodedPayload, $providedSig] = $parts;
    $expectedSig = base64UrlEncode(hash_hmac('sha256', $encodedPayload, APP_SECRET, true));
    if (!hash_equals($expectedSig, $providedSig)) {
        jsonResponse(401, [
            'success' => false,
            'message' => 'Invalid or tampered authentication token.'
        ]);
    }

    $payloadJson = base64UrlDecode($encodedPayload);
    $payload = json_decode($payloadJson, true);
    if (!is_array($payload) || empty($payload['uid']) || empty($payload['exp'])) {
        jsonResponse(401, [
            'success' => false,
            'message' => 'Malformed authentication token.'
        ]);
    }

    if ((int)$payload['exp'] < time()) {
        jsonResponse(401, [
            'success' => false,
            'message' => 'Session expired. Please sign in again.'
        ]);
    }

    $pdo = getDbConnection();
    $stmt = $pdo->prepare('SELECT user_id, full_name, username, role FROM users WHERE user_id = :uid LIMIT 1');
    $stmt->execute([':uid' => (int)$payload['uid']]);
    $user = $stmt->fetch();

    if (!$user) {
        jsonResponse(401, [
            'success' => false,
            'message' => 'Account no longer exists.'
        ]);
    }

    if ($allowedRoles !== null && !in_array($user['role'], $allowedRoles, true)) {
        jsonResponse(403, [
            'success' => false,
            'message' => 'Access denied. Your role does not have permission for this action.'
        ]);
    }

    return $user;
}

/**
 * Validate password format: 8 to 16 characters, including at least one special character.
 */
function validatePasswordRule(string $password, string $fieldLabel = 'Password'): void
{
    if (!preg_match('/\A(?=.*[^a-zA-Z0-9])[a-zA-Z0-9[:punct:]]{8,16}\z/', $password)) {
        jsonResponse(400, [
            'success' => false,
            'message' => "{$fieldLabel} must be 8 to 16 characters and include at least one special character."
        ]);
    }
}

/**
 * Validate job form metadata (document_title, page_count, copies, print_mode).
 */
function validateJobInput(array $data): array
{
    $title = trim((string)($data['document_title'] ?? ''));
    $pageCount = filter_var($data['page_count'] ?? null, FILTER_VALIDATE_INT);
    $copies = filter_var($data['copies'] ?? null, FILTER_VALIDATE_INT);
    $printMode = trim((string)($data['print_mode'] ?? ''));

    if ($title === '' || mb_strlen($title) > 255) {
        jsonResponse(400, [
            'success' => false,
            'message' => 'Document title is required and must be under 255 characters.'
        ]);
    }
    if ($pageCount === false || $pageCount < 1 || $pageCount > 10000) {
        jsonResponse(400, [
            'success' => false,
            'message' => 'Page count must be a whole number of at least 1.'
        ]);
    }
    if ($copies === false || $copies < 1 || $copies > 5000) {
        jsonResponse(400, [
            'success' => false,
            'message' => 'Number of copies must be a whole number of at least 1.'
        ]);
    }
    if (!in_array($printMode, ['black_and_white', 'colour'], true)) {
        jsonResponse(400, [
            'success' => false,
            'message' => 'Print mode must be either black_and_white or colour.'
        ]);
    }

    return [
        'document_title' => $title,
        'page_count' => (int)$pageCount,
        'copies' => (int)$copies,
        'print_mode' => $printMode,
    ];
}

/**
 * Validate and store an uploaded PDF inside backend/uploads/.
 */
function saveUploadedPdf(array $file, int $requesterId): string
{
    if (($file['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_OK) {
        jsonResponse(400, [
            'success' => false,
            'message' => 'PDF upload failed (error code ' . (int)($file['error'] ?? -1) . ').'
        ]);
    }

    $size = (int)($file['size'] ?? 0);
    if ($size <= 0 || $size > MAX_PDF_BYTES) {
        jsonResponse(400, [
            'success' => false,
            'message' => 'Uploaded PDF must be between 1 byte and 10 MB.'
        ]);
    }

    $originalName = (string)($file['name'] ?? '');
    $ext = strtolower(pathinfo($originalName, PATHINFO_EXTENSION));
    if ($ext !== 'pdf') {
        jsonResponse(400, [
            'success' => false,
            'message' => 'Only PDF (.pdf) files are accepted.'
        ]);
    }

    $tmpPath = (string)($file['tmp_name'] ?? '');
    if ($tmpPath === '' || !is_uploaded_file($tmpPath)) {
        jsonResponse(400, [
            'success' => false,
            'message' => 'Invalid file upload source.'
        ]);
    }

    // Verify PDF magic header (%PDF-)
    $fh = fopen($tmpPath, 'rb');
    $magic = $fh ? fread($fh, 5) : '';
    if ($fh) {
        fclose($fh);
    }
    if ($magic !== '%PDF-') {
        jsonResponse(400, [
            'success' => false,
            'message' => 'The selected file is not a valid PDF document.'
        ]);
    }

    if (!is_dir(UPLOAD_DIR) && !mkdir(UPLOAD_DIR, 0755, true)) {
        jsonResponse(500, [
            'success' => false,
            'message' => 'Unable to initialize PDF upload directory on server.'
        ]);
    }

    $safeFilename = sprintf(
        'job_%d_%s_%s.pdf',
        $requesterId,
        date('Ymd_His'),
        bin2hex(random_bytes(5))
    );
    $destination = UPLOAD_DIR . DIRECTORY_SEPARATOR . $safeFilename;

    if (!move_uploaded_file($tmpPath, $destination)) {
        jsonResponse(500, [
            'success' => false,
            'message' => 'Failed to save uploaded PDF on server.'
        ]);
    }

    return 'uploads/' . $safeFilename;
}

/**
 * Format a print_requests DB row into a consistent API JSON object.
 */
function formatJobRow(array $row): array
{
    $isCancelled = !empty($row['deleted_at']);
    $pageCount = (int)$row['page_count'];
    $copies = (int)$row['copies'];

    return [
        'request_id' => (int)$row['request_id'],
        'requester_id' => (int)$row['requester_id'],
        'requester_name' => $row['requester_name'] ?? '',
        'requester_username' => $row['requester_username'] ?? '',
        'document_title' => $row['document_title'],
        'page_count' => $pageCount,
        'copies' => $copies,
        'total_sheets' => $pageCount * $copies,
        'print_mode' => $row['print_mode'],
        'file_path' => $row['file_path'],
        'file_name' => basename((string)$row['file_path']),
        'status' => $row['status'],
        'display_status' => $isCancelled ? 'cancelled' : $row['status'],
        'is_cancelled' => $isCancelled,
        'created_at' => $row['created_at'],
        'deleted_at' => $row['deleted_at'],
    ];
}
