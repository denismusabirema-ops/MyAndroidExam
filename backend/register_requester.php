<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('POST');
$operator = requireAuth(['print_operator']);
$data = getRequestData();

$fullName = trim((string)($data['full_name'] ?? ''));
$username = trim((string)($data['username'] ?? ''));
$password = (string)($data['password'] ?? '');

if ($fullName === '' || mb_strlen($fullName) > 100) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Full name is required and must be under 100 characters.'
    ]);
}

if (!preg_match('/^[a-zA-Z0-9_\.\-]{3,50}$/', $username)) {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Username must be 3-50 characters (letters, numbers, dot, underscore, hyphen).'
    ]);
}

validatePasswordRule($password, 'Password');

$pdo = getDbConnection();
$check = $pdo->prepare('SELECT user_id FROM users WHERE username = :username LIMIT 1');
$check->execute([':username' => $username]);
if ($check->fetch()) {
    jsonResponse(409, [
        'success' => false,
        'message' => 'That username is already registered. Please choose another.'
    ]);
}

$passwordHash = password_hash($password, PASSWORD_BCRYPT);
$insert = $pdo->prepare(
    "INSERT INTO users (full_name, username, password_hash, role)
     VALUES (:full_name, :username, :password_hash, 'staff_requester')"
);
$insert->execute([
    ':full_name' => $fullName,
    ':username' => $username,
    ':password_hash' => $passwordHash,
]);

$newUserId = (int)$pdo->lastInsertId();

jsonResponse(201, [
    'success' => true,
    'message' => "Staff requester '{$fullName}' registered successfully.",
    'registered_by' => $operator['username'],
    'user' => [
        'user_id' => $newUserId,
        'full_name' => $fullName,
        'username' => $username,
        'role' => 'staff_requester',
    ]
]);
