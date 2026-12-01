# Step-by-Step User Action Flows (For Web Design Generator)

Use these structured flows as screen, component, and state specifications when generating UI designs:

## 1. Authentication & User Profile
* **Login / Register Screen:**
  1. User selects language in the top header (`EN` | `RU` | `KZ`).
  2. Enters `Email` and `Password` (plus `Full Name` on Register tab) and clicks **"Sign In"** / **"Create Account"**.
* **Profile Screen:**
  1. User views profile header card: avatar, full name, `Active` membership badge, current Level, XP bar, and `Streak` counter.
  2. Clicks **"Edit Profile"**, updates name, fitness level, goal, or preferred language, and clicks **"Save Changes"**.
  3. Clicks **"Logout"** to terminate the session.

## 2. Schedule & 1-Hour QR Check-in
* **Schedule Screen:**
  1. User selects a date from a horizontal day picker and filters by workout type or search query.
  2. Views slot cards showing time range (`18:00 - 19:00`), hall/class title, and available spots (`12/15 spots left`).
  3. Clicks **"Book Slot"** on an open card $\rightarrow$ card updates to `Booked` state.
* **My Bookings & QR Check-in Modal:**
  1. **If $> 1$ hour before start:** Card displays `Booked` badge, **"Cancel Booking"** button, and a disabled button: *"QR Available 1h Before Start"*.
  2. **If $\le 1$ hour before start:** **"Confirm via QR"** button becomes active and highlighted.
  3. User clicks **"Confirm via QR"** $\rightarrow$ modal opens displaying unique QR code + demo confirm button $\rightarrow$ status switches to green `Confirmed` badge and a toast notification shows earned XP.

## 3. Workout Plan Builder & Active Workout Mode
* **Workout Plan Builder:**
  1. User clicks **"+ Create Plan"** and enters a plan title (e.g., *"Push Day — Chest & Shoulders"*).
  2. Selects exercises from the exercise picker, sets target `Sets`, `Reps`, and `Weight (kg)`, reorders items, and clicks **"Save Plan"**.
* **Active Workout Mode (`In Progress`):**
  1. User selects a saved plan (or starts an empty workout) and clicks **"Start Workout"**.
  2. Top sticky bar starts a live stopwatch (`00:24:15`).
  3. User reorders exercises on the fly (up/down arrows), adjusts actual `Weight`, `Reps`, and `Sets`, and checks off completed sets.
  4. Clicks prominent **"Finish Workout"** button $\rightarrow$ confirms completion modal.
* **Completed Workout Summary (`Frozen State`):**
  1. Timer is stopped; all exercise rows (order, weight, reps, sets) display a lock icon and are strictly read-only.
  2. Below the locked list, an active **"Workout Comment"** textarea and **"Save Comment"** button allow the user to type and save post-workout notes (e.g., *"Felt strong on bench press, increase weight next week"*).

## 4. Progress Analytics Dashboard
* **Analytics Screen:**
  1. User opens the **"Analytics"** tab and selects a timeframe filter (`7 Days` / `30 Days` / `All Time`).
  2. **Muscle Distribution (Pie Chart):** Displays percentage breakdown across muscle groups (`Chest`, `Back`, `Legs`, `Shoulders`, `Arms`) with color legend.
  3. **Performance Progress (Line Chart):** Displays chronological progression with metric toggle tabs (`Weight (kg)` | `Reps` | `Sets`) and an exercise dropdown filter.

## 5. AI Fitness Assistant
* **AI Coach Panel / Screen:**
  1. User opens the **"AI Assistant"** tab or slide-over drawer.
  2. Sees quick prompt chips: *"Build a 3-day split"*, *"Analyze my weight progress"*, *"Suggest back exercise alternatives"*.
  3. Clicks a chip or types a custom message into the input box and clicks **"Send"**.
  4. Loading indicator appears, followed by a structured AI response card with a **"Copy / Apply to Plan"** action button.

## 6. Gamification
* **Dashboard & Profile Widgets:**
  1. User views current XP progress bar (`Level 4 — 340 / 500 XP`), active attendance streak (`🔥 4-Day Streak`), and a badge showcase (unlocked colored badges vs. locked grayscale badges with unlock tooltips).
  2. Upon timely QR check-in or workout completion, a toast notification pops up: *"+50 XP Earned! Streak extended to 5 days"*.

## 7. Global Search, Multilanguage & Admin Panel
* **Global Search:** Top navigation search bar displaying grouped instant results across 3 entities: `Schedule Slots`, `Exercises & Muscle Groups`, and `Workout Plans`.
* **Multilanguage Switcher:** Compact `EN | RU | KZ` toggle in the top navbar that translates all labels, statuses, charts, and buttons seamlessly.
* **Admin Panel (Visible only to `Admin` role):**
  1. Sidebar/tabs for managing: `Schedule Slots`, `Exercises & Muscles`, `Users & Memberships`, `QR Bookings`, and `Gamification Rules`.
  2. Each section features a searchable data table, a **"+ Add New"** button (opening a creation modal), and row-level **"Edit"** / **"Delete"** actions.