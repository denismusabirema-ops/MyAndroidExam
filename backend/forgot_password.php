<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('POST');
$data = getRequestData();

$username = trim((string)($data['username'] ?? ''));
$fullName = trim((string)($data['full_name'] ?? ''));
$newPassword = (string)($data['new_password'] ?? '');

if ($username === '' || $fullName === '' || $newPassword === '') {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Username, registered full name, and new password are required.'
    ]);
}

validatePasswordRule($newPassword, 'New password');

$pdo = getDbConnection();
$stmt = $pdo->prepare(
    'SELECT user_id, full_name, username FROM users WHERE username = :username LIMIT 1'
);
$stmt->execute([':username' => $username]);
$user = $stmt->fetch();

// Verify both username and registered full name match (case-insensitive)
$normalize = static function (string $s): string {
    return mb_strtolower(preg_replace('/\s+/', ' ', trim($s)) ?? '');
};

if (!$user || $normalize($user['full_name']) !== $normalize($fullName)) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Verification failed. Username and registered full name do not match.'
    ]);
}

$newHash = password_hash($newPassword, PASSWORD_BCRYPT);
$update = $pdo->prepare('UPDATE users SET password_hash = :hash WHERE user_id = :uid');
$update->execute([
    ':hash' => $newHash,
    ':uid' => (int)$user['user_id'],
]);

jsonResponse(200, [
    'success' => true,
    'message' => 'Password reset successfully. You can now sign in with your new password.'
]);
