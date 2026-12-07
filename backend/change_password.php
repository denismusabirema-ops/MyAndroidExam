<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('POST');
$authUser = requireAuth();
$data = getRequestData();

$currentPassword = (string)($data['current_password'] ?? '');
$newPassword = (string)($data['new_password'] ?? '');

if ($currentPassword === '' || $newPassword === '') {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Current password and new password are required.'
    ]);
}

validatePasswordRule($currentPassword, 'Current password');
validatePasswordRule($newPassword, 'New password');

if ($currentPassword === $newPassword) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'New password must be different from your current password.'
    ]);
}

$pdo = getDbConnection();
$stmt = $pdo->prepare('SELECT user_id, password_hash FROM users WHERE user_id = :uid LIMIT 1');
$stmt->execute([':uid' => (int)$authUser['user_id']]);
$row = $stmt->fetch();

if (!$row || !password_verify($currentPassword, $row['password_hash'])) {
    jsonResponse(401, [
        'success' => false,
        'message' => 'Current password is incorrect.'
    ]);
}

$newHash = password_hash($newPassword, PASSWORD_BCRYPT);
$update = $pdo->prepare('UPDATE users SET password_hash = :hash WHERE user_id = :uid');
$update->execute([
    ':hash' => $newHash,
    ':uid' => (int)$authUser['user_id'],
]);

jsonResponse(200, [
    'success' => true,
    'message' => 'Password changed successfully.'
]);
