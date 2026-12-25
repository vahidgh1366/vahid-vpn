# Bridge VPN Vahid — Chain Proxy Xray
## وی‌پی‌ان وحید، پروکسی زنجیره‌ای ایکس‌ری

<div dir="rtl">

**نسخهٔ 0.13.1** — نقشهٔ اتصال جدید، بخش کامل اشتراک و تمدید اشتراک، پاپ‌آپ «نسخه جدید آمده» با تنظیمات به‌روزرسانی خودکار، و بهینه‌سازی مصرف پردازنده و حافظه. در همهٔ پلتفرم‌ها: اندروید (گوشی، تبلت و تلویزیون)، ویندوز و لینوکس.

### دانلود
- **اندروید** گوشی، تبلت و Android TV: فایل **universal** (همهٔ دستگاه‌ها)، **arm64-v8a (V8)** گوشی‌های جدید ۶۴ بیتی و **armeabi-v7a (V7)** گوشی‌های قدیمی‌تر ۳۲ بیتی.
- **ویندوز** ۶۴ و ۳۲ بیتی: نصاب‌های windows-x64 و windows-x86.
- **لینوکس** x86_64: فایل `.deb` برای Ubuntu/Debian، فایل `.rpm` برای Fedora/RHEL، پکیج Arch ‏`.pkg.tar.zst`، فایل AppImage و نسخهٔ portable ‏`.tar.gz`.
- **مک و آیفون:** در این نسخه هم پکیج آماده نیست و هیچ IPA یا DMG جعلی یا بدون امضایی ساخته نشده است؛ بستهٔ تحویل به Developer اپل (iOS/macOS) برای 0.13.1 به‌روز شده و جداگانه در اختیار مالک است.
- راهنمای فارسی اندروید و آیکن برنامه همراه فایل‌هاست؛ درستی دانلود را با `SHA256SUMS.txt` بررسی کنید.
- کانال‌ها: [اینترنت برای همه یا هیچ‌کس — @no_filterinternet](https://t.me/no_filterinternet) و [سیگنال و رمز ارز رایگان — @fcsignal_crypto](https://t.me/fcsignal_crypto)
- سازنده: وحید

نصاب ویندوز امضای دیجیتال ندارد و SmartScreen ممکن است هشدار بدهد. APK را کامل دانلود کنید؛ دانلود ناقص ممکن است «package appears to be invalid» نشان بدهد.

> ✅ **اندروید — ارتقای آسان از 0.13.0:** امضای 0.13.1 با 0.13.0 یکی است؛ نسخهٔ جدید مستقیم روی نسخهٔ قبلی نصب می‌شود و کانفیگ‌ها، اشتراک و حساب شما حفظ می‌شود — حذف نسخهٔ قبلی لازم نیست. (ارتقا از 0.12.9 و قدیمی‌تر: اول از کانفیگ‌ها پشتیبان بگیرید، نسخهٔ قبلی را حذف کنید، بعد نصب کنید.)

### 🗺️ نقشهٔ اتصال جدید (همهٔ پلتفرم‌ها)
- نقشهٔ جهان تازه با نمای ماهواره‌ای و چراغ‌های شهرها؛ مسیر اتصال به‌صورت زنده و متحرک از دستگاه شما (مبدأ) تا سرور خروجی کشیده می‌شود.
- کشور مبدأ و کشور خروجی روی نقشه برجسته می‌شوند و پرچم دستگاه شما و پرچم سرور کنار نقطه‌های مسیر دیده می‌شود.
- نوار «تونل رمزنگاری‌شده» زیر نقشه هنگام اتصال سبز و چشمک‌زن است؛ کشور و شهر خروجی، آی‌پی خروجی، پینگ زنده، سرعت دانلود/آپلود و مصرف همان‌جا زیر نقشه نمایش داده می‌شود.
- همین نقشه با همین طراحی در اندروید، ویندوز و لینوکس هست.

![نقشهٔ اتصال جدید در اندروید](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/android-map-0.13.1.jpg)

![نقشهٔ اتصال در ویندوز و لینوکس](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/desktop-map-0.13.1.jpg)

### 👤 بخش اشتراک و تمدید اشتراک (همهٔ پلتفرم‌ها)
- در **حساب کاربری ← «اشتراک من»** وضعیت اشتراک کامل دیده می‌شود: فعال/منقضی، **تاریخ شروع، تاریخ انقضا، مدت اشتراک (پلن چندروزه) و زمان باقی‌مانده**.
- **حجم دانلود** هم کامل نمایش داده می‌شود: حجم مصرف‌شده، حجم کل اشتراک و حجم باقی‌مانده، با نوار پیشرفت مصرف.
- دکمهٔ **«تمدید اشتراک»**: درخواست تمدید از داخل برنامه برای مدیر ارسال می‌شود؛ حتی قبل از تمام شدن اشتراک هم می‌توانید درخواست بدهید و دورهٔ جدید بعد از تأیید مدیر اضافه می‌شود.
- در پنل مدیریت، درخواست‌های تمدید فهرست می‌شوند و مدیر هر درخواست را **تأیید یا رد** می‌کند؛ بعد از تأیید، اشتراک کاربر تمدید و در برنامه به‌روز می‌شود. تا قبل از تأیید مدیر، تمدید فعال نمی‌شود.
- اگر مدیر برای حساب شما لینک اشتراک Xray تنظیم کرده باشد، گروه «اشتراک من» خودکار در برنامه اضافه می‌شود.

![بخش اشتراک من و دکمهٔ تمدید اشتراک](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/desktop-subscription-0.13.1.png)

### 🔄 پاپ‌آپ «نسخه جدید آمده» و تنظیمات به‌روزرسانی
- وقتی نسخهٔ جدید منتشر شود، پاپ‌آپ **«نسخه جدید آمده»** با شمارهٔ نسخه و فهرست تغییرات نشان داده می‌شود؛ می‌توانید همان‌جا دانلود و به‌روزرسانی کنید، «بعداً» را بزنید یا همان نسخه را رد کنید. هیچ به‌روزرسانی‌ای اجباری نیست.
- در **تنظیمات ← به‌روزرسانی** این گزینه‌ها هست و انتخاب شما ذخیره می‌شود:
  - **بررسی خودکار به‌روزرسانی** — هنگام اجرای برنامه و به‌صورت دوره‌ای نسخهٔ جدید بررسی می‌شود؛ دکمهٔ دستی «بررسی به‌روزرسانی» همیشه کار می‌کند.
  - **دانلود خودکار به‌روزرسانی** — فایل نسخهٔ جدید خودش دانلود می‌شود و **نوار پیشرفت** درصد دانلود را نشان می‌دهد؛ بستن پاپ‌آپ دانلود را متوقف نمی‌کند.
  - **دانلود خودکار فقط روی اتصال غیرحجمی (فقط Wi-Fi)** — روی اینترنت حجمی دانلود خودکار انجام نمی‌شود تا حجم شما مصرف نشود؛ دانلود دستی همیشه ممکن است. (در اندروید: فقط Wi-Fi؛ در ویندوز/لینوکس: اتصال غیرحجمی/نامحدود.)
  - **بعد از دانلود** — «اول از من بپرس» (پیام نصب نشان داده می‌شود) یا نصب خودکار؛ در لینوکس نصب‌کننده هنوز رمزتان را می‌خواهد.
- سرورها، کانفیگ‌ها و تنظیمات شما هنگام به‌روزرسانی حفظ می‌شود.

![پاپ‌آپ نسخه جدید آمده](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/desktop-update-popup-0.13.1.png)

![تنظیمات به‌روزرسانی خودکار](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/desktop-update-settings-0.13.1.png)

### ⚡ بهینه‌سازی و کارایی بهتر
- انیمیشن نقشه و مسیر فقط وقتی وصل هستید اجرا می‌شود؛ در حالت قطع، برنامه سبک می‌ماند.
- مصرف پردازنده (CPU) و حافظه (RAM) کمتر شد؛ برنامه در پس‌زمینه و هنگام اتصال روان‌تر کار می‌کند و باتری گوشی کمتر مصرف می‌شود.

### 🔤 فونت فارسی و رابط
- فونت فارسی **Yekan Bakh FaNum** در نسخهٔ اندروید هم در کل رابط اعمال شد؛ اعداد و متن فارسی درست و خوانا نمایش داده می‌شوند. (ویندوز و لینوکس از قبل همین فونت را داشتند.)
- کانال‌ها در برنامه: [اینترنت برای همه یا هیچ‌کس](https://t.me/no_filterinternet) و [سیگنال و رمز ارز رایگان](https://t.me/fcsignal_crypto)؛ سازنده: وحید.

### همهٔ پلتفرم‌های این نسخه
Android گوشی/تبلت/تلویزیون (universal + arm64-v8a + armeabi-v7a) • Windows x64 • Windows x86 (۳۲ بیتی) • Linux ‏`.deb` • Linux ‏`.rpm` • Arch ‏`.pkg.tar.zst` • AppImage • portable ‏`.tar.gz` • راهنمای فارسی • آیکن • `SHA256SUMS.txt`

### محدودیت‌های صادقانه
- **مک و آیفون:** پکیج آماده نیست (دلیلش در بخش دانلود گفته شد)؛ بستهٔ تحویل Developer برای 0.13.1 به‌روز است.
- **Shifter Web Proxy** فقط پروکسی داخل تب مرورگر است، نه VPN سیستمی؛ **Residential** بدون حساب و مشخصات Residential خودتان در Shifter وصل نمی‌شود و هیچ اعتبار آماده‌ای داخل برنامه نیست.
- **ویندوز ۳۲ بیتی:** برای Aether/Psiphon، هستهٔ Fox و رلهٔ گوگل هستهٔ رسمی ۳۲ بیتی نیست و در بیلد x86 غایب‌اند؛ برای آن‌ها بیلد ۶۴ بیتی را بگیرید.
- بعضی حالت‌های Aether به اپراتور و شبکه بستگی دارند و فقط روی گوشی و خط واقعی ثابت می‌شوند.

### منابع و اعتبار پروژه‌های پایه
- PattNG: https://github.com/patterniha/PattNG (patterniha)
- Decoy222: @parsa222
- Bridge-Android: https://github.com/m4hdisa/Bridge-Android
- Bridge-app: https://github.com/m4hdisa/Bridge-app

سورس برنامه (اندروید + دسکتاپ) در همین ریپوزیتوری با لایسنس GPL-3.0-or-later عمومی است. پنل مدیریت سرور، نصاب آن، صفحهٔ دانلود و کانفیگ‌های خصوصی جدا هستند و داخل ریپو نیستند؛ هیچ کانفیگ شخصی یا سابسکریپشنی داخل برنامه هاردکد نیست.

</div>

---

**v0.13.1** — new connection map, full subscription section with renewal requests, «new version available» update popup with auto-update settings, and CPU/RAM optimisation. Android (phone/tablet/TV), Windows and Linux.

### Downloads
- Android universal, arm64-v8a (V8) and armeabi-v7a (V7) APKs; Windows x64 and x86 installers; Linux x86_64 `.deb`, `.rpm`, Arch `.pkg.tar.zst`, AppImage and portable `.tar.gz`; Persian guide, icon and `SHA256SUMS.txt`.
- macOS / iPhone: still no ready package and no fake IPA/DMG; the Apple developer handoff was updated to 0.13.1 and is held separately by the maintainer.
- Channels: [@no_filterinternet](https://t.me/no_filterinternet) (VPN) and [@fcsignal_crypto](https://t.me/fcsignal_crypto) (signals). Creator: Vahid.
- The Windows installer is unsigned, so SmartScreen may warn. Verify downloads with `SHA256SUMS.txt`.

> ✅ **Android upgrade from 0.13.0:** same signing key — 0.13.1 installs directly over 0.13.0 and keeps your configs, subscription and account. (From 0.12.9 or older: back up configs, uninstall, then install.)

### New connection map (all platforms)
Satellite/city-lights world map with a live animated route from your device (origin) to the exit server, origin/exit country highlights, device and server flags, and a green blinking encrypted-tunnel bar under the map. Exit country/city/IP, live ping, up/down speed and usage are shown under the map — same design on Android, Windows and Linux.

### Subscription and renewal (all platforms)
«My subscription» now shows status, start date, expiry date, plan duration, remaining time, and download volume used / total / remaining with a usage bar. The **Renew subscription** button sends a renewal request to the admin; in the panel the admin approves or rejects each request, and the new period is added only after approval.

### Update popup and auto-update settings
A «new version available» popup shows the version and what's new — update now, later, or skip that version; never forced. Settings → Update: auto-check, auto-download with progress, Wi-Fi-only / unmetered-only auto-download, and install prompt or automatic install after download. Servers and settings are kept.

### Performance and font
Map/route animation runs only while connected; lower CPU and RAM use. Yekan Bakh FaNum Persian font now across the Android UI too (desktop already had it).

### Honest gaps
No macOS/iOS package (see Downloads). Shifter Web Proxy is a browser-tab proxy only, not a system VPN; Residential needs your own Shifter Residential account/credentials. Windows 32-bit lacks official ia32 cores for Aether/Psiphon, the Fox core and the Google relay — use the 64-bit build for them.

### Sources / credits
PattNG (patterniha), Decoy222 (@parsa222), Bridge-Android and Bridge-app (m4hdisa). App source is public in this repository under GPL-3.0-or-later; the server panel, its installer, the download page and private configs are separate and not included.
