<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

requireMethod('POST');
$data = getRequestData();

$username = trim((string)($data['username'] ?? ''));
$password = (string)($data['password'] ?? '');

if ($username === '' || $password === '') {
    jsonResponse(400, [
        'success' => false,
        'message' => 'Username and password are required.'
    ]);
}
validatePasswordRule($password, 'Password');

$pdo = getDbConnection();
$stmt = $pdo->prepare(
    'SELECT user_id, full_name, username, password_hash, role
     FROM users
     WHERE username = :username
     LIMIT 1'
);
$stmt->execute([':username' => $username]);
$user = $stmt->fetch();

if (!$user || !password_verify($password, $user['password_hash'])) {
    jsonResponse(401, [
        'success' => false,
        'message' => 'Invalid username or password.'
    ]);
}

$token = generateAuthToken($user);

jsonResponse(200, [
    'success' => true,
    'message' => 'Signed in successfully.',
    'token' => $token,
    'user' => [
        'user_id' => (int)$user['user_id'],
        'full_name' => $user['full_name'],
        'username' => $user['username'],
        'role' => $user['role'],
    ]
]);
