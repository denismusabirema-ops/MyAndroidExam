<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('GET');
$user = requireAuth();
$pdo = getDbConnection();

$filter = trim((string)($_GET['filter'] ?? 'active'));
if (!in_array($filter, ['active', 'cancelled'], true)) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Invalid filter. Allowed values: active, cancelled.'
    ]);
}

if ($user['role'] === 'staff_requester') {
    if ($filter === 'cancelled') {
        jsonResponse(403, [
            'success' => false,
            'message' => 'Only print operators can view the cancelled jobs history list.'
        ]);
    }

    $stmt = $pdo->prepare(
        'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
         FROM print_requests pr
         INNER JOIN users u ON u.user_id = pr.requester_id
         WHERE pr.requester_id = :uid AND pr.deleted_at IS NULL
         ORDER BY pr.created_at DESC, pr.request_id DESC'
    );
    $stmt->execute([':uid' => (int)$user['user_id']]);
    $rows = $stmt->fetchAll();

    jsonResponse(200, [
        'success' => true,
        'filter' => 'active',
        'jobs' => array_map('formatJobRow', $rows)
    ]);
}

// Print operator
if ($filter === 'cancelled') {
    $stmt = $pdo->query(
        'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
         FROM print_requests pr
         INNER JOIN users u ON u.user_id = pr.requester_id
         WHERE pr.deleted_at IS NOT NULL
         ORDER BY pr.deleted_at DESC, pr.request_id DESC'
    );
    $rows = $stmt->fetchAll();

    jsonResponse(200, [
        'success' => true,
        'filter' => 'cancelled',
        'jobs' => array_map('formatJobRow', $rows)
    ]);
}

$stmt = $pdo->query(
    "SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
     FROM print_requests pr
     INNER JOIN users u ON u.user_id = pr.requester_id
     WHERE pr.deleted_at IS NULL
     ORDER BY FIELD(pr.status, 'pending', 'in_progress', 'ready'), pr.created_at DESC, pr.request_id DESC"
);
$rows = $stmt->fetchAll();

jsonResponse(200, [
    'success' => true,
    'filter' => 'active',
    'jobs' => array_map('formatJobRow', $rows)
]);
