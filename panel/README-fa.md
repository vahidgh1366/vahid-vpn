# Vahid VPN Bridge Private — نسخه سرور و Install Wizard

پنل مدیریت خصوصی + API، پایتون استاندارد + SQLite، تک‌فایل (`app.py`)، بدون کتابخانه خارجی.

## نصب اول — نام کاربری و رمز را خودتان انتخاب می‌کنید
هیچ یوزر و رمز آماده‌ای ساخته نمی‌شود.

1. روی سرور: `sudo ./install.sh panel.vahidgheiby.cv`
2. nginx دامنه را به `127.0.0.1:8791` وصل کنید (نمونه: `nginx-panel.conf.example`) و HTTPS فعال باشد.
3. کد نصب یک‌بارمصرف را از فایل روی سرور بردارید: `/opt/vahid-vpn-panel/install-token.txt`
   (فقط روی سرور است؛ با SFTP بردارید و در چت نفرستید.)
4. باز کنید: `https://panel.vahidgheiby.cv/install`
5. کد نصب را وارد کنید و **نام کاربری و رمز مدیر را خودتان انتخاب کنید** و آدرس کانال را تأیید کنید.
6. بعد از نصب موفق، کد خودکار پاک می‌شود و صفحه نصب دیگر باز نمی‌شود.

کد نصب فقط برای این است که کسی دیگری قبل از شما مدیر نشود.
تا قبل از نصب، ثبت‌نام/ورود کاربران اپ هم بسته است.

## بعد از نصب
- پنل مدیر: `https://panel.vahidgheiby.cv/`
- صفحه دانلود نسخه خصوصی: `https://panel.vahidgheiby.cv/download.php`
- در پنل: ساخت/حذف کاربر، فعال/غیرفعال، لینک اشتراک Xray هر کاربر،
  آدرس کانال تلگرام داخل اپ، اطلاع‌رسانی داخل اپ، تغییر رمز مدیر.
- کاربران داخل اپ ثبت‌نام می‌کنند یا مدیر برایشان یوزر می‌سازد؛ بعد از ورود،
  اشتراک «اشتراک من» از سرور در اپ تازه می‌شود.

## API اپ
- `POST /api/register` `{username,password}` → `{token,username}`
- `POST /api/login` `{username,password}` → `{token,username}`
- `GET /api/me` با `Authorization: Bearer <token>` → `{username, subscription_url, channel_url, announcement, enabled}`
- `POST /api/logout` با Bearer → `{ok:true}`
- `GET /api/health` → `{ok:true}`

رمزها با PBKDF2-HMAC-SHA256 نمک‌دار هش می‌شوند؛ توکن‌ها هش‌شده ذخیره می‌شوند.
هیچ کانفیگ VPN در کد نیست؛ لینک اشتراک فقط همان است که مدیر برای هر کاربر وارد می‌کند.
سازنده: وحید غیبی — vahidgheiby.ir
