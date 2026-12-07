<?php
declare(strict_types=1);
require_once __DIR__ . '/config.php';

jsonResponse(200, [
    'success' => true,
    'service' => 'Campus Print Centre API (24RP01094)',
    'status' => 'online',
    'timestamp' => gmdate('Y-m-d\TH:i:s\Z')
]);
