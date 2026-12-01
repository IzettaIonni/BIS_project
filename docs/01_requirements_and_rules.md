# System Requirements & Business Rules (Gym Booking System)

## 1. Authentication & User Profile

### Roles & Access Control (RBAC)
* **Guest (Unauthenticated):** Access only to Login, Registration, and UI language switcher (`EN` / `RU` / `KZ`).
* **Member (Gym Client):** Access to personal profile, schedule & slot booking, QR check-in, workout plan builder, active workout mode, personal analytics, AI assistant, and personal gamification progress. Access to other users' data and the Admin Panel is strictly forbidden.
* **Admin (Administrator):** Full access to all Member features plus access to the **Admin Panel** (CRUD operations for schedule slots, exercise catalog & muscle group mappings, user/membership management, QR booking validation/logs, and gamification rules).

### User Profile Fields
* **System-managed (Read-only for users):** `user_id`, `role` (`Member` / `Admin`), `membership_status` (`Active` / `Expired`), `points` (XP), `streak_days` (consecutive workout/visit streak), `badges` (earned achievements).
* **User-editable:** `full_name`, `email`, `preferred_lang` (`EN` / `RU` / `KZ`), `fitness_level` (`Beginner` / `Intermediate` / `Advanced`), `goal` (`Weight Loss` / `Muscle Gain` / `Endurance`).

### Authentication Flows
1. **Registration:** User enters `full_name`, `email`, `password`, and selects `preferred_lang` $\rightarrow$ system validates email uniqueness $\rightarrow$ creates account with default `Member` role $\rightarrow$ automatically logs in and redirects to Dashboard/Profile.
2. **Login:** User enters `email` and `password` $\rightarrow$ system validates credentials $\rightarrow$ on success, issues session/token and redirects to Dashboard (if `Admin`, the Admin Panel navigation item becomes visible); on failure, displays an error message without clearing the entered email.
3. **Profile Update:** User edits `full_name`, `fitness_level`, `goal`, or `preferred_lang` $\rightarrow$ clicks "Save" $\rightarrow$ updates data and immediately switches UI language without page reload.
4. **Logout:** User clicks "Logout" $\rightarrow$ clears session/token $\rightarrow$ redirects to Login screen (protected routes become inaccessible).

---

## 2. Schedule, Slot Selection & 1-Hour QR Check-in

### Schedule Slot Rules
* Each slot (`schedule_slot`) defines: `date`, `start_at`, `end_at`, `workout_type / hall`, and `capacity` (e.g., max 15 spots).
* A slot is available for booking only if `booked_count < capacity` and current time is prior to `start_at`.
* A user cannot book the same slot twice or book two overlapping time slots.

### Strict 1-Hour QR Check-in Rule
Let $T_{\text{start}}$ be the slot start time and $T_{\text{now}}$ be the current server time:
1. **More than 1 hour before start ($T_{\text{now}} < T_{\text{start}} - 60\text{ min}$):** The QR Check-in button is disabled. UI displays a countdown/hint: *"QR check-in opens 1 hour before start"*.
2. **Valid Check-in Window ($T_{\text{start}} - 60\text{ min} \le T_{\text{now}} \le T_{\text{start}}$):** The QR Check-in button becomes active. User opens their unique single-use QR code (or scans/confirms via demo action). Booking status changes to `confirmed`, and gamification XP is awarded.
3. **After Session Start ($T_{\text{now}} > T_{\text{start}}$):** If not confirmed within the 1-hour window, the window closes, QR check-in is permanently disabled, and booking status transitions to `missed`.
4. **Cancellation:** A user may cancel a `booked` slot anytime before $T_{\text{start}}$ $\rightarrow$ status changes to `cancelled`, and slot capacity is freed up.

### Booking Status Lifecycle
* `booked` — Slot is reserved by the user and awaiting the check-in window.
* `confirmed` — Attendance verified via QR strictly within $[T_{\text{start}} - 60\text{ min};\, T_{\text{start}}]$.
* `cancelled` — Cancelled by the user prior to $T_{\text{start}}$.
* `missed` — User failed to confirm via QR before $T_{\text{start}}$.

---

## 3. Workout Plan Builder & Active Workout Mode

### Plan vs. Active Workout Comparison

| Criteria | Workout Plan (`workout_plan`) | Active Workout (`workout_session`) |
| :--- | :--- | :--- |
| **Purpose** | Reusable template/blueprint for future workouts | Live execution of a workout in real time |
| **Timer** | None | Live running stopwatch tracking session duration |
| **Exercise List** | Add, remove, and reorder freely at any time | Add, remove, and reorder **only while `in_progress`** |
| **Parameters (Weight, Reps, Sets)** | Target/planned values | Actual logged values, editable on the fly per set |
| **Analytics Impact** | Excluded from charts | Included in Pie & Line charts and XP upon completion |

### Post-Completion Freeze Rule & Allowed Comment
1. **During Session (`status = in_progress`):** User sees the live timer, reorders exercises (up/down or drag-and-drop), and updates actual weight, reps, and sets.
2. **Clicking "Finish Workout" (`status = completed`):**
   * The timer stops and records final session duration.
   * **Strict Exercise List Freeze:** Adding, deleting, reordering exercises, or editing weights, reps, and sets is **completely locked** (`read-only` in UI and blocked on API/logic level).
   * **Allowed Comment:** The "Workout Comment" text field remains unlocked and editable even after completion. Users can add or update their reflection note via "Save Comment" without altering exercise records or analytics.