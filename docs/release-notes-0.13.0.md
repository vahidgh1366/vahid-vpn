# Bridge VPN Vahid — Chain Proxy Xray
## وی‌پی‌ان وحید، پروکسی زنجیره‌ای ایکس‌ری

<div dir="rtl">

**نسخهٔ 0.13.0** — همهٔ تغییرات از نسخهٔ 0.12.9 تا امروز، در یک نسخه.

### دانلود
- اندروید گوشی، تبلت و تلویزیون: فایل‌های universal و arm64-v8a (V8) و armeabi-v7a (V7).
- ویندوز ۶۴ و ۳۲ بیتی و لینوکس x86_64: نصاب ویندوز x64 و x86، ‏`.deb` برای Ubuntu/Debian، ‏`.rpm` برای Fedora/RHEL، پکیج Arch ‏`.pkg.tar.zst`، ‏AppImage و نسخهٔ portable ‏`.tar.gz`.
- مک و آیفون: **در این نسخه هم پکیج آماده نیست** — بخش «محدودیت‌های صادقانه» را ببینید؛ هیچ IPA یا DMG جعلی یا بدون امضایی ساخته نشده است. بستهٔ تحویل به Developer اپل (iOS/macOS) برای همین نسخه به‌روز شده و جداگانه در اختیار مالک است.
- کانال‌ها: [اینترنت برای همه یا هیچکس — @no_filterinternet](https://t.me/no_filterinternet) (کانال VPN) و [سیگنال و رمز ارز رایگان — @fcsignal_crypto](https://t.me/fcsignal_crypto)
- سازنده: وحید غیبی — https://vahidgheiby.ir

نصاب ویندوز امضای دیجیتال ندارد و SmartScreen ممکن است هشدار بدهد. APK را کامل دانلود کن؛ دانلود ناقص ممکن است «package appears to be invalid» نشان بدهد. فایل‌ها را با `SHA256SUMS.txt` بررسی کن.

> ⚠️ **اندروید — مهم، قبل از نصب بخوان:** امضای (signing key) نسخهٔ اندروید 0.13.0 نسبت به 0.12.9 عوض شده است، پس **روی نسخهٔ قبلی نصب نمی‌شود** و اندروید خطای ناهماهنگی امضا می‌دهد. اول داخل برنامهٔ فعلی از کانفیگ‌ها و اشتراک‌هایت **خروجی/پشتیبان (backup/export) بگیر**، بعد نسخهٔ قبلی را **حذف (uninstall) کن**، سپس 0.13.0 را نصب و پشتیبان را برگردان و با حساب کاربری‌ات دوباره وارد شو. بدون پشتیبان، کانفیگ‌های دستی بعد از حذف از دست می‌روند. (ویندوز/لینوکس این محدودیت را ندارند.)

### اصلاح اتصال Aether و Proxy Chain
- **اتصال Aether (Free WARP) و زنجیره (Chain) اصلاح و پایدار شد:** اتصال تکی Aether، اتصال تکی Free WARP و حالت زنجیره‌ای (اول سرویس رایگان، بعد کانفیگ شخصی شما؛ آی‌پی خروجی همان آی‌پی سرور شما) دوباره بررسی و اصلاح شدند. اگر تیک زنجیره خاموش باشد، اتصال تکی است و اگر روشن باشد، کانفیگ شخصی از داخل سرویس رایگان رد می‌شود.
- همان سه کانفیگ پیش‌فرض Aether نسخهٔ 0.12.9 سر جایشان هستند (Aether (wifi) و Ather/Mobile و Masque -> Psiphon king)؛ کانفیگ دستی و اشتراک شما دست نمی‌خورد و پیش‌فرض حذف‌شده برنمی‌گردد.
- نتیجهٔ هر اتصال فقط بعد از یک درخواست واقعی از داخل تونل «متصل» نشان داده می‌شود، نه صرفاً با بالا آمدن پروسه.

### هسته‌ها به‌روز شدند
- **Xray-core دسکتاپ به نسخهٔ v26.12.22** به‌روز شد؛ **Xray اندروید v26.10.21** است (هستهٔ رسمی اندروید همراه برنامه؛ با دسکتاپ یکی نیست).
- امکانات و قالب لینک‌ها با **PattNG v2.4.7-P85** هماهنگ شد.
- بقیهٔ هسته‌ها (sing-box، ‏Aether/Psiphon، ‏Tor و هستهٔ Firefox VPN) با همان نسخه‌های رسمی همراه برنامه هستند؛ نسخه و منبع دقیق هر هسته در بخش Licenses داخل برنامه و اسکریپت‌های fetch سورس عمومی هست.

### Shifter — تب و سرویس جدید (با محدودیت‌های شفاف)
- **تب Shifter** به برنامه اضافه شد و Shifter مثل بقیهٔ سرویس‌ها **قابل انتخاب** است و از دکمهٔ اصلی اتصال استفاده می‌کند.
- **Web Proxy رایگان Shifter:** بدون حساب کاربری کار می‌کند، ولی فقط یک **پروکسی داخل تب مرورگر** است؛ VPN سیستمی نیست، ترافیک بقیهٔ برنامه‌ها را رد نمی‌کند و جای اتصال اصلی برنامه را نمی‌گیرد. این را شفاف می‌گوییم تا کسی به اشتباه فکر نکند کل گوشی/کامپیوترش از Shifter رد می‌شود.
- **کارت Residential (مسکونی):** برای خروجی Residential باید **حساب و مشخصات Residential خودتان در Shifter** را وارد کنید (پلن پولی Shifter). هیچ مشخصات یا اعتبار آماده‌ای داخل برنامه نیست و بدون آن، این بخش وصل نمی‌شود؛ برنامه این را همان‌جا می‌گوید و اتصال صوری نشان نمی‌دهد.
- پس خلاصه: Web Proxy = رایگان و بدون حساب، فقط مرورگر؛ Residential = نیازمند حساب/پلن خودتان، خروجی مسکونی واقعی.

### دسکتاپ (ویندوز و لینوکس) — رابط موبایل، نقشه و امکانات جدید
- **رابط کاربری جدید هم‌شکل نسخهٔ موبایل:** چیدمان، بخش‌ها و رفتار دسکتاپ با اندروید یکی شد؛ سرویس عمومی، اشتراک و کانفیگ دستی Xray از هم جدا و مشخص‌اند و Aether زیر بخش Xray قرار گرفت.
- **نقشهٔ متحرک (کره/نقشهٔ جهان)** مثل موبایل به دسکتاپ آمد؛ کشور مبدأ اتصال روی نقشه با رنگ مشخص می‌شود و رنگ مبدأ از کشور خروجی جداست.
- **تم روشن / تیره / سیستمی (Light / Dark / System)** اضافه شد و انتخاب شما ذخیره می‌شود.
- **آیکن سینی سیستم (Tray):** برنامه در سینی می‌نشیند، از همان‌جا می‌شود وضعیت را دید و وصل/قطع کرد؛ بستن پنجره برنامه را نمی‌کشد.
- **به‌روزرسانی داخل برنامه:** نسخهٔ جدید از GitHub Releases بررسی و داخل خود برنامه دانلود و نصب می‌شود.
- **اجرای خودکار هنگام روشن شدن سیستم** به‌صورت پیش‌فرض **خاموش** است و فقط اگر خودتان روشنش کنید فعال می‌شود.
- **اسکرول اصلاح شد:** اسکرول صفحه‌ها و لیست‌ها روان شد و دیگر گیر/پرش ندارد؛ با تغییر اندازهٔ پنجره هم نقشه و چیدمان به‌هم نمی‌ریزد و تار نمی‌شود.
- **کشور مبدأ (Origin)** درست تشخیص و نمایش داده می‌شود.
- **آیکن برنامه** در همه‌جا (فایل نصاب، پنجره، سینی سیستم و میان‌برها) یکی و درست شد.
- **بهینه‌سازی مصرف CPU:** مصرف پردازنده در حالت وصل و در پس‌زمینه کمتر شد.
- فونت فارسی درست (Yekan Bakh) در کل رابط دسکتاپ و پنل اعمال شد.
- **ویندوز ۳۲ بیتی (x86)** مثل قبل هست؛ محدودیتش همان است: برای Aether/Psiphon، هستهٔ Fox و رلهٔ گوگل هستهٔ رسمی ۳۲ بیتی نیست و در بیلد ۳۲ بیتی غایب‌اند و برنامه همین را می‌گوید. برای آن‌ها بیلد ۶۴ بیتی را بگیرید.

### اندروید — رابط جدید، تم، تست سرعت و Web Proxy
- **رابط کاربری جدید** با نقشهٔ متحرک و دکمهٔ اصلی اتصال؛ Shifter از بین سرویس‌ها قابل انتخاب است (بخش Shifter بالا را ببینید).
- **تم روشن / تیره / سیستمی** اضافه شد و انتخاب شما ذخیره می‌شود.
- **تست سرعت اصلاح شد:** پینگ، دانلود و آپلود دوباره درست اندازه‌گیری و نمایش داده می‌شوند.
- **Web Proxy** داخل برنامه در دسترس است؛ همان محدودیت بالا را دارد: فقط تب مرورگر، نه VPN کل گوشی.
- پاپ‌آپ اولین نصب حالا هر دو کانال را نشان می‌دهد: @no_filterinternet و @fcsignal_crypto.
- فونت فارسی درست در کل رابط اعمال شد؛ آیکن V بال‌دار در برنامه، اعلان و تنظیمات سریع سر جایش است.

### کانال‌ها
- کانال VPN: [@no_filterinternet](https://t.me/no_filterinternet) — «اینترنت برای همه یا هیچکس»؛ اطلاع‌رسانی نسخه‌ها و آموزش‌ها اینجاست.
- کانال سیگنال: [@fcsignal_crypto](https://t.me/fcsignal_crypto) — «سیگنال و رمز ارز رایگان».

### متن‌باز
سورس برنامه (اندروید + دسکتاپ) در همین ریپوزیتوری با لایسنس GPL-3.0-or-later عمومی است. پنل مدیریت/فروش سرور، نصاب/ویزارد آن، صفحهٔ دانلود و کانفیگ‌های خصوصی جدا هستند و داخل ریپو نیستند؛ بیلد عمومی با `panel.example.com` و بدون هویت پروفایل کار می‌کند (مقدار واقعی فقط زمان بیلد توسط نگهدارنده/خودمیزبان تزریق می‌شود). پنل جداگانه و با شخصی‌سازی عرضه می‌شود: https://vahidgheiby.ir یا تلگرام [@Fcsignal_airdrop](https://t.me/Fcsignal_airdrop)

### محدودیت‌های صادقانه
- **امضای اندروید عوض شده است:** 0.13.0 روی 0.12.9 نصب نمی‌شود؛ اول پشتیبان کانفیگ/اشتراک بگیر، نسخهٔ قبلی را حذف کن، بعد نصب کن (بالا توضیح داده شد).
- **Shifter Web Proxy** فقط پروکسی تب مرورگر است، نه VPN سیستمی؛ **Residential** بدون حساب و مشخصات Residential خودتان در Shifter وصل نمی‌شود و هیچ اعتبار آماده‌ای داخل برنامه نیست.
- **Decoy222:** مقدار dialMode حفظ می‌شود و اعتبارش با @parsa222 است، ولی هسته‌های رسمی Xray/Aether همراه برنامه موتور Decoy222 را ندارند و ممکن است نادیده گرفته شود؛ فعال بودنش ادعا نمی‌شود.
- **فینگرپرینت‌ها:** Chrome و Chrome-PQ در هستهٔ Aether همراه برنامه خودشان اجرا می‌شوند. بقیهٔ مقدارها عیناً در پروفایل حفظ و با هشدار نشان داده می‌شوند، ولی فعلاً با Chrome اجرا می‌شوند.
- بعضی حالت‌های Aether به اپراتور و شبکه بستگی دارند و فقط روی گوشی و خط واقعی ثابت می‌شوند.
- **مک:** در این نسخه پکیجی نیست. بیلد macOS هسته‌های همراه برنامه اینجا نیست و مک برای امضا/نوتارایز و بررسی در دسترس نیست؛ پکیج Electron با هستهٔ لینوکسی روی مک اجرا نمی‌شود، برای همین چیزی منتشر نشد. دستور ساخت مک برای Developer آماده است.
- **آیفون/iOS:** در این نسخه IPA یا TestFlight نیست. به مک با Xcode، حساب پولی Apple Developer با تأیید entitlement شبکه و هستهٔ iOS نیاز دارد و زیرپروسه‌های Xray/Aether روی iOS اجرا نمی‌شوند. اسکفولد آمادهٔ امضا (XcodeGen، ‏entitlements، چک‌لیست اپ‌استور) برای نسخهٔ 0.13.0 به‌روز شده تا با فراهم‌شدن آن‌ها بازنویسی لازم نباشد.

### منابع و اعتبار پروژه‌های پایه
- PattNG: https://github.com/patterniha/PattNG (patterniha)
- Decoy222: @parsa222
- Bridge-Android: https://github.com/m4hdisa/Bridge-Android
- Bridge-app: https://github.com/m4hdisa/Bridge-app

</div>

---

**v0.13.0** — everything since v0.12.9, in one release.

### Downloads
- Android phone, tablet and Android TV: universal, arm64-v8a (V8) and armeabi-v7a (V7) APKs.
- Windows x64 and x86 (32-bit) installers; Linux x86_64 `.deb`, `.rpm`, Arch `.pkg.tar.zst`, AppImage and portable `.tar.gz`.
- macOS / iPhone: **still no ready package** — see “Honest gaps”. No fake or unsigned IPA/DMG was made; the Apple developer handoff package was updated to 0.13.0 and is held separately by the maintainer.
- Channels: [@no_filterinternet](https://t.me/no_filterinternet) (VPN channel) and [@fcsignal_crypto](https://t.me/fcsignal_crypto) (signals).
- Creator: Vahid Gheiby — https://vahidgheiby.ir

The Windows installer is unsigned, so SmartScreen may warn. Download APKs completely; an incomplete download can show “package appears to be invalid”. Verify downloads with `SHA256SUMS.txt`.

> ⚠️ **Android — read before installing:** the Android signing key changed in 0.13.0 versus 0.12.9, so it **does not install over the previous version** (Android will report a signature mismatch). First **export/back up your configs and subscriptions** in the current app, then **uninstall the previous version**, install 0.13.0, restore the backup and sign in again. Without a backup, manual configs are lost on uninstall. (Windows/Linux are not affected.)

### Aether and Proxy Chain fixed
- Aether (Free WARP) single connect and Proxy Chain mode (free service first, then your personal config; exit IP is your server's) were re-checked and fixed. Chain tick off = single connect; on = your config runs through the free service.
- The same three default Aether profiles from 0.12.9 remain; manual/subscription configs are untouched and a deleted default never returns.
- “Connected” is shown only after a real request has left through the tunnel.

### Cores updated
- **Xray-core v26.12.22 on desktop**; **Android Xray is v26.10.21** (the bundled official Android core; not the same version as desktop).
- Feature set and link formats aligned with **PattNG v2.4.7-P85**.

### Shifter — new tab and service (honest limits)
- A **Shifter tab** was added; Shifter is selectable like the other services and uses the main connect button.
- **Free Shifter Web Proxy:** works with no account, but it is only a **browser-tab proxy** — not a system VPN, it does not carry other apps' traffic and does not replace the app's main connection.
- **Residential card:** needs **your own Shifter Residential account/credentials** (paid Shifter plan). No ready-made credentials are bundled; without them this part does not connect and the app says so instead of faking a connection.

### Desktop (Windows/Linux)
- New UI mirroring mobile (public services, subscription and manual Xray configs separated; Aether under Xray), animated world map/globe with the origin country coloured separately from the exit country.
- **Light / Dark / System theme**, saved.
- **System tray** icon with status and connect/disconnect; closing the window does not kill the app.
- **In-app update** from GitHub Releases.
- Auto-start on boot is **off by default**.
- Scrolling fixed (smooth, no sticking/jumping); resizing the window no longer breaks or blurs the map/layout.
- Origin country detected and shown correctly; app icon consistent everywhere (installer, window, tray, shortcuts).
- **CPU optimisation:** lower processor use while connected and in the background.
- Proper embedded Persian font (Yekan Bakh) across the desktop UI and panel.
- Windows 32-bit (x86) remains, with the same honest limit: no official ia32 cores for Aether/Psiphon, the Fox core or the Google relay, so they are absent there and the app says so. Use the 64-bit build for them.

### Android
- New UI with animated map and main connect button; Shifter selectable among the services.
- **Light / Dark / System theme**, saved.
- **Speed test fixed** (ping/download/upload measured and shown correctly again).
- **Web Proxy** available in-app, with the same limit: browser tab only, not a whole-phone VPN.
- First-install popup now shows both channels: @no_filterinternet and @fcsignal_crypto.
- Proper Persian font throughout; winged-V icon in app, notification and quick settings.

### Channels
- VPN channel: [@no_filterinternet](https://t.me/no_filterinternet)
- Signals channel: [@fcsignal_crypto](https://t.me/fcsignal_crypto)

### Open source
App source (Android + desktop) is public in this repository under GPL-3.0-or-later. The server/sales panel, its installer/wizard, the download page and private configs are separate and not included; public builds use `panel.example.com` and no profile identity (build-time injection for maintainer/self-hoster builds). The panel is available separately with customization via https://vahidgheiby.ir/ or Telegram [@Fcsignal_airdrop](https://t.me/Fcsignal_airdrop).

### Honest gaps
- **Android signing key changed:** 0.13.0 does not install over 0.12.9; back up configs/subscriptions, uninstall the old version, then install (see above).
- Shifter Web Proxy is a browser-tab proxy only, not a system VPN; Residential does not connect without your own Shifter Residential account/credentials and none are bundled.
- **Decoy222:** the dialMode value is preserved and credited to @parsa222, but the bundled official Xray/Aether cores do not include the Decoy222 engine, so it may be ignored; it is not claimed active.
- **Fingerprints:** Chrome and Chrome-PQ run as themselves in the bundled Aether core. Other values are preserved verbatim and shown with a warning, but currently run as Chrome.
- Some Aether modes depend on the operator/network and can only be proven on a real phone/line.
- **macOS:** no package in this release (no darwin cores here, no Mac to sign/notarize/verify; an Electron package carrying Linux cores would not run). macOS build instructions for a developer are ready.
- **iPhone/iOS:** no IPA/TestFlight in this release. It needs a Mac with Xcode, a paid Apple Developer account with NetworkExtension entitlement approval, and an iOS arm64 core; Xray/Aether subprocesses cannot run on iOS. The signable-ready scaffold (XcodeGen, entitlements, App Store checklist) was updated to 0.13.0.

### Sources / credits
- PattNG: https://github.com/patterniha/PattNG (patterniha)
- Decoy222: @parsa222
- Bridge-Android: https://github.com/m4hdisa/Bridge-Android
- Bridge-app: https://github.com/m4hdisa/Bridge-app
