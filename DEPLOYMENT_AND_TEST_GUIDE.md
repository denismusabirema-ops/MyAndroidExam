# Deployment & Assessor Verification Guide — Campus Print Centre (`24RP01094`)

## 1. Deliverables Included in This Project

| Deliverable | Location |
|---|---|
| Android Studio Project (Java + XML) | `app/` (`com.example.a24rp01094`) |
| PHP REST API Source | `backend/` |
| MySQL Schema & Seed Export | `database/schema_and_seed.sql` |
| Entity Relationship Diagram (ERD) | `database/erd_diagram.png`, `database/erd_diagram.svg`, `database/ERD.md` |
| Test Credentials File | `requirements.txt` |
| Installable Debug APK | `app/build/outputs/apk/debug/app-debug.apk` |

---

## 2. Hosting Deployment (AwardSpace / Public Domain or Subdomain)

> **Important:** The assignment prohibits `localhost` and IP-address API URLs. Deploy `backend/` and `database/schema_and_seed.sql` to a public domain/subdomain such as AwardSpace (`www.awardspace.com`).

1. **Create MySQL Database** in your hosting control panel and note your `DB_HOST`, `DB_NAME`, `DB_USER`, and `DB_PASS`.
2. **Import Schema & Two Preconfigured Accounts**:
   - Open **phpMyAdmin**, select your newly created database, and import `database/schema_and_seed.sql`.
   - Confirm `users` contains exactly **2** preconfigured rows (`requester1` and `operator1`) and `print_requests` exists with foreign key `fk_print_requests_requester` (`ON DELETE RESTRICT`).
3. **Configure & Upload PHP API**:
   - Edit `backend/config.php` and set `DB_HOST`, `DB_NAME`, `DB_USER`, `DB_PASS`, and a custom `APP_SECRET`.
   - Upload all contents of `backend/` to your domain folder, e.g. `https://your-subdomain.atwebpages.com/api/`.
   - Ensure `backend/uploads/` is writable (`chmod 755` or `775`) and retains `.htaccess`.
   - Verify in a browser: opening `https://your-subdomain.atwebpages.com/api/index.php` returns `{"success":true,"status":"online",...}`.
4. **Point Android App to Your Hosted Domain & Rebuild APK**:
   - Update `BASE_URL` in `app/src/main/java/com/example/a24rp01094/config/ApiConfig.java` to your live URL (ending with `/`).
   - Update the URL line in `requirements.txt` to match.
   - Rebuild the APK via `./gradlew.bat assembleDebug` (or **Build > Build APK(s)** in Android Studio).

---

## 3. End-to-End Verification Checklist (Matches Marking Rubric)

1. **Both Accounts & Rejection of Invalid Credentials**:
   - Attempt sign-in with wrong password → rejected with `Invalid username or password.`
   - Sign in as `requester1` / `Req2026Pass` → reaches `DashboardActivity` showing Staff Requester actions only.
2. **Requester Workflow (Two Jobs)**:
   - Submit Job A with a PDF (e.g., `Course Outline`, 5 pages, 2 copies, `Black & White`) → starts as `Pending`.
   - Submit Job B with a PDF (e.g., `Lab Manual`, 12 pages, 1 copy, `Colour`) → starts as `Pending`.
   - Edit Job A while `Pending` (e.g., change copies to 4) → saved and refreshed.
   - Cancel Job B with the confirmation dialog → sets `deleted_at` in MySQL, disappears from active list, keeps row & PDF file.
3. **Operator Workflow & Permissions**:
   - Sign out and sign in as `operator1` / `Op2026Pass` → reaches the **same** `DashboardActivity` showing Print Operator actions.
   - Open **Cancelled Jobs History** → confirm Job B appears as `Cancelled` with its `deleted_at` timestamp and retained PDF.
   - Open **Active Print Queue** → verify requester name (`Alice Uwimana`) is shown on Job A, tap **Open PDF** to view the uploaded PDF natively, tap **Start Printing** (`pending -> in_progress`), then **Mark Ready** (`in_progress -> ready`).
   - Open **Register Staff Requester** → create a new `staff_requester` account and verify they can sign in.
4. **Final Verification**:
   - Sign in again as `requester1` and confirm Job A displays `Ready` in `My Print Jobs` and `JobStatusActivity`.
   - Confirm API rejects any attempt by `staff_requester` to call `job_status.php` (`403 Forbidden`).
