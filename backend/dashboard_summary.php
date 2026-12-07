<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('GET');
$user = requireAuth();
$pdo = getDbConnection();

if ($user['role'] === 'staff_requester') {
    $stmt = $pdo->prepare(
        "SELECT
            SUM(CASE WHEN deleted_at IS NULL AND status = 'pending' THEN 1 ELSE 0 END) AS pending_count,
            SUM(CASE WHEN deleted_at IS NULL AND status = 'in_progress' THEN 1 ELSE 0 END) AS in_progress_count,
            SUM(CASE WHEN deleted_at IS NULL AND status = 'ready' THEN 1 ELSE 0 END) AS ready_count,
            SUM(CASE WHEN deleted_at IS NULL THEN 1 ELSE 0 END) AS active_count
         FROM print_requests
         WHERE requester_id = :uid"
    );
    $stmt->execute([':uid' => (int)$user['user_id']]);
    $counts = $stmt->fetch() ?: [];

    jsonResponse(200, [
        'success' => true,
        'role' => $user['role'],
        'summary' => [
            'pending_count' => (int)($counts['pending_count'] ?? 0),
            'in_progress_count' => (int)($counts['in_progress_count'] ?? 0),
            'ready_count' => (int)($counts['ready_count'] ?? 0),
            'active_count' => (int)($counts['active_count'] ?? 0),
            'cancelled_count' => 0,
            'requester_count' => 0,
        ]
    ]);
}

// Print operator sees campus-wide active counts, cancelled history count, and registered requesters
$stmt = $pdo->query(
    "SELECT
        SUM(CASE WHEN deleted_at IS NULL AND status = 'pending' THEN 1 ELSE 0 END) AS pending_count,
        SUM(CASE WHEN deleted_at IS NULL AND status = 'in_progress' THEN 1 ELSE 0 END) AS in_progress_count,
        SUM(CASE WHEN deleted_at IS NULL AND status = 'ready' THEN 1 ELSE 0 END) AS ready_count,
        SUM(CASE WHEN deleted_at IS NULL THEN 1 ELSE 0 END) AS active_count,
        SUM(CASE WHEN deleted_at IS NOT NULL THEN 1 ELSE 0 END) AS cancelled_count
     FROM print_requests"
);
$counts = $stmt->fetch() ?: [];

$reqCountStmt = $pdo->query("SELECT COUNT(*) AS cnt FROM users WHERE role = 'staff_requester'");
$reqCount = (int)($reqCountStmt->fetch()['cnt'] ?? 0);

jsonResponse(200, [
    'success' => true,
    'role' => $user['role'],
    'summary' => [
        'pending_count' => (int)($counts['pending_count'] ?? 0),
        'in_progress_count' => (int)($counts['in_progress_count'] ?? 0),
        'ready_count' => (int)($counts['ready_count'] ?? 0),
        'active_count' => (int)($counts['active_count'] ?? 0),
        'cancelled_count' => (int)($counts['cancelled_count'] ?? 0),
        'requester_count' => $reqCount,
    ]
]);
