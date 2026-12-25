# Bridge VPN Vahid — Chain Proxy Xray
## وی‌پی‌ان وحید، پروکسی زنجیره‌ای ایکس‌ری

<div dir="rtl">

**نسخهٔ 0.13.2** — نسخهٔ اصلاحی: رفع خطای خروج AETHER ‏(exit 1) با پاک‌سازی خودکار کش قدیمی، اصلاح پیش‌فرض زنجیره (Proxy Chain) و تلاش مجدد خودکار هنگام اتصال. در همهٔ پلتفرم‌ها: اندروید (گوشی، تبلت و تلویزیون)، ویندوز و لینوکس.

### دلیل این به‌روزرسانی
- **رفع خطای AETHER ‏(exit 1):** در بعضی دستگاه‌ها کش قدیمی AETHER باعث می‌شد هسته با خطای exit 1 بسته شود و اتصال برقرار نشود. در 0.13.2 برنامه کش قدیمی/خراب را خودش شناسایی و پاک می‌کند و دوباره تلاش می‌کند؛ نیازی به پاک‌کردن دستی داده‌های برنامه نیست.
- **اصلاح پیش‌فرض زنجیره:** پیش‌فرض Proxy Chain اصلاح شد تا اتصال زنجیره‌ای (اول سرویس رایگان، بعد کانفیگ شخصی) با تنظیم درست شروع شود.
- **تلاش مجدد خودکار:** اگر تلاش اول اتصال ناموفق باشد، برنامه خودش دوباره تلاش می‌کند و لازم نیست کاربر دستی قطع و وصل کند.

### دانلود
- **اندروید** گوشی، تبلت و Android TV: فایل **universal** (همهٔ دستگاه‌ها)، **arm64-v8a (V8)** گوشی‌های جدید ۶۴ بیتی و **armeabi-v7a (V7)** گوشی‌های قدیمی‌تر ۳۲ بیتی.
- **ویندوز** ۶۴ و ۳۲ بیتی: نصاب‌های windows-x64 و windows-x86.
- **لینوکس** x86_64: فایل `.deb` برای Ubuntu/Debian، فایل `.rpm` برای Fedora/RHEL، پکیج Arch ‏`.pkg.tar.zst`، فایل AppImage و نسخهٔ portable ‏`.tar.gz`.
- **مک و آیفون:** در این نسخه هم پکیج آماده نیست و هیچ IPA یا DMG جعلی یا بدون امضایی ساخته نشده است؛ بستهٔ تحویل به Developer اپل (iOS/macOS) جداگانه در اختیار مالک است.
- راهنمای فارسی اندروید و آیکن برنامه همراه فایل‌هاست؛ درستی دانلود را با `SHA256SUMS.txt` بررسی کنید.
- کانال‌ها: [اینترنت برای همه یا هیچ‌کس — @no_filterinternet](https://t.me/no_filterinternet) و [سیگنال و رمز ارز رایگان — @fcsignal_crypto](https://t.me/fcsignal_crypto)
- سازنده: وحید

نصاب ویندوز امضای دیجیتال ندارد و SmartScreen ممکن است هشدار بدهد. APK را کامل دانلود کنید؛ دانلود ناقص ممکن است «package appears to be invalid» نشان بدهد.

> ✅ **اندروید — ارتقای آسان از 0.13.1:** امضای 0.13.2 با 0.13.1 یکی است؛ نسخهٔ جدید مستقیم روی نسخهٔ قبلی نصب می‌شود و کانفیگ‌ها، اشتراک و حساب شما حفظ می‌شود — حذف نسخهٔ قبلی لازم نیست. (ارتقا از 0.12.9 و قدیمی‌تر: اول از کانفیگ‌ها پشتیبان بگیرید، نسخهٔ قبلی را حذف کنید، بعد نصب کنید.)

### امکانات نسخهٔ قبل (0.13.1) که در 0.13.2 هم هست
- نقشهٔ اتصال جدید با مسیر زنده از دستگاه تا سرور خروجی، پرچم‌ها و نوار «تونل رمزنگاری‌شده»؛ کشور/شهر خروجی، آی‌پی خروجی، پینگ زنده و سرعت زیر نقشه.
- بخش کامل «اشتراک من» (شروع/انقضا/مدت/باقی‌مانده و حجم مصرف‌شده/کل/باقی‌مانده) با دکمهٔ «تمدید اشتراک» و تأیید مدیر در پنل.
- پاپ‌آپ «نسخه جدید آمده» با تنظیمات بررسی/دانلود خودکار و فقط Wi-Fi (اتصال غیرحجمی) و نوار پیشرفت دانلود.
- بهینه‌سازی مصرف پردازنده و حافظه و فونت Yekan Bakh FaNum در کل رابط.

![نقشهٔ اتصال در اندروید](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/android-map-0.13.1.jpg)

![نقشهٔ اتصال در ویندوز و لینوکس](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/desktop-map-0.13.1.jpg)

![بخش اشتراک من و دکمهٔ تمدید اشتراک](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/desktop-subscription-0.13.1.png)

![پاپ‌آپ نسخه جدید آمده](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/desktop-update-popup-0.13.1.png)

![تنظیمات به‌روزرسانی خودکار](https://raw.githubusercontent.com/vahidgh1366/vahid-vpn/main/docs/screenshots-0.13.1/desktop-update-settings-0.13.1.png)

### همهٔ پلتفرم‌های این نسخه
Android گوشی/تبلت/تلویزیون (universal + arm64-v8a + armeabi-v7a) • Windows x64 • Windows x86 (۳۲ بیتی) • Linux ‏`.deb` • Linux ‏`.rpm` • Arch ‏`.pkg.tar.zst` • AppImage • portable ‏`.tar.gz` • راهنمای فارسی • آیکن • `SHA256SUMS.txt`

### محدودیت‌های صادقانه
- **مک و آیفون:** پکیج آماده نیست (دلیلش در بخش دانلود گفته شد).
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

**v0.13.2** — fix release: AETHER exit-1 failure from a stale cache is now auto-cleaned, the Proxy Chain default is fixed, and connection retry is automatic. Android (phone/tablet/TV), Windows and Linux.

### Why this update
- **AETHER exit 1 fixed:** a stale AETHER cache could make the core exit with code 1 and block connection. 0.13.2 detects and clears the stale/broken cache itself and retries — no manual app-data wipe needed.
- **Chain default fixed:** the Proxy Chain default now starts with the correct setting (free service first, then your own config).
- **Automatic retry:** if the first connection attempt fails, the app retries on its own.

### Downloads
- Android universal, arm64-v8a (V8) and armeabi-v7a (V7) APKs; Windows x64 and x86 installers; Linux x86_64 `.deb`, `.rpm`, Arch `.pkg.tar.zst`, AppImage and portable `.tar.gz`; Persian guide, icon and `SHA256SUMS.txt`.
- macOS / iPhone: still no ready package and no fake IPA/DMG; the Apple developer handoff is held separately by the maintainer.
- Channels: [@no_filterinternet](https://t.me/no_filterinternet) (VPN) and [@fcsignal_crypto](https://t.me/fcsignal_crypto) (signals). Creator: Vahid.
- The Windows installer is unsigned, so SmartScreen may warn. Verify downloads with `SHA256SUMS.txt`.

> ✅ **Android upgrade from 0.13.1:** same signing key — 0.13.2 installs directly over 0.13.1 and keeps your configs, subscription and account. (From 0.12.9 or older: back up configs, uninstall, then install.)

Everything from 0.13.1 is included: the new connection map, full subscription section with renewal requests, «new version available» update popup with auto-update settings, CPU/RAM optimisation and the Yekan Bakh FaNum font.

### Honest gaps
No macOS/iOS package (see Downloads). Shifter Web Proxy is a browser-tab proxy only, not a system VPN; Residential needs your own Shifter Residential account/credentials. Windows 32-bit lacks official ia32 cores for Aether/Psiphon, the Fox core and the Google relay — use the 64-bit build for them.

### Sources / credits
PattNG (patterniha), Decoy222 (@parsa222), Bridge-Android and Bridge-app (m4hdisa). App source is public in this repository under GPL-3.0-or-later; the server panel, its installer, the download page and private configs are separate and not included.
