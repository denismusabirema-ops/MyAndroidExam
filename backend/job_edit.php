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
        'message' => 'You can only edit your own print requests.'
    ]);
}
if ($existing['deleted_at'] !== null) {
    jsonResponse(409, [
        'success' => false,
        'message' => 'Cancelled print requests cannot be edited.'
    ]);
}
if ($existing['status'] !== 'pending') {
    jsonResponse(409, [
        'success' => false,
        'message' => 'Only Pending jobs can be edited. This job is already ' . $existing['status'] . '.'
    ]);
}

$validated = validateJobInput($data);
$newFilePath = $existing['file_path'];

if (!empty($_FILES['pdf_file']) && ($_FILES['pdf_file']['error'] ?? UPLOAD_ERR_NO_FILE) !== UPLOAD_ERR_NO_FILE) {
    $newFilePath = saveUploadedPdf($_FILES['pdf_file'], (int)$user['user_id']);
}

$update = $pdo->prepare(
    'UPDATE print_requests
     SET document_title = :document_title,
         page_count = :page_count,
         copies = :copies,
         print_mode = :print_mode,
         file_path = :file_path
     WHERE request_id = :id AND requester_id = :uid AND deleted_at IS NULL AND status = \'pending\''
);
$update->execute([
    ':document_title' => $validated['document_title'],
    ':page_count' => $validated['page_count'],
    ':copies' => $validated['copies'],
    ':print_mode' => $validated['print_mode'],
    ':file_path' => $newFilePath,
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
$updated = $fetch->fetch();

jsonResponse(200, [
    'success' => true,
    'message' => 'Pending print request updated successfully.',
    'job' => formatJobRow($updated)
]);
