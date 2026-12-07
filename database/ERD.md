# Entity Relationship Diagram (ERD) — Campus Print Centre (`24RP01094`)

## Visual Diagram

See also the standalone diagram files in this folder:
- [erd_diagram.svg](erd_diagram.svg)
- [erd_diagram.png](erd_diagram.png)

```mermaid
erDiagram
    USERS {
        INT user_id PK "AUTO_INCREMENT"
        VARCHAR(100) full_name "NOT NULL"
        VARCHAR(50) username UK "NOT NULL, UNIQUE"
        VARCHAR(255) password_hash "NOT NULL (bcrypt)"
        ENUM role "staff_requester | print_operator"
    }

    PRINT_REQUESTS {
        INT request_id PK "AUTO_INCREMENT"
        INT requester_id FK "NOT NULL -> USERS.user_id"
        VARCHAR(255) document_title "NOT NULL"
        INT page_count "NOT NULL (>= 1)"
        INT copies "NOT NULL (>= 1)"
        ENUM print_mode "black_and_white | colour"
        VARCHAR(255) file_path "NOT NULL (uploaded PDF path)"
        ENUM status "pending | in_progress | ready"
        DATETIME created_at "NOT NULL DEFAULT CURRENT_TIMESTAMP"
        DATETIME deleted_at "NULL until cancelled (soft delete)"
    }

    USERS ||--o{ PRINT_REQUESTS : "submits (1:N)"
```

## Cardinality & Integrity Rules

1. **One-to-Many (`1 : N`) Relationship (`USERS` submits `PRINT_REQUESTS`)**:
   - One `USERS` record (specifically with `role = 'staff_requester'`) can submit **zero or many** `PRINT_REQUESTS` records.
   - Each `PRINT_REQUESTS` record belongs to **exactly one** `USERS` record via the required foreign key `requester_id`.
2. **Referential Integrity (No Cascading / Hard Deletes)**:
   - Foreign key `fk_print_requests_requester` uses `ON DELETE RESTRICT ON UPDATE CASCADE`.
   - Cancelling a print request sets `PRINT_REQUESTS.deleted_at = NOW()` while preserving the row, the `requester_id` relationship, and the uploaded PDF file at `file_path`.
3. **Authentication & Security**:
   - `USERS.password_hash` stores PHP `PASSWORD_BCRYPT` (`$2y$10$...`) hashes; plaintext passwords are never stored.
   - Exactly two preconfigured accounts are seeded (`requester1` as `staff_requester` and `operator1` as `print_operator`). Print operators may register additional `staff_requester` accounts.
