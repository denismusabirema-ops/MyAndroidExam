<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('POST');
$user = requireAuth(['print_operator']);
$data = getRequestData();

$requestId = filter_var($data['request_id'] ?? null, FILTER_VALIDATE_INT);
$targetStatus = trim((string)($data['status'] ?? ''));

if ($requestId === false || $requestId < 1) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Valid request_id is required.'
    ]);
}
if (!in_array($targetStatus, ['in_progress', 'ready'], true)) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Invalid target status. Allowed transitions: in_progress, ready.'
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
if ($existing['deleted_at'] !== null) {
    jsonResponse(409, [
        'success' => false,
        'message' => 'Cancelled jobs cannot change status.'
    ]);
}

// Enforce strict sequential lifecycle: pending -> in_progress -> ready
$allowedTransitions = [
    'pending' => 'in_progress',
    'in_progress' => 'ready',
];

$currentStatus = $existing['status'];
if (!isset($allowedTransitions[$currentStatus]) || $allowedTransitions[$currentStatus] !== $targetStatus) {
    jsonResponse(409, [
        'success' => false,
        'message' => sprintf(
            'Invalid status transition from %s to %s. Jobs must move strictly Pending -> In Progress -> Ready.',
            $currentStatus,
            $targetStatus
        )
    ]);
}

$update = $pdo->prepare(
    'UPDATE print_requests SET status = :status WHERE request_id = :id AND deleted_at IS NULL'
);
$update->execute([
    ':status' => $targetStatus,
    ':id' => (int)$requestId,
]);

$fetch = $pdo->prepare(
    'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
     FROM print_requests pr
     INNER JOIN users u ON u.user_id = pr.requester_id
     WHERE pr.request_id = :id'
);
$fetch->execute([':id' => (int)$requestId]);
$updated = $fetch->fetch();

jsonResponse(200, [
    'success' => true,
    'message' => $targetStatus === 'in_progress'
        ? 'Job moved to In Progress.'
        : 'Job marked as Ready for pickup.',
    'job' => formatJobRow($updated)
]);
