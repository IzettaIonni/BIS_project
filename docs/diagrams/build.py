"""Builds the report diagrams (SWOT, use case, ER) as SVG next to this file.

Run: python3 docs/diagrams/build.py  — then render.sh turns them into PNG.
The ER diagram follows src/main/resources/db/migration/V1__schema.sql.
"""
from pathlib import Path
from xml.sax.saxutils import escape

OUT = Path(__file__).parent
FONT = "Helvetica, Arial, sans-serif"
INK = "#1f2430"
MUTED = "#5b6475"


def svg(w, h, body):
    return (f'<svg xmlns="http://www.w3.org/2000/svg" width="{w}" height="{h}" viewBox="0 0 {w} {h}" '
            f'font-family="{FONT}">\n<rect width="{w}" height="{h}" fill="#ffffff"/>\n{body}\n</svg>\n')


def text(x, y, s, size=18, weight="normal", fill=INK, anchor="start", style=""):
    return (f'<text x="{x}" y="{y}" font-size="{size}" font-weight="{weight}" fill="{fill}" '
            f'text-anchor="{anchor}" {style}>{escape(s)}</text>')


# ---------------------------------------------------------------- SWOT
def swot():
    W, H = 1600, 1240
    quads = [
        ("STRENGTHS", "Internal · helpful", "#1f9d55", "#eaf7ef", 40, 110, [
            "One system for schedule, bookings, memberships",
            "  and gym entry",
            "Single-use QR entry code (5 min) - a screenshot",
            "  cannot be reused",
            "AI coach answers from the member's own data,",
            "  with a rule-based fallback",
            "Three interface languages: English, Russian, Kazakh",
            "224 automated tests, CI/CD auto-deploy to a server",
        ]),
        ("WEAKNESSES", "Internal · harmful", "#d64545", "#fdeeee", 820, 110, [
            "No real payments: memberships are activated",
            "  in demo mode",
            "Workouts, XP and badges live only in the browser",
            "One VPS, plain HTTP, no monitoring or backups",
            "AI runs on a free tier through a proxy",
            "  (Gemini is blocked in the server's region)",
            "Reception pastes the code: no camera QR scanning",
        ]),
        ("OPPORTUNITIES", "External · helpful", "#2563eb", "#ecf2fe", 40, 560, [
            "Local online payments (e.g. Kaspi Pay)",
            "Mobile app: camera scanning, push reminders",
            "Real wearables: Apple Health, Google Fit",
            "SaaS for gym chains with several branches",
            "Owner analytics: attendance and peak-hour",
            "  forecasts to plan trainers and halls",
        ]),
        ("THREATS", "External · harmful", "#7c3aed", "#f3eefe", 820, 560, [
            "Strong competitors: fitness aggregators and",
            "  ready-made gym CRMs",
            "Personal and health data laws (Kazakhstan's",
            "  Law on Personal Data and its Protection)",
            "AI provider risk: price changes, regional blocks",
            "Staff resistance to change from paper or Excel",
            "Attacks on a public service with weak setup",
        ]),
    ]
    b = [text(W / 2, 62, "SWOT Analysis - MusclesPro gym booking system", 34, "bold", anchor="middle")]
    qw, qh = 740, 420
    for title, sub, color, bg, x, y, lines in quads:
        b.append(f'<rect x="{x}" y="{y}" width="{qw}" height="{qh}" rx="14" fill="{bg}" stroke="{color}" stroke-width="2"/>')
        b.append(f'<path d="M{x} {y + 14} a14 14 0 0 1 14 -14 h{qw - 28} a14 14 0 0 1 14 14 v50 h-{qw} z" fill="{color}"/>')
        b.append(text(x + 24, y + 44, title, 26, "bold", "#ffffff"))
        b.append(text(x + qw - 24, y + 42, sub, 17, "normal", "#ffffff", "end"))
        ty = y + 104
        for line in lines:
            if line.startswith("  "):
                b.append(text(x + 50, ty, line.strip(), 20))
            else:
                b.append(f'<circle cx="{x + 34}" cy="{ty - 7}" r="5" fill="{color}"/>')
                b.append(text(x + 50, ty, line, 20))
            ty += 38
    # decision
    dx, dy, dw, dh = 40, 1010, 1520, 200
    b.append(f'<rect x="{dx}" y="{dy}" width="{dw}" height="{dh}" rx="14" fill="#1f2430"/>')
    b.append(text(dx + 28, dy + 48, "DECISION:  GO - launch a pilot in one gym", 28, "bold", "#ffb08a"))
    for i, line in enumerate([
        "Strengths cover the full member journey and the core is tested, so the product is ready for real users.",
        "Before the pilot fix the critical weaknesses: real payments, HTTPS, server-side workout data, backups.",
        "Answer the threats with personal-data compliance and an AI layer that can switch provider or fall back.",
        "Then use the opportunities: a mobile app with camera scanning, and scale to gym chains as a SaaS.",
    ]):
        b.append(text(dx + 28, dy + 90 + i * 30, line, 19, fill="#e8ebf2"))
    return svg(W, H, "\n".join(b))


# ---------------------------------------------------------------- Use case
def actor(x, y, label, sub=None):
    p = [f'<g stroke="{INK}" stroke-width="3" fill="none">',
         f'<circle cx="{x}" cy="{y - 58}" r="18" fill="#fff"/>',
         f'<line x1="{x}" y1="{y - 40}" x2="{x}" y2="{y + 4}"/>',
         f'<line x1="{x - 30}" y1="{y - 24}" x2="{x + 30}" y2="{y - 24}"/>',
         f'<line x1="{x}" y1="{y + 4}" x2="{x - 24}" y2="{y + 44}"/>',
         f'<line x1="{x}" y1="{y + 4}" x2="{x + 24}" y2="{y + 44}"/>', '</g>',
         text(x, y + 72, label, 20, "bold", anchor="middle")]
    if sub:
        p.append(text(x, y + 96, sub, 15, fill=MUTED, anchor="middle"))
    return "\n".join(p)


def system_actor(x, y, label):
    return "\n".join([
        f'<rect x="{x - 95}" y="{y - 40}" width="190" height="80" rx="8" fill="#f6f7fb" stroke="{INK}" stroke-width="2"/>',
        text(x, y - 10, "«system»", 15, fill=MUTED, anchor="middle"),
        text(x, y + 18, label, 19, "bold", anchor="middle"),
    ])


def ellipse(cx, cy, label, fill="#fff4ee", stroke="#e8611f"):
    return (f'<ellipse cx="{cx}" cy="{cy}" rx="150" ry="32" fill="{fill}" stroke="{stroke}" stroke-width="2"/>'
            + text(cx, cy + 6, label, 18, anchor="middle"))


def use_case():
    W, H = 1700, 1180
    b = [text(W / 2, 46, "Use-Case Diagram - MusclesPro gym booking system", 32, "bold", anchor="middle"),
         '<defs>'
         '<marker id="open" viewBox="0 0 12 12" refX="11" refY="6" markerWidth="12" markerHeight="12" orient="auto">'
         f'<path d="M1 1 L11 6 L1 11" fill="none" stroke="{MUTED}" stroke-width="1.6"/></marker>'
         '<marker id="gen" viewBox="0 0 20 20" refX="19" refY="10" markerWidth="20" markerHeight="20" orient="auto">'
         f'<path d="M1 1 L19 10 L1 19 z" fill="#fff" stroke="{INK}" stroke-width="2"/></marker>'
         '</defs>']
    # system boundary
    b.append(f'<rect x="330" y="80" width="1010" height="1060" rx="18" fill="#fbfbfd" stroke="{INK}" stroke-width="2.5"/>')
    b.append(text(835, 118, "MusclesPro Gym System", 24, "bold", anchor="middle"))

    client_cases = ["Register / log in", "View class schedule", "Book a class", "Cancel a booking",
                    "Buy a membership", "Get entry QR code", "Track workouts & stats", "Ask the AI coach",
                    "Connect fitness device"]
    cy0, step = 190, 105
    client_pos = [(600, cy0 + i * step) for i in range(len(client_cases))]
    staff_cases = [("Scan entry QR code", 1080, 250), ("View class participants", 1080, 350)]
    admin_cases = [("Create / cancel class", 1080, 610), ("Change class trainer", 1080, 700),
                   ("Edit exercise catalog", 1080, 790), ("Manage user roles", 1080, 880)]
    include_cases = [("Validate QR token", 1080, 160), ("Check active membership", 1080, 470)]

    lines = []
    ax, ay = 160, 560  # client actor
    for _, (cx, cy) in zip(client_cases, client_pos):
        lines.append(f'<line x1="{ax + 34}" y1="{ay - 20}" x2="{cx - 150}" y2="{cy}" stroke="{INK}" stroke-width="1.6"/>')
    sx, sy = 1520, 300
    for _, cx, cy in staff_cases:
        lines.append(f'<line x1="{sx - 34}" y1="{sy - 20}" x2="{cx + 150}" y2="{cy}" stroke="{INK}" stroke-width="1.6"/>')
    dx, dy = 1520, 740
    for _, cx, cy in admin_cases:
        lines.append(f'<line x1="{dx - 34}" y1="{dy - 20}" x2="{cx + 150}" y2="{cy}" stroke="{INK}" stroke-width="1.6"/>')
    # generalization: Administrator is a kind of Reception staff (can also scan and view participants)
    lines.append(f'<line x1="{dx}" y1="{dy - 80}" x2="{sx}" y2="{sy + 122}" stroke="{INK}" stroke-width="2" marker-end="url(#gen)"/>')
    lines.append(text(sx + 14, (sy + dy) / 2 + 30, "generalization", 15, fill=MUTED))
    # external systems
    gx, gy = 1520, 960
    vx, vy = 1520, 1070
    ask = client_pos[7]
    dev = client_pos[8]
    lines.append(f'<line x1="{gx - 95}" y1="{gy}" x2="{ask[0] + 150}" y2="{ask[1]}" stroke="{INK}" stroke-width="1.6"/>')
    lines.append(f'<line x1="{vx - 95}" y1="{vy}" x2="{dev[0] + 150}" y2="{dev[1]}" stroke="{INK}" stroke-width="1.6"/>')
    # include relations (dashed, arrow to the included case)
    book = client_pos[2]
    lines.append(f'<line x1="{book[0] + 150}" y1="{book[1]}" x2="{930}" y2="{470}" stroke="{MUTED}" stroke-width="1.6" '
                 f'stroke-dasharray="7 6" marker-end="url(#open)"/>')
    lines.append(text(812, 418, "«include»", 15, fill=MUTED, anchor="middle"))
    lines.append(f'<line x1="1080" y1="218" x2="1080" y2="194" stroke="{MUTED}" stroke-width="1.6" '
                 f'stroke-dasharray="5 4" marker-end="url(#open)"/>')
    lines.append(text(1092, 212, "«include»", 14, fill=MUTED))

    b += lines
    for label, (cx, cy) in zip(client_cases, client_pos):
        b.append(ellipse(cx, cy, label))
    for label, cx, cy in staff_cases + admin_cases:
        b.append(ellipse(cx, cy, label))
    for label, cx, cy in include_cases:
        b.append(ellipse(cx, cy, label, fill="#f1f3f8", stroke=MUTED))
    b.append(actor(ax, ay, "Client", "(gym member)"))
    b.append(actor(sx, sy, "Reception staff"))
    b.append(actor(dx, dy, "Administrator"))
    b.append(system_actor(gx, gy, "Gemini AI"))
    b.append(system_actor(vx, vy, "Fitness device"))
    return svg(W, H, "\n".join(b))


# ---------------------------------------------------------------- ER
ROW, HEAD = 26, 38


def entity(x, y, w, name, cols):
    h = HEAD + len(cols) * ROW + 10
    p = [f'<rect x="{x}" y="{y}" width="{w}" height="{h}" rx="8" fill="#ffffff" stroke="{INK}" stroke-width="2"/>',
         f'<path d="M{x} {y + 8} a8 8 0 0 1 8 -8 h{w - 16} a8 8 0 0 1 8 8 v{HEAD - 8} h-{w} z" fill="#e8611f"/>',
         text(x + w / 2, y + 26, name, 19, "bold", "#ffffff", "middle")]
    ry = y + HEAD + 20
    for key, col, typ in cols:
        if key:
            color = "#b45309" if key == "PK" else "#2563eb"
            p.append(f'<rect x="{x + 8}" y="{ry - 15}" width="32" height="20" rx="4" fill="{color}"/>')
            p.append(text(x + 24, ry, key, 13, "bold", "#ffffff", "middle"))
        weight = "bold" if key == "PK" else "normal"
        p.append(text(x + 48, ry, col, 16, weight))
        p.append(text(x + w - 10, ry, typ, 14, fill=MUTED if key != "FK" else "#2563eb", anchor="end"))
        ry += ROW
    return "\n".join(p), h


def er():
    W, H = 1820, 1250
    b = [text(W / 2, 40, "ER Diagram - MusclesPro database (PostgreSQL)", 32, "bold", anchor="middle"),
         '<defs>'
         # tip of every marker sits on the entity border; orient auto-start-reverse flips it for the line start
         '<marker id="one" viewBox="0 0 30 30" refX="30" refY="15" markerWidth="30" markerHeight="30" '
         'markerUnits="userSpaceOnUse" orient="auto-start-reverse">'
         f'<path d="M30 15 H0 M18 5 V25 M24 5 V25" stroke="{INK}" stroke-width="2" fill="none"/></marker>'
         '<marker id="zeroOne" viewBox="0 0 30 30" refX="30" refY="15" markerWidth="30" markerHeight="30" '
         'markerUnits="userSpaceOnUse" orient="auto-start-reverse">'
         f'<path d="M30 15 H16 M23 5 V25" stroke="{INK}" stroke-width="2" fill="none"/>'
         f'<circle cx="10" cy="15" r="5" fill="#fff" stroke="{INK}" stroke-width="2"/></marker>'
         '<marker id="many" viewBox="0 0 30 30" refX="30" refY="15" markerWidth="30" markerHeight="30" '
         'markerUnits="userSpaceOnUse" orient="auto-start-reverse">'
         f'<path d="M0 15 H30 M16 15 L30 4 M16 15 L30 26" stroke="{INK}" stroke-width="2" fill="none"/>'
         f'<circle cx="9" cy="15" r="5" fill="#fff" stroke="{INK}" stroke-width="2"/></marker>'
         '</defs>']
    c0, c1, c2, c3 = 40, 500, 960, 1420
    ents = [
        (c0, 70, 340, "membership_plans", [("PK", "id", "bigint"), ("", "name", "varchar"),
                                           ("", "duration_days", "int"), ("", "visit_limit", "int, null"),
                                           ("", "price", "int")]),
        (c2, 70, 340, "trainers", [("PK", "id", "bigint"), ("FK", "user_id", "→ users"),
                                   ("", "bio", "text"), ("", "photo_url", "varchar")]),
        (c0, 380, 340, "memberships", [("PK", "id", "bigint"), ("FK", "client_id", "→ users"),
                                       ("FK", "plan_id", "→ membership_plans"), ("", "start_date", "date"),
                                       ("", "end_date", "date"), ("", "visits_left", "int, null"),
                                       ("", "status", "varchar")]),
        (c1, 380, 380, "users", [("PK", "id", "bigint"), ("UK", "email", "varchar"),
                                 ("", "password_hash", "varchar"), ("", "full_name", "varchar"),
                                 ("", "phone", "varchar"), ("", "role", "CLIENT/STAFF/ADMIN/TRAINER"),
                                 ("", "created_at", "timestamptz")]),
        (c2, 380, 340, "bookings", [("PK", "id", "bigint"), ("FK", "client_id", "→ users"),
                                    ("FK", "class_id", "→ gym_classes"), ("", "status", "varchar"),
                                    ("", "booked_at", "timestamptz"), ("", "checked_in_at", "timestamptz"),
                                    ("", "idempotency_key", "uuid")]),
        (c3, 380, 360, "gym_classes", [("PK", "id", "bigint"), ("FK", "trainer_id", "→ trainers"),
                                       ("", "name", "varchar"), ("", "type", "varchar"),
                                       ("", "start_time", "timestamptz"), ("", "end_time", "timestamptz"),
                                       ("", "room", "varchar"), ("", "capacity", "int"),
                                       ("", "status", "varchar")]),
        (c0, 820, 340, "assistant_messages", [("PK", "id", "bigint"), ("FK", "user_id", "→ users"),
                                              ("", "role", "USER/ASSISTANT"), ("", "text", "text"),
                                              ("", "source", "LLM/FALLBACK"), ("", "created_at", "timestamptz")]),
        (c1, 820, 380, "devices", [("PK", "id", "bigint"), ("FK", "user_id", "→ users"),
                                   ("", "provider", "varchar"), ("", "name", "varchar"),
                                   ("", "status", "varchar"), ("", "last_sync_at", "timestamptz")]),
        (c2, 820, 340, "metrics", [("PK", "id", "bigint"), ("FK", "user_id", "→ users"),
                                   ("FK", "device_id", "→ devices"), ("", "type", "varchar"),
                                   ("", "value", "double"), ("", "unit", "varchar"),
                                   ("", "recorded_at", "timestamptz")]),
        (c3, 820, 360, "visits", [("PK", "id", "bigint"), ("FK", "user_id", "→ users"),
                                  ("FK", "booking_id", "→ bookings, null"), ("", "gate", "varchar"),
                                  ("", "checked_in_at", "timestamptz")]),
    ]
    boxes = []
    for x, y, w, name, cols in ents:
        s, _ = entity(x, y, w, name, cols)
        boxes.append(s)

    def rel(d, start="one", end="many", label=None, lx=0, ly=0):
        out = f'<path d="{d}" fill="none" stroke="{INK}" stroke-width="2" marker-start="url(#{start})" marker-end="url(#{end})"/>'
        if label:
            out += text(lx, ly, label, 14, fill=MUTED, style='font-style="italic"')
        return out

    lines = [
        rel("M210 248 V380", label="has", lx=220, ly=318),                                  # plans -> memberships
        rel("M500 470 H380", label="buys", lx=420, ly=460),                                 # users -> memberships
        rel("M690 380 V160 H960", end="zeroOne", label="is a", lx=760, ly=150),             # users -> trainers
        rel("M1300 160 H1600 V380", label="leads", lx=1440, ly=150),                        # trainers -> classes
        rel("M880 470 H960", label="makes", lx=896, ly=460),                                # users -> bookings
        rel("M1420 470 H1300", label="has", lx=1346, ly=460),                               # classes -> bookings
        rel("M500 560 H450 V920 H380", label="writes", lx=388, ly=910),                     # users -> messages
        rel("M690 610 V820", label="owns", lx=700, ly=720),                                 # users -> devices
        rel("M880 920 H960", label="sends", lx=894, ly=910),                                # devices -> metrics
        rel("M880 580 H920 V860 H960", label="has", lx=926, ly=700),                        # users -> metrics
        rel("M1130 610 V760 H1580 V820", start="zeroOne", label="used for", lx=1290, ly=750),  # bookings -> visits
        rel("M500 600 H470 V1200 H1640 V998", label="enters gym", lx=1000, ly=1190),        # users -> visits
    ]
    legend_y = 1150
    legend = [
        text(40, legend_y - 6, "Notation (crow's foot):", 15, "bold"),
        f'<path d="M40 {legend_y + 18} H110" stroke="{INK}" stroke-width="2" marker-end="url(#one)"/>',
        text(120, legend_y + 24, "exactly one", 15, fill=MUTED),
        f'<path d="M240 {legend_y + 18} H310" stroke="{INK}" stroke-width="2" marker-end="url(#zeroOne)"/>',
        text(320, legend_y + 24, "zero or one", 15, fill=MUTED),
    ]
    legend2 = [
        f'<path d="M40 {legend_y + 52} H110" stroke="{INK}" stroke-width="2" marker-end="url(#many)"/>',
        text(120, legend_y + 58, "zero or many", 15, fill=MUTED),
        f'<rect x="240" y="{legend_y + 40}" width="32" height="20" rx="4" fill="#b45309"/>',
        text(256, legend_y + 55, "PK", 13, "bold", "#ffffff", "middle"),
        f'<rect x="280" y="{legend_y + 40}" width="32" height="20" rx="4" fill="#2563eb"/>',
        text(296, legend_y + 55, "FK", 13, "bold", "#ffffff", "middle"),
        text(320, legend_y + 56, "keys", 15, fill=MUTED),
    ]
    return svg(W, H, "\n".join(b + lines + boxes + legend + legend2))


if __name__ == "__main__":
    for name, fn in [("swot", swot), ("use-case", use_case), ("er-diagram", er)]:
        (OUT / f"{name}.svg").write_text(fn(), encoding="utf-8")
        print("wrote", name)
