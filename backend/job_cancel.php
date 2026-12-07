<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('POST');
$user = requireAuth(['staff_requester']);
$data = getRequestData();

$requestId = filter_var($data['request_id'] ?? null, FILTER_VALIDATE_INT);
if ($requestId === false || $requestId < 1) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Valid request_id is required.'
    ]);
}

$pdo = getDbConnection();
$stmt = $pdo->prepare(
    'SELECT * FROM print_requests WHERE request_id = :id LIMIT 1'
);
$stmt->execute([':id' => (int)$requestId]);
$existing = $stmt->fetch();

if (!$existing) {
    jsonResponse(404, [
        'success' => false,
        'message' => 'Print request not found.'
    ]);
}
if ((int)$existing['requester_id'] !== (int)$user['user_id']) {
    jsonResponse(403, [
        'success' => false,
        'message' => 'You can only cancel your own print requests.'
    ]);
}
if ($existing['deleted_at'] !== null) {
    jsonResponse(409, [
        'success' => false,
        'message' => 'This print request has already been cancelled.'
    ]);
}
if ($existing['status'] !== 'pending') {
    jsonResponse(409, [
        'success' => false,
        'message' => 'Only Pending jobs can be cancelled. Current status: ' . $existing['status'] . '.'
    ]);
}

// Soft-delete ONLY: sets deleted_at while preserving row, PDF file, and requester FK
$update = $pdo->prepare(
    "UPDATE print_requests
     SET deleted_at = NOW()
     WHERE request_id = :id
       AND requester_id = :uid
       AND deleted_at IS NULL
       AND status = 'pending'"
);
$update->execute([
    ':id' => (int)$requestId,
    ':uid' => (int)$user['user_id'],
]);

$fetch = $pdo->prepare(
    'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
     FROM print_requests pr
     INNER JOIN users u ON u.user_id = pr.requester_id
     WHERE pr.request_id = :id'
);
$fetch->execute([':id' => (int)$requestId]);
$cancelled = $fetch->fetch();

jsonResponse(200, [
    'success' => true,
    'message' => 'Print request cancelled and moved to operator history.',
    'job' => formatJobRow($cancelled)
]);
