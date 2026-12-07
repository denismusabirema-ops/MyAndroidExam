<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('GET');
$user = requireAuth();

$requestId = filter_var($_GET['request_id'] ?? null, FILTER_VALIDATE_INT);
if ($requestId === false || $requestId < 1) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Valid request_id is required.'
    ]);
}

$pdo = getDbConnection();
$stmt = $pdo->prepare(
    'SELECT request_id, requester_id, document_title, file_path
     FROM print_requests
     WHERE request_id = :id
     LIMIT 1'
);
$stmt->execute([':id' => (int)$requestId]);
$job = $stmt->fetch();

if (!$job) {
    jsonResponse(404, [
        'success' => false,
        'message' => 'Print request not found.'
    ]);
}

// Print operators can retrieve any job PDF (active or cancelled); requesters only their own
if ($user['role'] !== 'print_operator' && (int)$job['requester_id'] !== (int)$user['user_id']) {
    jsonResponse(403, [
        'success' => false,
        'message' => 'You do not have permission to access this PDF file.'
    ]);
}

$relativePath = ltrim((string)$job['file_path'], '/\\');
$baseUploadDir = realpath(UPLOAD_DIR);
$fullPath = realpath(__DIR__ . DIRECTORY_SEPARATOR . $relativePath);

if ($baseUploadDir === false || $fullPath === false || strpos($fullPath, $baseUploadDir) !== 0 || !is_file($fullPath)) {
    jsonResponse(404, [
        'success' => false,
        'message' => 'Uploaded PDF file could not be located on the server.'
    ]);
}

$safeDownloadName = preg_replace('/[^a-zA-Z0-9_\-\.]/', '_', (string)$job['document_title']);
if ($safeDownloadName === '' || $safeDownloadName === null) {
    $safeDownloadName = 'print_job_' . (int)$job['request_id'];
}
if (substr(strtolower($safeDownloadName), -4) !== '.pdf') {
    $safeDownloadName .= '.pdf';
}

header('Content-Type: application/pdf');
header('Content-Length: ' . filesize($fullPath));
header('Content-Disposition: inline; filename="' . $safeDownloadName . '"');
header('Cache-Control: private, max-age=0, must-revalidate');
readfile($fullPath);
exit;
