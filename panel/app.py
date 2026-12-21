#!/usr/bin/env python3
"""Vahid VPN Bridge — private admin panel + API. Python stdlib + SQLite only."""
import base64, hashlib, hmac, html, json, os, re, secrets, sqlite3, sys, threading, time
from datetime import datetime, timezone, timedelta
from http.server import BaseHTTPRequestHandler, ThreadingHTTPServer
from http.cookies import SimpleCookie
from urllib.parse import urlparse, parse_qs, quote

HOST = os.environ.get("PANEL_HOST", "127.0.0.1")
PORT = int(os.environ.get("PANEL_PORT", "8791"))
BASE_DIR = os.path.dirname(os.path.abspath(__file__))
DB_PATH = os.environ.get("PANEL_DB", os.path.join(BASE_DIR, "panel.db"))
COOKIE_SECURE = os.environ.get("PANEL_COOKIE_SECURE", "1") != "0"
DEFAULT_CHANNEL = "https://t.me/fcsignal_crypto"
BRIDGE_CHANNEL = "https://t.me/Bridge_solution"
USERNAME_RE = re.compile(r"^[A-Za-z0-9_.\-]{3,32}$")
PBKDF2_ITER = 210_000

def now_iso():
    return datetime.now(timezone.utc).strftime("%Y-%m-%dT%H:%M:%SZ")

def hash_password(pw):
    salt = secrets.token_bytes(16)
    dk = hashlib.pbkdf2_hmac("sha256", pw.encode(), salt, PBKDF2_ITER)
    return "pbkdf2_sha256${}${}${}".format(
        PBKDF2_ITER,
        base64.b64encode(salt).decode(),
        base64.b64encode(dk).decode())

def verify_password(pw, stored):
    try:
        algo, iters, salt_b64, hash_b64 = stored.split("$")
        if algo != "pbkdf2_sha256":
            return False
        dk = hashlib.pbkdf2_hmac("sha256", pw.encode(),
                                 base64.b64decode(salt_b64), int(iters))
        return hmac.compare_digest(dk, base64.b64decode(hash_b64))
    except Exception:
        return False

def token_hash(tok):
    return hashlib.sha256(tok.encode()).hexdigest()

def db():
    conn = sqlite3.connect(DB_PATH, timeout=10)
    conn.row_factory = sqlite3.Row
    conn.execute("PRAGMA foreign_keys=ON")
    conn.execute("PRAGMA busy_timeout=5000")
    return conn

def init_db():
    conn = db()
    try:
        conn.executescript("""
        CREATE TABLE IF NOT EXISTS users(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          username TEXT NOT NULL UNIQUE COLLATE NOCASE,
          password_hash TEXT NOT NULL,
          subscription_url TEXT,
          enabled INTEGER NOT NULL DEFAULT 1,
          is_admin INTEGER NOT NULL DEFAULT 0,
          created_at TEXT NOT NULL,
          updated_at TEXT NOT NULL,
          last_login_at TEXT
        );
        CREATE TABLE IF NOT EXISTS sessions(
          id INTEGER PRIMARY KEY AUTOINCREMENT,
          user_id INTEGER NOT NULL REFERENCES users(id) ON DELETE CASCADE,
          token_hash TEXT NOT NULL UNIQUE,
          kind TEXT NOT NULL,
          csrf_token TEXT,
          created_at TEXT NOT NULL,
          expires_at TEXT NOT NULL
        );
        CREATE TABLE IF NOT EXISTS settings(key TEXT PRIMARY KEY, value TEXT);
        CREATE TABLE IF NOT EXISTS announcement(
          id INTEGER PRIMARY KEY CHECK(id=1),
          title TEXT NOT NULL DEFAULT '',
          body TEXT NOT NULL DEFAULT '',
          updated_at TEXT,
          active INTEGER NOT NULL DEFAULT 0
        );
        INSERT OR IGNORE INTO settings(key,value) VALUES('channel_url', '%s');
        INSERT OR IGNORE INTO announcement(id) VALUES(1);
        """ % DEFAULT_CHANNEL)
        cols = {r[1] for r in conn.execute("PRAGMA table_info(announcement)")}
        for name, ddl in [
            ("version", "INTEGER NOT NULL DEFAULT 1"),
            ("image_url", "TEXT NOT NULL DEFAULT ''"),
            ("primary_text", "TEXT NOT NULL DEFAULT ''"),
            ("primary_url", "TEXT NOT NULL DEFAULT ''"),
            ("secondary_text", "TEXT NOT NULL DEFAULT ''"),
            ("secondary_url", "TEXT NOT NULL DEFAULT ''"),
            ("frequency", "TEXT NOT NULL DEFAULT 'once'"),
            ("target_platforms", "TEXT NOT NULL DEFAULT ''"),
            ("min_version", "TEXT NOT NULL DEFAULT ''"),
            ("max_version", "TEXT NOT NULL DEFAULT ''"),
            ("starts_at", "TEXT NOT NULL DEFAULT ''"),
            ("ends_at", "TEXT NOT NULL DEFAULT ''"),
            ("configured", "INTEGER NOT NULL DEFAULT 0"),
        ]:
            if name not in cols:
                conn.execute("ALTER TABLE announcement ADD COLUMN %s %s" % (name, ddl))
        ann = conn.execute("SELECT * FROM announcement WHERE id=1").fetchone()
        if ann and not ann["configured"] and not ann["title"] and not ann["body"]:
            conn.execute(
                "UPDATE announcement SET title=?,body=?,active=1,configured=1,version=1,"
                "primary_text=?,primary_url=?,secondary_text=?,secondary_url=?,frequency='once',"
                "updated_at=? WHERE id=1",
                ("به Vahid VPN Bridge خوش آمدی",
                 "برای دریافت نسخه‌های جدید و اطلاعیه‌ها، کانال Bridge و کانال وحید غیبی را دنبال کن.",
                 "کانال Bridge", BRIDGE_CHANNEL,
                 "کانال وحید غیبی", DEFAULT_CHANNEL, now_iso()))
        conn.commit()
    finally:
        conn.close()

def init_admin():
    username = os.environ.get("PANEL_ADMIN_USERNAME", "admin")
    password = os.environ.get("PANEL_ADMIN_PASSWORD", "")
    if not password and not sys.stdin.isatty():
        password = sys.stdin.readline().rstrip("\n")
    if not password:
        print("PANEL_ADMIN_PASSWORD not set", file=sys.stderr); return 1
    if not USERNAME_RE.match(username) or len(password) < 12:
        print("invalid admin credentials", file=sys.stderr); return 1
    init_db()
    conn = db()
    try:
        row = conn.execute("SELECT id FROM users WHERE username=? COLLATE NOCASE",
                           (username,)).fetchone()
        if row:
            print("admin already exists, not overwriting")
            return 0
        t = now_iso()
        conn.execute(
            "INSERT INTO users(username,password_hash,enabled,is_admin,created_at,updated_at)"
            " VALUES(?,?,1,1,?,?)", (username, hash_password(password), t, t))
        conn.commit()
        print("admin created")
        return 0
    finally:
        conn.close()

# ---- rate limiting (in-memory, per IP) ----
_rl_lock = threading.Lock()
_rl = {}
def rate_limited(ip, bucket, limit=20, window=300):
    key = (ip, bucket); now = time.time()
    with _rl_lock:
        hits = [t for t in _rl.get(key, []) if now - t < window]
        if len(hits) >= limit:
            _rl[key] = hits; return True
        hits.append(now); _rl[key] = hits; return False

def valid_url(u):
    if not u: return True
    if len(u) > 2048: return False
    p = urlparse(u)
    return p.scheme in ("http", "https") and bool(p.netloc)

def valid_public_url(u):
    if not u: return True
    if len(u) > 2048: return False
    p = urlparse(u)
    return (p.scheme == "https" and bool(p.netloc)) or (p.scheme == "tg" and bool(p.netloc or p.path))

def announcement_payload(conn):
    ann = conn.execute("SELECT * FROM announcement WHERE id=1").fetchone()
    if not ann:
        return None
    platforms = [x.strip() for x in (ann["target_platforms"] or "").split(",") if x.strip()]
    return {
        "id": 1, "version": ann["version"] or 1, "enabled": bool(ann["active"]),
        "title": ann["title"], "body": ann["body"], "image_url": ann["image_url"] or None,
        "primary_text": ann["primary_text"] or None, "primary_url": ann["primary_url"] or None,
        "secondary_text": ann["secondary_text"] or None,
        "secondary_url": ann["secondary_url"] or None,
        "frequency": ann["frequency"] or "once", "target_platforms": platforms,
        "min_version": ann["min_version"] or None, "max_version": ann["max_version"] or None,
        "starts_at": ann["starts_at"] or None, "ends_at": ann["ends_at"] or None,
        "updated_at": ann["updated_at"],
    }

def get_setting(conn, key, default=""):
    r = conn.execute("SELECT value FROM settings WHERE key=?", (key,)).fetchone()
    return r["value"] if r and r["value"] is not None else default


def has_admin(conn):
    return conn.execute("SELECT 1 FROM users WHERE is_admin=1").fetchone() is not None

INSTALL_TOKEN_PATH = os.environ.get(
    "PANEL_INSTALL_TOKEN_FILE",
    os.path.join(os.path.dirname(os.path.abspath(DB_PATH)), "install-token.txt"))

def install_token():
    """One-time first-run code, kept only in a 0600 file beside the DB.

    The wizard lets the owner choose the admin username/password himself; the
    code only proves he is the one who owns the server, so a stranger cannot
    claim the admin account first on a public panel address.
    """
    env = os.environ.get("PANEL_INSTALL_TOKEN", "").strip()
    if env:
        return env
    try:
        with open(INSTALL_TOKEN_PATH) as f:
            tok = f.read().strip()
        if tok:
            return tok
    except OSError:
        pass
    tok = secrets.token_urlsafe(18)
    fd = os.open(INSTALL_TOKEN_PATH, os.O_WRONLY | os.O_CREAT | os.O_TRUNC, 0o600)
    with os.fdopen(fd, "w") as f:
        f.write(tok + "\n")
    return tok

def clear_install_token():
    try:
        os.unlink(INSTALL_TOKEN_PATH)
    except OSError:
        pass

def create_session(conn, user_id, kind, days):
    tok = secrets.token_urlsafe(32)
    csrf = secrets.token_urlsafe(24) if kind == "admin" else None
    exp = (datetime.now(timezone.utc) + timedelta(days=days)).strftime("%Y-%m-%dT%H:%M:%SZ")
    conn.execute("INSERT INTO sessions(user_id,token_hash,kind,csrf_token,created_at,expires_at)"
                 " VALUES(?,?,?,?,?,?)",
                 (user_id, token_hash(tok), kind, csrf, now_iso(), exp))
    return tok, csrf

def user_by_token(conn, tok, kind):
    if not tok: return None
    r = conn.execute(
        "SELECT u.*, s.id AS session_id, s.csrf_token AS csrf_token FROM sessions s"
        " JOIN users u ON u.id=s.user_id"
        " WHERE s.token_hash=? AND s.kind=? AND s.expires_at>?",
        (token_hash(tok), kind, now_iso())).fetchone()
    return r

# ================= UI =================
CSS = """
*{box-sizing:border-box}body{margin:0;font-family:Tahoma,'Segoe UI',system-ui,sans-serif;
background:linear-gradient(160deg,#0b1020,#131a33 55%,#1a1030);color:#eef1ff;min-height:100vh}
a{color:#8ab4ff}.wrap{max-width:1180px;margin:0 auto;padding:22px 16px 60px}
header.top{display:flex;justify-content:space-between;align-items:center;gap:12px;flex-wrap:wrap;margin-bottom:18px}
h1{font-size:22px;margin:0}h2{font-size:17px;margin:0 0 12px}h3{font-size:15px;margin:0 0 10px}
.sub{color:#aab4d6;font-size:13px;margin-top:4px}
.card{background:rgba(255,255,255,.06);border:1px solid rgba(255,255,255,.13);
border-radius:16px;padding:18px;margin-bottom:18px;backdrop-filter:blur(8px)}
.stats{display:grid;grid-template-columns:repeat(auto-fit,minmax(150px,1fr));gap:12px;margin-bottom:18px}
.stat{background:rgba(255,255,255,.07);border:1px solid rgba(255,255,255,.13);border-radius:14px;padding:16px;text-align:center}
.stat b{font-size:28px;display:block}.stat span{color:#aab4d6;font-size:13px}
input,textarea,select{width:100%;padding:10px 12px;border-radius:10px;border:1px solid rgba(255,255,255,.22);
background:rgba(0,0,0,.28);color:#fff;font-family:inherit;font-size:14px;margin:4px 0 10px}
input::placeholder,textarea::placeholder{color:#7f8ab3}
label{font-size:13px;color:#c6cdea}
button,.btn{background:#e60012;color:#fff;border:0;border-radius:10px;padding:10px 18px;
font-family:inherit;font-size:14px;cursor:pointer;text-decoration:none;display:inline-block}
button:hover,.btn:hover{filter:brightness(1.15)}
button.ghost,.btn.ghost{background:rgba(255,255,255,.12);border:1px solid rgba(255,255,255,.25)}
button.small{padding:6px 12px;font-size:13px}
.grid2{display:grid;grid-template-columns:1fr 1fr;gap:18px}
@media(max-width:820px){.grid2{grid-template-columns:1fr}}
table{width:100%;border-collapse:collapse;font-size:14px}
th,td{padding:10px 8px;border-bottom:1px solid rgba(255,255,255,.1);text-align:right;vertical-align:top}
th{color:#aab4d6;font-weight:normal}
.badge{display:inline-block;padding:2px 10px;border-radius:99px;font-size:12px}
.on{background:rgba(34,197,94,.2);color:#7ee2a8}.off{background:rgba(230,0,18,.22);color:#ff9aa5}
.adm{background:rgba(138,180,255,.22);color:#a9c6ff}
.mono{direction:ltr;text-align:left;font-family:ui-monospace,monospace;font-size:12px;word-break:break-all}
.flash{border-radius:12px;padding:12px 16px;margin-bottom:16px;font-size:14px}
.flash.ok{background:rgba(34,197,94,.18);border:1px solid rgba(34,197,94,.5)}
.flash.err{background:rgba(230,0,18,.16);border:1px solid rgba(230,0,18,.55)}
.help{color:#aab4d6;font-size:13px;line-height:2}
.toolbar{display:flex;gap:10px;flex-wrap:wrap;align-items:end}
.toolbar>div{flex:1;min-width:160px}
details{margin-top:6px}summary{cursor:pointer;color:#8ab4ff;font-size:13px}
.inline{display:inline}.actions form{display:inline-block;margin:2px}
.loginbox{max-width:420px;margin:8vh auto}
.rowflex{display:flex;gap:10px;flex-wrap:wrap}.rowflex>div{flex:1;min-width:180px}
"""

def page(title, body):
    return ("<!DOCTYPE html><html lang='fa' dir='rtl'><head><meta charset='utf-8'>"
            "<meta name='viewport' content='width=device-width,initial-scale=1'>"
            "<meta name='robots' content='noindex,nofollow'>"
            "<title>" + html.escape(title) + "</title><style>" + CSS + "</style></head>"
            "<body><div class='wrap'>" + body + "</div></body></html>")

FLASH = {
    "created": ("ok", "کاربر ساخته شد ✅"),
    "saved": ("ok", "ذخیره شد ✅"),
    "deleted": ("ok", "کاربر حذف شد."),
    "toggled": ("ok", "وضعیت کاربر تغییر کرد."),
    "published": ("ok", "اطلاعیه منتشر شد ✅ در اپ کاربران نمایش داده می‌شود."),
    "cleared": ("ok", "اطلاعیه پاک شد."),
    "pwreset": ("ok", "رمز عبور کاربر عوض شد و نشست‌های قبلی او بسته شد."),
    "adminpw": ("ok", "رمز مدیر عوض شد ✅"),
    "dup": ("err", "این نام کاربری قبلاً ثبت شده است."),
    "invalid": ("err", "ورودی نامعتبر است. نام کاربری ۳ تا ۳۲ نویسه (حروف انگلیسی، عدد، _ . -) و رمز حداقل ۶ نویسه."),
    "badurl": ("err", "لینک نامعتبر است؛ باید با http:// یا https:// شروع شود."),
    "notfound": ("err", "کاربر پیدا نشد."),
    "csrf": ("err", "نشست منقضی شده؛ صفحه را تازه کنید و دوباره تلاش کنید."),
    "badlogin": ("err", "نام کاربری یا رمز عبور اشتباه است."),
    "ratelimit": ("err", "تلاش‌های زیادی انجام شده؛ چند دقیقه صبر کنید."),
    "installed": ("ok", "نصب کامل شد ✅ حساب مدیر با نام کاربری و رمز انتخابی خودتان ساخته شد."),
    "installcode": ("err", "کد نصب یک‌بارمصرف اشتباه است؛ کد داخل فایل روی سرور را وارد کنید."),
    "installpw": ("err", "رمز عبور و تکرار آن یکی نیستند، یا رمز کمتر از ۸ نویسه است."),
}

def flash_html(code):
    if code in FLASH:
        kind, msg = FLASH[code]
        return "<div class='flash %s'>%s</div>" % (kind, html.escape(msg))
    return ""

class Handler(BaseHTTPRequestHandler):
    server_version = "VahidVPNPanel"
    sys_version = ""

    def log_message(self, fmt, *args):
        sys.stderr.write("%s %s\n" % (self.address_string(), fmt % args))

    # ---- helpers ----
    def client_ip(self):
        if self.client_address[0] in ("127.0.0.1", "::1"):
            xff = self.headers.get("X-Forwarded-For", "")
            if xff:
                return xff.split(",")[0].strip()
        return self.client_address[0]

    def send_bytes(self, code, data, ctype, extra=None):
        self.send_response(code)
        self.send_header("Content-Type", ctype)
        self.send_header("Content-Length", str(len(data)))
        self.send_header("X-Content-Type-Options", "nosniff")
        self.send_header("X-Frame-Options", "DENY")
        self.send_header("Referrer-Policy", "no-referrer")
        self.send_header("Cache-Control", "no-store")
        self.send_header("Content-Security-Policy",
            "default-src 'self'; style-src 'self' 'unsafe-inline'; "
            "script-src 'self' 'unsafe-inline'; img-src 'self' data:; "
            "base-uri 'none'; form-action 'self'; frame-ancestors 'none'")
        for k, v in (extra or []):
            self.send_header(k, v)
        self.end_headers()
        if self.command != "HEAD":
            self.wfile.write(data)

    def send_json(self, code, obj, extra=None):
        self.send_bytes(code, json.dumps(obj, ensure_ascii=False).encode(),
                        "application/json; charset=utf-8", extra)

    def send_html(self, code, text, extra=None):
        self.send_bytes(code, text.encode(), "text/html; charset=utf-8", extra)

    def redirect(self, loc, extra=None):
        self.send_bytes(303, b"", "text/html; charset=utf-8",
                        [("Location", loc)] + (extra or []))

    def read_body(self, limit=65536):
        try:
            n = int(self.headers.get("Content-Length") or 0)
        except ValueError:
            return None
        if n < 0 or n > limit:
            return None
        return self.rfile.read(n) if n else b""

    def read_json(self):
        raw = self.read_body()
        if raw is None:
            return None
        try:
            obj = json.loads(raw.decode("utf-8") or "{}")
            return obj if isinstance(obj, dict) else None
        except Exception:
            return None

    def read_form(self):
        raw = self.read_body()
        if raw is None:
            return {}
        qs = parse_qs(raw.decode("utf-8", "replace"))
        return {k: v[0] for k, v in qs.items()}

    def cookies(self):
        c = SimpleCookie()
        try:
            c.load(self.headers.get("Cookie", ""))
        except Exception:
            pass
        return {k: m.value for k, m in c.items()}

    def cookie_header(self, name, value, max_age):
        parts = ["%s=%s" % (name, value), "Path=/", "Max-Age=%d" % max_age,
                 "HttpOnly", "SameSite=Lax"]
        if COOKIE_SECURE:
            parts.append("Secure")
        return ("Set-Cookie", "; ".join(parts))

    def bearer(self):
        a = self.headers.get("Authorization", "")
        return a[7:].strip() if a.lower().startswith("bearer ") else ""

    # ---- API ----
    def api_register(self):
        conn0 = db()
        try:
            if not has_admin(conn0):
                return self.send_json(503, {"error": "پنل هنوز نصب نشده است؛ اول مدیر از صفحه نصب حسابش را بسازد."})
        finally:
            conn0.close()
        if rate_limited(self.client_ip(), "auth"):
            return self.send_json(429, {"error": "تلاش‌های زیادی انجام شده؛ چند دقیقه صبر کنید."})
        data = self.read_json()
        if data is None:
            return self.send_json(400, {"error": "بدنه درخواست نامعتبر است."})
        username = str(data.get("username") or "").strip()
        password = str(data.get("password") or "")
        if not USERNAME_RE.match(username):
            return self.send_json(400, {"error": "نام کاربری باید ۳ تا ۳۲ نویسه و فقط شامل حروف انگلیسی، عدد و _ . - باشد."})
        if len(password) < 6 or len(password) > 256:
            return self.send_json(400, {"error": "رمز عبور باید حداقل ۶ نویسه باشد."})
        conn = db()
        try:
            if conn.execute("SELECT 1 FROM users WHERE username=? COLLATE NOCASE",
                            (username,)).fetchone():
                return self.send_json(409, {"error": "این نام کاربری قبلاً ثبت شده است."})
            t = now_iso()
            cur = conn.execute(
                "INSERT INTO users(username,password_hash,enabled,is_admin,created_at,updated_at)"
                " VALUES(?,?,1,0,?,?)", (username, hash_password(password), t, t))
            tok, _ = create_session(conn, cur.lastrowid, "api", 180)
            conn.execute("UPDATE users SET last_login_at=? WHERE id=?", (t, cur.lastrowid))
            conn.commit()
            self.send_json(200, {"token": tok, "username": username})
        finally:
            conn.close()

    def api_login(self):
        conn0 = db()
        try:
            if not has_admin(conn0):
                return self.send_json(503, {"error": "پنل هنوز نصب نشده است؛ اول مدیر از صفحه نصب حسابش را بسازد."})
        finally:
            conn0.close()
        if rate_limited(self.client_ip(), "auth"):
            return self.send_json(429, {"error": "تلاش‌های زیادی انجام شده؛ چند دقیقه صبر کنید."})
        data = self.read_json()
        if data is None:
            return self.send_json(400, {"error": "بدنه درخواست نامعتبر است."})
        username = str(data.get("username") or "").strip()
        password = str(data.get("password") or "")
        conn = db()
        try:
            u = conn.execute("SELECT * FROM users WHERE username=? COLLATE NOCASE",
                             (username,)).fetchone()
            if not u or not verify_password(password, u["password_hash"]):
                return self.send_json(401, {"error": "نام کاربری یا رمز عبور اشتباه است."})
            if not u["enabled"]:
                return self.send_json(403, {"error": "حساب شما غیرفعال شده است. با مدیر تماس بگیرید."})
            tok, _ = create_session(conn, u["id"], "api", 180)
            conn.execute("UPDATE users SET last_login_at=? WHERE id=?", (now_iso(), u["id"]))
            conn.commit()
            self.send_json(200, {"token": tok, "username": u["username"]})
        finally:
            conn.close()

    def api_me(self):
        conn = db()
        try:
            u = user_by_token(conn, self.bearer(), "api")
            if not u:
                return self.send_json(401, {"error": "نشست نامعتبر است؛ دوباره وارد شوید."})
            if not u["enabled"]:
                return self.send_json(403, {"error": "حساب شما غیرفعال شده است."})
            announcement = announcement_payload(conn)
            if announcement and not announcement["enabled"]:
                announcement = None
            self.send_json(200, {
                "username": u["username"],
                "subscription_url": u["subscription_url"] or None,
                "channel_url": get_setting(conn, "channel_url", DEFAULT_CHANNEL),
                "announcement": announcement,
                "enabled": True,
            })
        finally:
            conn.close()

    def api_config(self):
        conn = db()
        try:
            self.send_json(200, {
                "channel_url": get_setting(conn, "channel_url", DEFAULT_CHANNEL),
                "bridge_channel_url": BRIDGE_CHANNEL,
                "announcement": announcement_payload(conn),
            }, [("Cache-Control", "public, max-age=300")])
        finally:
            conn.close()

    def api_logout(self):
        conn = db()
        try:
            tok = self.bearer()
            if tok:
                conn.execute("DELETE FROM sessions WHERE token_hash=? AND kind='api'",
                             (token_hash(tok),))
                conn.commit()
            self.send_json(200, {"ok": True})
        finally:
            conn.close()

    # ---- Admin ----
    def admin_user(self, conn):
        tok = self.cookies().get("panel_session", "")
        u = user_by_token(conn, tok, "admin")
        if u and u["is_admin"] and u["enabled"]:
            return u
        return None

    def login_page(self, msg=""):
        csrf = secrets.token_urlsafe(24)
        body = ("<div class='loginbox'><div class='card'>"
                "<h1>پنل مدیریت Vahid VPN Bridge</h1>"
                "<p class='sub'>ورود مدیر — این پنل خصوصی است.</p><br>"
                + flash_html(msg) +
                "<form method='post' action='/login'>"
                "<input type='hidden' name='csrf' value='" + csrf + "'>"
                "<label>نام کاربری</label><input name='username' autocomplete='username' required>"
                "<label>رمز عبور</label><input name='password' type='password' autocomplete='current-password' required>"
                "<button style='width:100%'>ورود</button></form>"
                "<p class='help'>راهنما: با حساب مدیر وارد شوید تا کاربران، لینک اشتراک هر کاربر، "
                "لینک کانال و اطلاعیه داخل اپ را مدیریت کنید.</p>"
                "</div></div>")
        self.send_html(200, page("ورود مدیر", body),
                       [self.cookie_header("panel_csrf", csrf, 3600)])

    def install_page(self, msg=""):
        conn = db()
        try:
            if has_admin(conn):
                return self.redirect("/login")
        finally:
            conn.close()
        csrf = secrets.token_urlsafe(24)
        body = ("<div class='loginbox'><div class='card'>"
                "<h1>🧙 نصب پنل Vahid VPN Bridge</h1>"
                "<p class='sub'>Install Wizard — بار اول، نام کاربری و رمز مدیر را خودتان انتخاب می‌کنید؛"
                " هیچ یوزر و رمز آماده‌ای ساخته نشده است.</p><br>"
                + flash_html(msg) +
                "<form method='post' action='/install'>"
                "<input type='hidden' name='csrf' value='" + csrf + "'>"
                "<label>۱) کد نصب یک‌بارمصرف (داخل فایل روی سرور)</label>"
                "<input name='install_code' autocomplete='off' required dir='ltr'>"
                "<label>۲) نام کاربری مدیر (انتخاب خودتان)</label>"
                "<input name='username' autocomplete='username' required dir='ltr'"
                " placeholder='3-32: a-z 0-9 _ . -'>"
                "<label>۳) رمز عبور مدیر (انتخاب خودتان، حداقل ۸ نویسه)</label>"
                "<input name='password' type='password' autocomplete='new-password' required>"
                "<label>تکرار رمز عبور</label>"
                "<input name='password2' type='password' autocomplete='new-password' required>"
                "<label>۴) آدرس کانال تلگرام داخل اپ</label>"
                "<input name='channel_url' dir='ltr' value='" + DEFAULT_CHANNEL + "'>"
                "<button style='width:100%'>نصب و ساخت حساب مدیر</button></form>"
                "<p class='help'>کد نصب فقط برای این است که کسی دیگری قبل از شما مدیر نشود؛"
                " بعد از نصب، کد خودکار پاک می‌شود و این صفحه دیگر باز نمی‌شود."
                " رمز را جایی امن نگه دارید؛ در چت نفرستید.</p>"
                "</div></div>")
        self.send_html(200, page("نصب پنل", body),
                       [self.cookie_header("panel_csrf", csrf, 3600)])

    def do_install(self):
        if rate_limited(self.client_ip(), "auth"):
            return self.redirect("/install?msg=ratelimit")
        form = self.read_form()
        if not hmac.compare_digest(form.get("csrf", ""),
                                   self.cookies().get("panel_csrf", "x")):
            return self.redirect("/install?msg=csrf")
        conn = db()
        try:
            if has_admin(conn):
                return self.redirect("/login")
            if not hmac.compare_digest(form.get("install_code", "").strip(), install_token()):
                return self.redirect("/install?msg=installcode")
            username = form.get("username", "").strip()
            pw = form.get("password", "")
            if not USERNAME_RE.match(username):
                return self.redirect("/install?msg=invalid")
            if len(pw) < 8 or len(pw) > 256 or pw != form.get("password2", ""):
                return self.redirect("/install?msg=installpw")
            channel = form.get("channel_url", "").strip() or DEFAULT_CHANNEL
            if not valid_url(channel):
                return self.redirect("/install?msg=badurl")
            if conn.execute("SELECT 1 FROM users WHERE username=? COLLATE NOCASE",
                            (username,)).fetchone():
                return self.redirect("/install?msg=dup")
            t = now_iso()
            cur = conn.execute(
                "INSERT INTO users(username,password_hash,enabled,is_admin,created_at,updated_at)"
                " VALUES(?,?,1,1,?,?)", (username, hash_password(pw), t, t))
            conn.execute("INSERT INTO settings(key,value) VALUES('channel_url',?)"
                         " ON CONFLICT(key) DO UPDATE SET value=excluded.value", (channel,))
            tok, _ = create_session(conn, cur.lastrowid, "admin", 7)
            conn.execute("UPDATE users SET last_login_at=? WHERE id=?", (t, cur.lastrowid))
            conn.commit()
            clear_install_token()
            self.redirect("/?msg=installed",
                          [self.cookie_header("panel_session", tok, 7 * 86400),
                           self.cookie_header("panel_csrf", "", 0)])
        finally:
            conn.close()

    def do_admin_login(self):
        if rate_limited(self.client_ip(), "auth"):
            return self.redirect("/login?msg=ratelimit")
        form = self.read_form()
        if not hmac.compare_digest(form.get("csrf", ""),
                                   self.cookies().get("panel_csrf", "x")):
            return self.redirect("/login?msg=csrf")
        conn = db()
        try:
            u = conn.execute("SELECT * FROM users WHERE username=? COLLATE NOCASE",
                             (form.get("username", "").strip(),)).fetchone()
            if (not u or not u["is_admin"] or not u["enabled"]
                    or not verify_password(form.get("password", ""), u["password_hash"])):
                return self.redirect("/login?msg=badlogin")
            tok, _ = create_session(conn, u["id"], "admin", 7)
            conn.execute("UPDATE users SET last_login_at=? WHERE id=?", (now_iso(), u["id"]))
            conn.commit()
            self.redirect("/", [self.cookie_header("panel_session", tok, 7 * 86400),
                                self.cookie_header("panel_csrf", "", 0)])
        finally:
            conn.close()

    def dashboard(self, query):
        conn = db()
        try:
            if not has_admin(conn):
                return self.redirect("/install")
            admin = self.admin_user(conn)
            if not admin:
                return self.redirect("/login")
            csrf = admin["csrf_token"] or ""
            stats = conn.execute(
                "SELECT COUNT(*) total,"
                " SUM(CASE WHEN enabled=1 AND is_admin=0 THEN 1 ELSE 0 END) active,"
                " SUM(CASE WHEN enabled=0 AND is_admin=0 THEN 1 ELSE 0 END) disabled,"
                " SUM(CASE WHEN subscription_url IS NOT NULL AND subscription_url<>''"
                "      AND is_admin=0 THEN 1 ELSE 0 END) with_sub"
                " FROM users WHERE is_admin=0").fetchone()
            q = (query.get("q", [""])[0] or "").strip()
            status = query.get("status", ["all"])[0]
            sql = "SELECT * FROM users WHERE is_admin=0"
            args = []
            if q:
                sql += " AND username LIKE ?"; args.append("%" + q + "%")
            if status == "active": sql += " AND enabled=1"
            elif status == "disabled": sql += " AND enabled=0"
            elif status == "with_sub":
                sql += " AND subscription_url IS NOT NULL AND subscription_url<>''"
            elif status == "without_sub":
                sql += " AND (subscription_url IS NULL OR subscription_url='')"
            sql += " ORDER BY created_at DESC, id DESC LIMIT 500"
            users = conn.execute(sql, args).fetchall()
            channel = get_setting(conn, "channel_url", DEFAULT_CHANNEL)
            ann = conn.execute("SELECT * FROM announcement WHERE id=1").fetchone()

            def esc(x): return html.escape(str(x or ""))
            rows = ""
            for u in users:
                badge = ("<span class='badge on'>فعال</span>" if u["enabled"]
                         else "<span class='badge off'>غیرفعال</span>")
                sub = u["subscription_url"] or ""
                sub_html = ("<div class='mono'>" + esc(sub) + "</div>" if sub
                            else "<span class='sub'>ندارد</span>")
                rows += (
                    "<tr><td><b>" + esc(u["username"]) + "</b><div class='sub'>ساخته‌شده: "
                    + esc((u["created_at"] or "")[:10]) + "</div>"
                    + ("<div class='sub'>آخرین ورود: " + esc((u["last_login_at"] or "")[:16].replace("T", " ")) + "</div>"
                       if u["last_login_at"] else "")
                    + "</td><td>" + badge + "</td><td>" + sub_html
                    + "<details><summary>ویرایش لینک اشتراک</summary>"
                      "<form method='post' action='/users/%d/subscription'>" % u["id"]
                    + "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                      "<input name='subscription_url' dir='ltr' value='" + esc(sub) + "' "
                      "placeholder='https://... (خالی = حذف لینک)'>"
                      "<button class='small'>ذخیره لینک</button></form></details>"
                      "<details><summary>تغییر رمز کاربر</summary>"
                      "<form method='post' action='/users/%d/reset-password' "
                      "onsubmit=\"return confirm('رمز این کاربر عوض شود؟')\">" % u["id"]
                    + "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                      "<input name='password' type='password' minlength='6' required placeholder='رمز جدید (حداقل ۶ نویسه)'>"
                      "<button class='small ghost'>تغییر رمز</button></form></details>"
                    "</td><td class='actions'>"
                      "<form method='post' action='/users/%d/toggle'>" % u["id"]
                    + "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                      "<button class='small ghost'>" + ("غیرفعال کن" if u["enabled"] else "فعال کن") + "</button></form>"
                      "<form method='post' action='/users/%d/delete' "
                      "onsubmit=\"return confirm('کاربر «%s» برای همیشه حذف شود؟')\">"
                      % (u["id"], esc(u["username"]))
                    + "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                      "<button class='small'>حذف</button></form>"
                    "</td></tr>")
            if not rows:
                rows = "<tr><td colspan='4' class='sub'>کاربری پیدا نشد.</td></tr>"

            sel = lambda v: " selected" if status == v else ""
            body = (
                "<header class='top'><div><h1>پنل مدیریت Vahid VPN Bridge</h1>"
                "<div class='sub'>مدیر: " + esc(admin["username"]) +
                " — کاربران، لینک اشتراک، کانال و اطلاعیه اپ از اینجا مدیریت می‌شود.</div></div>"
                "<form method='post' action='/logout' class='inline'>"
                "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                "<button class='ghost'>خروج</button></form></header>"
                + flash_html(query.get("msg", [""])[0])
                + "<div class='stats'>"
                  "<div class='stat'><b>%d</b><span>کل کاربران</span></div>"
                  "<div class='stat'><b>%d</b><span>فعال</span></div>"
                  "<div class='stat'><b>%d</b><span>غیرفعال</span></div>"
                  "<div class='stat'><b>%d</b><span>دارای لینک اشتراک</span></div></div>"
                  % (stats["total"] or 0, stats["active"] or 0,
                     stats["disabled"] or 0, stats["with_sub"] or 0)
                + "<div class='card'><h2>کاربران</h2>"
                  "<form method='get' action='/' class='toolbar'>"
                  "<div><label>جستجو بر اساس نام کاربری</label>"
                  "<input name='q' value='" + esc(q) + "' placeholder='مثلاً ali'></div>"
                  "<div><label>فیلتر وضعیت</label><select name='status'>"
                  "<option value='all'" + sel("all") + ">همه</option>"
                  "<option value='active'" + sel("active") + ">فقط فعال</option>"
                  "<option value='disabled'" + sel("disabled") + ">فقط غیرفعال</option>"
                  "<option value='with_sub'" + sel("with_sub") + ">دارای لینک اشتراک</option>"
                  "<option value='without_sub'" + sel("without_sub") + ">بدون لینک اشتراک</option>"
                  "</select></div><button class='ghost'>اعمال فیلتر</button>"
                  "<a class='btn ghost' href='/'>پاک‌کردن</a></form>"
                  "<div style='overflow-x:auto'><table><tr><th>کاربر</th><th>وضعیت</th>"
                  "<th>لینک اشتراک (subscription)</th><th>عملیات</th></tr>"
                + rows + "</table></div>"
                  "<p class='help'>راهنما: «غیرفعال کن» ورود کاربر به اپ را می‌بندد (حساب حذف نمی‌شود). "
                  "لینک اشتراک فقط برای همان کاربر در اپ نمایش/استفاده می‌شود؛ خالی گذاشتنش یعنی کاربر هنوز اشتراکی ندارد.</p></div>"
                + "<div class='grid2'>"
                  "<div class='card'><h2>ساخت کاربر جدید</h2>"
                  "<form method='post' action='/users/create'>"
                  "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                  "<label>نام کاربری (انگلیسی، ۳ تا ۳۲ نویسه)</label>"
                  "<input name='username' required pattern='[A-Za-z0-9_.\\-]{3,32}'>"
                  "<label>رمز عبور (حداقل ۶ نویسه)</label>"
                  "<input name='password' type='password' minlength='6' required>"
                  "<label>لینک اشتراک (اختیاری)</label>"
                  "<input name='subscription_url' dir='ltr' placeholder='https://...'>"
                  "<button>ساخت کاربر</button></form>"
                  "<p class='help'>کاربرها خودشان هم می‌توانند از داخل اپ ثبت‌نام کنند؛ "
                  "بعد از ثبت‌نام، لینک اشتراکشان را از جدول بالا وارد کنید.</p></div>"
                  "<div class='card'><h2>تنظیمات اپ</h2>"
                  "<form method='post' action='/settings/channel'>"
                  "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                  "<label>لینک کانال تلگرام (در اپ نمایش داده می‌شود)</label>"
                  "<input name='channel_url' dir='ltr' value='" + esc(channel) + "' required>"
                  "<button class='ghost'>ذخیره لینک کانال</button></form><hr style='border-color:rgba(255,255,255,.12)'>"
                  "<h3>پاپ‌آپ شروع برنامه / اطلاعیه داخل اپ</h3>"
                  "<form method='post' action='/settings/announcement'>"
                  "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                  "<label><input type='checkbox' name='enabled' value='1' style='width:auto' " + ("checked" if ann and ann["active"] else "") + "> فعال باشد</label>"
                  "<label>عنوان پاپ‌آپ</label>"
                  "<input name='title' value='" + esc(ann["title"] if ann else "") + "' placeholder='مثلاً: به Vahid VPN Bridge خوش آمدی'>"
                  "<label>متن پاپ‌آپ</label>"
                  "<textarea name='body' rows='4' placeholder='متن پیام برای همه کاربران اپ…'>"
                + esc(ann["body"] if ann else "") + "</textarea>"
                  "<label>آدرس عکس (اختیاری، https)</label>"
                  "<input name='image_url' dir='ltr' value='" + esc(ann["image_url"] if ann else "") + "' placeholder='https://...'>"
                  "<label>متن دکمه اول</label><input name='primary_text' value='" + esc(ann["primary_text"] if ann else "") + "'>"
                  "<label>لینک دکمه اول (https یا tg)</label><input name='primary_url' dir='ltr' value='" + esc(ann["primary_url"] if ann else "") + "'>"
                  "<label>متن دکمه دوم</label><input name='secondary_text' value='" + esc(ann["secondary_text"] if ann else "") + "'>"
                  "<label>لینک دکمه دوم (https یا tg)</label><input name='secondary_url' dir='ltr' value='" + esc(ann["secondary_url"] if ann else "") + "'>"
                  "<label>دفعات نمایش</label><select name='frequency'>"
                  "<option value='once'" + (" selected" if ann and ann["frequency"]=="once" else "") + ">فقط یک‌بار برای هر نسخه اطلاعیه</option>"
                  "<option value='daily'" + (" selected" if ann and ann["frequency"]=="daily" else "") + ">روزی یک‌بار</option>"
                  "<option value='every_launch'" + (" selected" if ann and ann["frequency"]=="every_launch" else "") + ">هر بار بازشدن برنامه</option></select>"
                  "<label>پلتفرم‌ها (خالی=همه؛ مثل android,windows,linux)</label>"
                  "<input name='target_platforms' dir='ltr' value='" + esc(ann["target_platforms"] if ann else "") + "'>"
                  "<label>حداقل نسخه اپ (اختیاری)</label><input name='min_version' dir='ltr' value='" + esc(ann["min_version"] if ann else "") + "' placeholder='0.12.2'>"
                  "<label>حداکثر نسخه اپ (اختیاری)</label><input name='max_version' dir='ltr' value='" + esc(ann["max_version"] if ann else "") + "'>"
                  "<label>شروع نمایش (اختیاری، ISO مثل 2026-12-21T00:00:00Z)</label><input name='starts_at' dir='ltr' value='" + esc(ann["starts_at"] if ann else "") + "'>"
                  "<label>پایان نمایش (اختیاری، ISO)</label><input name='ends_at' dir='ltr' value='" + esc(ann["ends_at"] if ann else "") + "'>"
                  "<button>ذخیره و انتشار پاپ‌آپ</button></form>"
                  "<form method='post' action='/settings/announcement/clear' style='margin-top:8px' "
                  "onsubmit=\"return confirm('پاپ‌آپ فعلی غیرفعال شود؟')\">"
                  "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                  "<button class='ghost small'>غیرفعال‌کردن پاپ‌آپ</button></form>"
                  "<p class='help'>هر بار ذخیره، نسخه اطلاعیه یکی بیشتر می‌شود تا حالت «فقط یک‌بار» دوباره برای کاربران نمایش داده شود. "
                  "لینک‌ها فقط https یا tg پذیرفته می‌شوند.</p></div></div>"
                + "<div class='card'><h2>امنیت مدیر</h2>"
                  "<form method='post' action='/settings/admin-password' class='rowflex' "
                  "onsubmit=\"return confirm('رمز مدیر عوض شود؟')\">"
                  "<input type='hidden' name='csrf' value='" + esc(csrf) + "'>"
                  "<div><label>رمز فعلی مدیر</label><input name='current_password' type='password' required></div>"
                  "<div><label>رمز جدید مدیر (حداقل ۱۲ نویسه)</label>"
                  "<input name='new_password' type='password' minlength='12' required></div>"
                  "<div style='flex:0'><button class='ghost'>تغییر رمز مدیر</button></div></form>"
                  "<p class='help'>رمزها به‌صورت هش‌شده (PBKDF2) ذخیره می‌شوند و هیچ‌جا به‌صورت متن ساده نگه داشته نمی‌شوند.</p></div>"
            )
            self.send_html(200, page("پنل مدیریت", body))
        finally:
            conn.close()

    def admin_post(self, path):
        form = self.read_form()
        conn = db()
        try:
            if not has_admin(conn):
                return self.redirect("/install")
            admin = self.admin_user(conn)
            if not admin:
                return self.redirect("/login")
            if not hmac.compare_digest(form.get("csrf", ""), admin["csrf_token"] or "x"):
                return self.redirect("/?msg=csrf")
            m = re.match(r"^/users/(\d+)/(subscription|reset-password|toggle|delete)$", path)
            if path == "/logout":
                conn.execute("DELETE FROM sessions WHERE id=?", (admin["session_id"],))
                conn.commit()
                return self.redirect("/login", [self.cookie_header("panel_session", "", 0)])
            if path == "/users/create":
                username = form.get("username", "").strip()
                password = form.get("password", "")
                sub = form.get("subscription_url", "").strip() or None
                if not USERNAME_RE.match(username) or not (6 <= len(password) <= 256):
                    return self.redirect("/?msg=invalid")
                if sub and not valid_url(sub):
                    return self.redirect("/?msg=badurl")
                if conn.execute("SELECT 1 FROM users WHERE username=? COLLATE NOCASE",
                                (username,)).fetchone():
                    return self.redirect("/?msg=dup")
                t = now_iso()
                conn.execute("INSERT INTO users(username,password_hash,subscription_url,enabled,"
                             "is_admin,created_at,updated_at) VALUES(?,?,?,1,0,?,?)",
                             (username, hash_password(password), sub, t, t))
                conn.commit(); return self.redirect("/?msg=created")
            if m:
                uid, action = int(m.group(1)), m.group(2)
                u = conn.execute("SELECT * FROM users WHERE id=? AND is_admin=0",
                                 (uid,)).fetchone()
                if not u:
                    return self.redirect("/?msg=notfound")
                if action == "subscription":
                    sub = form.get("subscription_url", "").strip() or None
                    if sub and not valid_url(sub):
                        return self.redirect("/?msg=badurl")
                    conn.execute("UPDATE users SET subscription_url=?,updated_at=? WHERE id=?",
                                 (sub, now_iso(), uid))
                    conn.commit(); return self.redirect("/?msg=saved")
                if action == "reset-password":
                    pw = form.get("password", "")
                    if not (6 <= len(pw) <= 256):
                        return self.redirect("/?msg=invalid")
                    conn.execute("UPDATE users SET password_hash=?,updated_at=? WHERE id=?",
                                 (hash_password(pw), now_iso(), uid))
                    conn.execute("DELETE FROM sessions WHERE user_id=?", (uid,))
                    conn.commit(); return self.redirect("/?msg=pwreset")
                if action == "toggle":
                    new = 0 if u["enabled"] else 1
                    conn.execute("UPDATE users SET enabled=?,updated_at=? WHERE id=?",
                                 (new, now_iso(), uid))
                    if not new:
                        conn.execute("DELETE FROM sessions WHERE user_id=? AND kind='api'", (uid,))
                    conn.commit(); return self.redirect("/?msg=toggled")
                if action == "delete":
                    conn.execute("DELETE FROM users WHERE id=?", (uid,))
                    conn.commit(); return self.redirect("/?msg=deleted")
            if path == "/settings/channel":
                url = form.get("channel_url", "").strip()
                if not valid_url(url) or not url:
                    return self.redirect("/?msg=badurl")
                conn.execute("INSERT INTO settings(key,value) VALUES('channel_url',?)"
                             " ON CONFLICT(key) DO UPDATE SET value=excluded.value", (url,))
                conn.commit(); return self.redirect("/?msg=saved")
            if path == "/settings/announcement":
                title = form.get("title", "").strip()[:200]
                body = form.get("body", "").strip()[:4000]
                if not title and not body:
                    return self.redirect("/?msg=invalid")
                image_url = form.get("image_url", "").strip()[:2048]
                primary_url = form.get("primary_url", "").strip()[:2048]
                secondary_url = form.get("secondary_url", "").strip()[:2048]
                if not (valid_public_url(image_url) and valid_public_url(primary_url)
                        and valid_public_url(secondary_url)):
                    return self.redirect("/?msg=badurl")
                if image_url and not image_url.startswith("https://"):
                    return self.redirect("/?msg=badurl")
                frequency = form.get("frequency", "once")
                if frequency not in ("once", "daily", "every_launch"):
                    frequency = "once"
                platforms = ",".join(x.strip().lower() for x in
                                     form.get("target_platforms", "").split(",")
                                     if x.strip().lower() in ("android", "windows", "linux", "macos", "ios"))[:100]
                ver_re = re.compile(r"^\d+(\.\d+){0,3}$")
                min_v = form.get("min_version", "").strip()[:32]
                max_v = form.get("max_version", "").strip()[:32]
                if (min_v and not ver_re.match(min_v)) or (max_v and not ver_re.match(max_v)):
                    return self.redirect("/?msg=invalid")
                starts = form.get("starts_at", "").strip()[:40]
                ends = form.get("ends_at", "").strip()[:40]
                conn.execute(
                    "UPDATE announcement SET title=?,body=?,image_url=?,primary_text=?,primary_url=?,"
                    "secondary_text=?,secondary_url=?,frequency=?,target_platforms=?,min_version=?,"
                    "max_version=?,starts_at=?,ends_at=?,updated_at=?,active=?,configured=1,"
                    "version=COALESCE(version,1)+1 WHERE id=1",
                    (title, body, image_url, form.get("primary_text", "").strip()[:100], primary_url,
                     form.get("secondary_text", "").strip()[:100], secondary_url, frequency, platforms,
                     min_v, max_v, starts, ends, now_iso(),
                     1 if form.get("enabled") == "1" else 0))
                conn.commit(); return self.redirect("/?msg=published")
            if path == "/settings/announcement/clear":
                conn.execute("UPDATE announcement SET updated_at=?,active=0,configured=1,"
                             "version=COALESCE(version,1)+1 WHERE id=1", (now_iso(),))
                conn.commit(); return self.redirect("/?msg=cleared")
            if path == "/settings/admin-password":
                if not verify_password(form.get("current_password", ""), admin["password_hash"]):
                    return self.redirect("/?msg=badlogin")
                pw = form.get("new_password", "")
                if len(pw) < 8 or len(pw) > 256:
                    return self.redirect("/?msg=invalid")
                conn.execute("UPDATE users SET password_hash=?,updated_at=? WHERE id=?",
                             (hash_password(pw), now_iso(), admin["id"]))
                conn.execute("DELETE FROM sessions WHERE user_id=? AND id<>?",
                             (admin["id"], admin["session_id"]))
                conn.commit(); return self.redirect("/?msg=adminpw")
            self.send_html(404, page("پیدا نشد", "<div class='card'><h1>صفحه پیدا نشد</h1>"
                                     "<p><a href='/'>بازگشت به پنل</a></p></div>"))
        finally:
            conn.close()

    # ---- routing ----
    def do_GET(self):
        p = urlparse(self.path)
        if p.path == "/api/health":
            return self.send_json(200, {"ok": True})
        if p.path == "/api/config":
            return self.api_config()
        if p.path == "/api/me":
            return self.api_me()
        if p.path in ("/install", "/setup"):
            return self.install_page(parse_qs(p.query).get("msg", [""])[0])
        if p.path == "/":
            return self.dashboard(parse_qs(p.query))
        if p.path == "/login":
            conn = db()
            try:
                if not has_admin(conn):
                    return self.redirect("/install")
                if self.admin_user(conn):
                    return self.redirect("/")
            finally:
                conn.close()
            return self.login_page(parse_qs(p.query).get("msg", [""])[0])
        if p.path.startswith("/api/"):
            return self.send_json(404, {"error": "پیدا نشد."})
        self.send_html(404, page("پیدا نشد", "<div class='card'><h1>صفحه پیدا نشد</h1>"
                                 "<p><a href='/'>بازگشت به پنل</a></p></div>"))

    do_HEAD = do_GET

    def do_POST(self):
        p = urlparse(self.path)
        if p.path == "/api/register": return self.api_register()
        if p.path == "/api/login": return self.api_login()
        if p.path == "/api/logout": return self.api_logout()
        if p.path in ("/install", "/setup"): return self.do_install()
        if p.path == "/login": return self.do_admin_login()
        if p.path.startswith("/api/"):
            return self.send_json(404, {"error": "پیدا نشد."})
        return self.admin_post(p.path)

def main():
    if "--init-admin" in sys.argv:
        sys.exit(init_admin())
    init_db()
    conn = db()
    try:
        if not has_admin(conn):
            install_token()
            print("first run: Install Wizard at /install (code file: %s)" % INSTALL_TOKEN_PATH, flush=True)
    finally:
        conn.close()
    srv = ThreadingHTTPServer((HOST, PORT), Handler)
    print("Vahid VPN panel on %s:%d db=%s" % (HOST, PORT, DB_PATH), flush=True)
    try:
        srv.serve_forever()
    except KeyboardInterrupt:
        pass

if __name__ == "__main__":
    main()
