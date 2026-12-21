<?php
// Vahid VPN Bridge — Private download page (GitHub-style), panel.example.com/download.php
// Files dropped into ./files/ appear automatically as release assets. No VPN config lives here.
declare(strict_types=1);
$filesDir = __DIR__ . '/files';
$assets = [];
if (is_dir($filesDir)) {
    foreach (scandir($filesDir) ?: [] as $name) {
        if ($name === '.' || $name === '..' || str_starts_with($name, '.')) continue;
        $path = $filesDir . '/' . $name;
        if (!is_file($path)) continue;
        if (preg_match('/\.(blockmap|yml|yaml|sha256)$/i', $name)) continue;
        $sha = null;
        if (is_file($path . '.sha256')) {
            $parts = preg_split('/\s+/', trim((string)file_get_contents($path . '.sha256')));
            $sha = $parts[0] ?? null;
        }
        $assets[] = ['name' => $name, 'size' => filesize($path), 'mtime' => filemtime($path), 'sha' => $sha];
    }
}
usort($assets, fn($a, $b) => $b['mtime'] <=> $a['mtime']);
function humanSize(int $bytes): string {
    if ($bytes >= 1048576) return number_format($bytes / 1048576, 1) . ' MB';
    if ($bytes >= 1024) return number_format($bytes / 1024, 1) . ' KB';
    return $bytes . ' B';
}
function findAsset(array $assets, string $pattern): ?array {
    foreach ($assets as $a) if (preg_match($pattern, $a['name'])) return $a;
    return null;
}
$platforms = [
    ['icon' => '🤖', 'title' => 'اندروید universal — همه گوشی‌ها، تبلت و تلویزیون', 'desc' => 'نسخه خصوصی universal برای همه پردازنده‌ها؛ Android TV با ریموت هم همین فایل است.', 'asset' => findAsset($assets, '/universal\.apk$/i')],
    ['icon' => '📱', 'title' => 'اندروید arm64-v8a (V8)', 'desc' => 'نسخه سبک‌تر برای گوشی‌های جدید ۶۴ بیتی (V8)، تبلت و تلویزیون.', 'asset' => findAsset($assets, '/arm64-v8a\.apk$/i')],
    ['icon' => '📱', 'title' => 'اندروید armeabi-v7a (V7)', 'desc' => 'نسخه سبک‌تر برای گوشی‌های قدیمی‌تر ۳۲ بیتی (V7).', 'asset' => findAsset($assets, '/armeabi-v7a\.apk$/i')],
    ['icon' => '🪟', 'title' => 'ویندوز ۶۴ بیتی', 'desc' => 'نصب‌کننده ویندوز نسخه خصوصی؛ حساب کاربری و اشتراک از پنل.', 'asset' => findAsset($assets, '/windows.*\.exe$/i')],
    ['icon' => '🐧', 'title' => 'لینوکس — AppImage', 'desc' => 'برای همه توزیع‌های لینوکس ۶۴ بیتی، بدون نصب.', 'asset' => findAsset($assets, '/\.AppImage$/')],
    ['icon' => '🐧', 'title' => 'لینوکس — Ubuntu / Debian', 'desc' => 'بسته .deb برای اوبونتو و دبیان ۶۴ بیتی.', 'asset' => findAsset($assets, '/\.deb$/i')],
    ['icon' => '🐧', 'title' => 'لینوکس — Fedora / RHEL', 'desc' => 'بسته .rpm برای فدورا و توزیع‌های هم‌خانواده ۶۴ بیتی.', 'asset' => findAsset($assets, '/\.rpm$/i')],
];
header('Content-Type: text/html; charset=utf-8');
header('X-Content-Type-Options: nosniff');
header('Referrer-Policy: no-referrer');
?><!DOCTYPE html>
<html lang="fa" dir="rtl">
<head>
<meta charset="utf-8">
<meta name="viewport" content="width=device-width, initial-scale=1">
<title>Bridge VPN Vahid Private — دانلود نسخه خصوصی</title>
<link rel="icon" href="files/vahid-vpn-icon-1024.png">
<meta name="description" content="دانلود نسخه خصوصی Vahid VPN Bridge برای اندروید، تبلت، تلویزیون، ویندوز و لینوکس؛ با حساب کاربری و اشتراک Xray از پنل.">
<style>
:root{--bg:#0d1117;--panel:#161b22;--border:#30363d;--text:#e6edf3;--muted:#9198a1;--link:#4493f8;--green:#238636;--red:#e60012}
*{box-sizing:border-box}body{margin:0;background:var(--bg);color:var(--text);font-family:Tahoma,system-ui,sans-serif;line-height:1.9}
a{color:var(--link);text-decoration:none}a:hover{text-decoration:underline}
.top{background:#010409;border-bottom:1px solid var(--border);padding:12px 20px;display:flex;gap:14px;align-items:center;flex-wrap:wrap}
.top b{font-size:18px}.badge{border:1px solid var(--border);border-radius:999px;padding:0 10px;font-size:12px;color:var(--muted)}
.wrap{max-width:980px;margin:0 auto;padding:24px 16px 60px}
.repo{font-size:22px;margin:6px 0}.repo .owner{color:var(--link)}
.tabs{display:flex;gap:18px;border-bottom:1px solid var(--border);margin:14px 0 22px;flex-wrap:wrap}
.tabs span{padding:6px 2px;color:var(--muted)}.tabs .on{color:var(--text);border-bottom:2px solid #f78166;font-weight:bold}
.box{border:1px solid var(--border);border-radius:8px;background:var(--panel);padding:20px 22px;margin-bottom:22px}
.box h2{margin-top:0;font-size:19px;border-bottom:1px solid var(--border);padding-bottom:10px}
.grid{display:grid;grid-template-columns:repeat(auto-fit,minmax(260px,1fr));gap:14px}
.card{border:1px solid var(--border);border-radius:8px;padding:16px;background:#0d1117}
.card h3{margin:0 0 6px;font-size:16px}.card p{color:var(--muted);font-size:13px;margin:0 0 12px}
.btn{display:inline-block;background:var(--green);color:#fff!important;padding:7px 16px;border-radius:7px;font-weight:bold;font-size:14px}
.btn:hover{text-decoration:none;filter:brightness(1.15)}
.soon{display:inline-block;border:1px dashed var(--border);color:var(--muted);padding:6px 14px;border-radius:7px;font-size:13px}
table{width:100%;border-collapse:collapse;font-size:13px}td,th{border-top:1px solid var(--border);padding:9px 6px;text-align:right;vertical-align:top}
code{direction:ltr;unicode-bidi:embed;font-size:11px;color:var(--muted);word-break:break-all}
ol,ul{padding-right:22px}.muted{color:var(--muted);font-size:13px}
.footer{color:var(--muted);font-size:13px;text-align:center;border-top:1px solid var(--border);padding-top:18px}
</style>
</head>
<body>
<div class="top"><img src="files/vahid-vpn-icon-1024.png" alt="Vahid VPN Bridge" style="width:42px;height:42px;border-radius:10px"><b>Vahid VPN Bridge</b><span class="badge">نسخه خصوصی 0.12.2</span>
<a href="https://panel.example.com/">پنل مدیریت</a>
<a href="https://github.com/vahidgh1366/vahid-vpn">نسخه عمومی در GitHub</a>
<a href="https://vahidgheiby.ir">vahidgheiby.ir</a></div>
<div class="wrap">
<div class="repo"><span class="owner">vahidgh1366</span> / <b>vahid-vpn-private</b> <span class="badge">Private</span></div>
<p class="muted">Bridge VPN Vahid — Chain Proxy Xray · وی‌پی‌ان وحید، پروکسی زنجیره‌ای ایکس‌ری — نسخه خصوصی با حساب کاربری</p>
<div class="tabs"><span>📄 توضیحات</span><span class="on">⬇️ دانلودها (Releases)</span><span>👤 حساب کاربری</span><span>📣 کانال‌ها</span></div>

<div class="box"><h2>⬇️ دانلود نسخه خصوصی 0.12.2</h2><p class="muted">امکانات PattNG اضافه شد. کانفیگ پیش‌فرض All/Hamrah قابل ویرایش و حذف است؛ آپدیت داخل برنامه و پاپ‌آپ شروع برنامه از پنل مدیریت می‌شود.</p>
<div class="grid">
<?php foreach ($platforms as $p): ?>
<div class="card"><h3><?= $p['icon'] ?> <?= htmlspecialchars($p['title']) ?></h3>
<p><?= htmlspecialchars($p['desc']) ?></p>
<?php if ($p['asset']): ?>
<a class="btn" href="files/<?= rawurlencode($p['asset']['name']) ?>">دانلود (<?= humanSize($p['asset']['size']) ?>)</a>
<div class="muted"><code><?= htmlspecialchars($p['asset']['name']) ?></code></div>
<?php else: ?><span class="soon">⏳ در حال آماده‌سازی — به‌زودی همین‌جا</span><?php endif; ?>
</div>
<?php endforeach; ?>
</div>
<?php if ($assets): ?>
<h3 style="margin-top:24px">📦 همه فایل‌ها</h3>
<table><tr><th>فایل</th><th>حجم</th><th>تاریخ</th><th>SHA256</th></tr>
<?php foreach ($assets as $a): ?>
<tr><td><a href="files/<?= rawurlencode($a['name']) ?>"><?= htmlspecialchars($a['name']) ?></a></td>
<td><?= humanSize($a['size']) ?></td><td><?= date('Y-m-d', $a['mtime']) ?></td>
<td><?php if ($a['sha']): ?><code><?= htmlspecialchars($a['sha']) ?></code><?php else: ?>—<?php endif; ?></td></tr>
<?php endforeach; ?></table>
<?php endif; ?>
<p class="muted">دانلود را کامل و بدون قطع‌کردن انجام دهید؛ فایل ناقص روی گوشی «invalid» نشان داده می‌شود.</p>
</div>

<div class="box"><h2>📄 درباره نسخه خصوصی</h2>
<p>نسخه خصوصی Vahid VPN Bridge همه قابلیت‌های نسخه عمومی را دارد — سرویس‌های رایگان (WireGuard/WARP، Firefox VPN، Psiphon، Tor، Opera، VPN Gate، VeePN)، کانفیگ تکی و سابسکریپشن V2Ray/Xray، قابلیت <b>Proxy chain</b> (اول سرویس رایگان، بعد کانفیگ شخصی؛ آی‌پی خروجی همان آی‌پی سرور شما) و تست سرعت — به‌علاوه <b>حساب کاربری اختصاصی</b>:</p>
<ul>
<li>👤 ساخت یوزر و پسورد داخل خود برنامه (ثبت‌نام سمت کلاینت) یا دریافت از مدیر.</li>
<li>🔑 ورود در برنامه و دریافت خودکار لینک سابسکریپشن Xray که مدیر برای حساب شما تنظیم کرده؛ با هر ورود/به‌روزرسانی، اشتراک «اشتراک من» در برنامه تازه می‌شود.</li>
<li>📣 آدرس کانال و اطلاع‌رسانی‌ها از سمت سرور مدیریت می‌شود و داخل برنامه دیده می‌شود.</li>
<li>🖥️ همه پلتفرم‌ها: اندروید، تبلت، تلویزیون، ویندوز و لینوکس (Ubuntu/Debian و بقیه توزیع‌ها).</li>
</ul></div>

<div class="box"><h2>👤 آموزش استفاده</h2>
<ol>
<li>نسخه مخصوص دستگاه خود را از بالا دانلود و نصب کنید.</li>
<li>داخل برنامه از بخش «حساب کاربری» ثبت‌نام کنید (یوزر و پسورد بسازید) یا با یوزری که مدیر داده وارد شوید.</li>
<li>اگر مدیر برای حساب شما لینک سابسکریپشن تنظیم کرده باشد، گروه «اشتراک من» خودکار اضافه می‌شود؛ اگر هنوز تنظیم نشده، پیام آن در برنامه دیده می‌شود و بعد از تنظیم مدیر، با دکمه «به‌روزرسانی اشتراک» می‌آید.</li>
<li>هر سرویس رایگان یا کانفیگ را تکی استفاده کنید، یا از تنظیمات <b>Proxy chain</b> را روشن کنید و کانفیگ پیش‌فرض زنجیره را از لیست انتخاب کنید تا دو VPN پشت سر هم وصل شوند.</li>
<li>برای Firefox VPN از دکمه ساخت حساب موزیلا داخل برنامه ثبت‌نام کنید.</li>
</ol>
<p class="muted">مدیر از <a href="https://panel.example.com/">پنل مدیریت</a> یوزرها، لینک اشتراک هر کاربر، آدرس کانال و اطلاع‌رسانی را مدیریت می‌کند.</p></div>

<div class="box"><h2>📣 کانال‌ها و سازنده</h2>
<ul>
<li>کانال وحید: <a href="https://t.me/fcsignal_crypto">t.me/fcsignal_crypto</a></li>
<li>کانال لینک‌های رایگان VPN: <a href="https://t.me/Bridge_solution">t.me/Bridge_solution</a></li>
<li>سازنده: وحید غیبی — <a href="https://vahidgheiby.ir">vahidgheiby.ir</a></li>
<li>نسخه عمومی و سورس: <a href="https://github.com/vahidgh1366/vahid-vpn">github.com/vahidgh1366/vahid-vpn</a></li>
</ul></div>

<div class="footer">Vahid VPN Bridge Private · ساخته وحید غیبی · <a href="https://vahidgheiby.ir">vahidgheiby.ir</a></div>
</div>
</body>
</html>
