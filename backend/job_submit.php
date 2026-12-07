<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('POST');
$user = requireAuth(['staff_requester']);

$validated = validateJobInput($_POST);
if (empty($_FILES['pdf_file'])) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'A PDF file upload (pdf_file) is required.'
    ]);
}

$filePath = saveUploadedPdf($_FILES['pdf_file'], (int)$user['user_id']);

$pdo = getDbConnection();
$stmt = $pdo->prepare(
    "INSERT INTO print_requests
        (requester_id, document_title, page_count, copies, print_mode, file_path, status, created_at, deleted_at)
     VALUES
        (:requester_id, :document_title, :page_count, :copies, :print_mode, :file_path, 'pending', NOW(), NULL)"
);
$stmt->execute([
    ':requester_id' => (int)$user['user_id'],
    ':document_title' => $validated['document_title'],
    ':page_count' => $validated['page_count'],
    ':copies' => $validated['copies'],
    ':print_mode' => $validated['print_mode'],
    ':file_path' => $filePath,
]);

$newId = (int)$pdo->lastInsertId();
$fetch = $pdo->prepare(
    'SELECT pr.*, u.full_name AS requester_name, u.username AS requester_username
     FROM print_requests pr
     INNER JOIN users u ON u.user_id = pr.requester_id
     WHERE pr.request_id = :id'
);
$fetch->execute([':id' => $newId]);
$job = $fetch->fetch();

jsonResponse(201, [
    'success' => true,
    'message' => 'Print request submitted successfully as Pending.',
    'job' => formatJobRow($job)
]);
