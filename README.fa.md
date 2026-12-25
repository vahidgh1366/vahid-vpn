<div dir="rtl">

# Bridge VPN Vahid — Chain Proxy Xray

## وی‌پی‌ان وحید، پروکسی زنجیره‌ای ایکس‌ری

[English](README.md) · **فارسی**

**Vahid VPN Bridge** کلاینت متن‌باز (GPL-3.0-or-later) عبور از فیلترینگ ساختهٔ
**وحید غیبی** — [vahidgheiby.ir](https://vahidgheiby.ir) — برای **اندروید گوشی،
تبلت و تلویزیون، ویندوز ۶۴ و ۳۲ بیتی (x64/x86) و لینوکس x86_64** است. سرویس‌های رایگان
**Firefox VPN (Mozilla)، WARP/Aether، Psiphon، Tor، Opera، VeePN و VPN Gate** و
کلاینت کامل **V2Ray/Xray/sing-box** برای لینک تکی و گروه سابسکریپشن در یک برنامه
کنار هم‌اند. قابلیت اصلی **Proxy Chain** است: اول سرویس رایگان وصل می‌شود، بعد
کانفیگ شخصی از داخل آن وصل می‌شود و خروجی نهایی آی‌پی سرور شخصی است؛ اگر سرویس
اول جواب ندهد، برنامه خودش بقیه را امتحان می‌کند.

- تلگرام: [t.me/no_filterinternet](https://t.me/no_filterinternet) (کانال VPN،
  «اینترنت برای همه یا هیچکس») · [t.me/fcsignal_crypto](https://t.me/fcsignal_crypto)
  (کانال سیگنال، «سیگنال و رمز ارز رایگان»)
- یوتیوب: [Crypto Masterclass](https://www.youtube.com/@Crypto.Masterclass)
- دانلود: [GitHub Releases](https://github.com/vahidgh1366/vahid-vpn/releases/latest)
  — APKهای universal و arm64-v8a (V8) و armeabi-v7a (V7)، نصاب ویندوز x64 و
  x86 (۳۲ بیتی)، و لینوکس x86_64: ‏`.deb` برای Ubuntu/Debian، ‏`.rpm` برای
  Fedora/RHEL، پکیج Arch ‏`.pkg.tar.zst`، ‏AppImage و portable ‏`.tar.gz`،
  همراه راهنمای اندروید، آیکن و `SHA256SUMS.txt` (در مجموع ۱۳ فایل). فایل‌ها را با
  `SHA256SUMS.txt` بررسی کن و APK را کامل دانلود کن (دانلود ناقص خطای
  «package appears to be invalid» می‌دهد). نصاب ویندوز امضای دیجیتال ندارد و
  SmartScreen ممکن است هشدار بدهد.

> **مرز متن‌باز بودن:** سورس برنامه (اندروید + دسکتاپ) در همین ریپوزیتوری با
> لایسنس GPL-3.0-or-later عمومی است. **پنل مدیریت/فروش سرور، نصاب/ویزارد سرور،
> صفحهٔ دانلود، کانفیگ خصوصی، رمز و توکن عمومی نیستند** — بخش «چه چیزی در این
> ریپوزیتوری نیست» را ببین. باینری‌های ریلیز از همین سورس ساخته می‌شوند و فقط
> مقدارهای زمان بیلدِ نگه‌دارنده (آدرس پنل، هویت یک پروفایل، کلید امضا) به آن‌ها
> تزریق می‌شود؛ پیش‌فرض عمومی خنثی است (`panel.example.com` و بدون هویت).
> جزئیات: [docs/panel-integration.md](docs/panel-integration.md)

## سه حالت اتصال

۱. **سرویس رایگان مستقیم** — Firefox VPN، WARP/Aether، VeePN، Psiphon، Opera،
VPN Gate یا Tor، بدون گشتن دنبال کانفیگ. وقتی همهٔ کانفیگ‌های شخصی قطع‌اند،
حداقل اینترنت آزاد برقرار می‌ماند.

۲. **کانفیگ مستقیم** — VLESS / VMess / Trojan / Shadowsocks / Hysteria2 / TUIC /
SOCKS / HTTP / WireGuard، از لینک تکی، فایل، QR، کلیپ‌بورد یا گروه سابسکریپشن
نام‌دار. وقتی کار می‌کند سریع‌ترین حالت است.

۳. **ترکیبی (Proxy Chain)** — اول سرویسی که انتخاب کرده‌ای، بعد کانفیگ دیفالت
chain؛ خروجی آی‌پی سرور خودت است: گوشی ← سرویس اول ← کانفیگ شخصی ← اینترنت.

اگر سرویس اول وصل نشود یا وصل شود ولی کانفیگ از داخل آن جواب ندهد، برنامه خودش
سرویس‌های دیگر را یکی‌یکی امتحان می‌کند و «وصل» فقط وقتی نشان داده می‌شود که
درخواست واقعی از کانفیگ شخصی بیرون رفته باشد. نکته: Mozilla فقط پورت‌های
80/443/8080/8443 را عبور می‌دهد؛ کانفیگ روی پورت دیگری (مثل 444) از داخل
Firefox جواب نمی‌دهد و برنامه در آن حالت Firefox را آخر صف chain می‌گذارد.

## نسخهٔ 0.13.0 — اصلاح Aether/Chain، شیفتر، رابط جدید دسکتاپ و اندروید

همهٔ تغییرات از نسخهٔ 0.12.9 تا امروز در یک نسخه. یادداشت کامل دوزبانه:
[docs/release-notes-0.13.0.md](docs/release-notes-0.13.0.md)

- **اصلاح Aether و Proxy Chain:** اتصال تکی Aether ‏(Free WARP) و حالت زنجیره‌ای
  (اول سرویس رایگان، بعد کانفیگ شخصی؛ خروجی آی‌پی سرور شما) بررسی و اصلاح شد؛
  تیک زنجیره خاموش = اتصال تکی. همان سه کانفیگ پیش‌فرض 0.12.9 سر جایشان است و
  کانفیگ و اشتراک شما دست نمی‌خورد.
- **هسته‌ها:** ‏Xray-core نسخهٔ **v26.12.22** و هماهنگی امکانات با
  **PattNG v2.4.7-P85**.
- **Shifter با محدودیت شفاف:** تب Shifter اضافه شد؛ مثل بقیهٔ سرویس‌ها قابل
  انتخاب است و از دکمهٔ اصلی اتصال استفاده می‌کند. **Web Proxy** رایگان بدون
  حساب کار می‌کند ولی فقط **پروکسی تب مرورگر** است، نه VPN سیستمی و ترافیک
  بقیهٔ برنامه‌ها را رد نمی‌کند. کارت **Residential** به حساب و مشخصات
  Residential خودتان در Shifter (پلن پولی) نیاز دارد؛ هیچ مشخصات آماده‌ای داخل
  برنامه نیست و بدون آن وصل نمی‌شود و برنامه همین را می‌گوید.
- **دسکتاپ:** رابط جدید هم‌شکل موبایل، نقشهٔ متحرک جهان با رنگ جدا برای کشور
  مبدأ، **تم روشن/تیره/سیستمی**، **آیکن سینی سیستم**، **به‌روزرسانی داخل
  برنامه** از GitHub Releases، اجرای خودکار پیش‌فرض خاموش، اصلاح اسکرول و
  تغییر اندازهٔ پنجره، تشخیص درست کشور مبدأ، آیکن یکدست، بهینه‌سازی مصرف CPU
  و فونت فارسی Yekan Bakh.
- **اندروید:** رابط جدید با نقشهٔ متحرک، تم روشن/تیره/سیستمی، اصلاح تست سرعت،
  Web Proxy داخل برنامه (فقط تب مرورگر)، پاپ‌آپ اولین نصب با هر دو کانال و
  فونت فارسی درست.
- **کانال‌ها:** [@no_filterinternet](https://t.me/no_filterinternet) کانال VPN و
  [@fcsignal_crypto](https://t.me/fcsignal_crypto) کانال سیگنال.
- مک/آیفون: هنوز پکیج آماده نیست (هستهٔ darwin و مک اینجا نیست؛ IPA بدون Xcode
  و حساب پولی Apple Developer و تأیید NetworkExtension ساخته نمی‌شود)؛ بستهٔ
  تحویل به Developer برای 0.13.0 به‌روز شد. بخش محدودیت‌های صادقانه را ببین.

## نسخهٔ 0.12.9 — هماهنگ با PattNG v2.4.7-P84 (نسخهٔ قبلی)

امکانات PattNG اضافه شد، هماهنگ با **PattNG v2.4.7-P84**
([patterniha/PattNG](https://github.com/patterniha/PattNG)؛ اعتبار در ادامه).
یادداشت کامل دوزبانه: [docs/release-notes-0.12.9.md](docs/release-notes-0.12.9.md)

### فقط سه کانفیگ پیش‌فرض Aether

در نصب تازه فقط همین سه اضافه می‌شوند (قابل ویرایش و حذف؛ حذف‌شده برنمی‌گردد؛
همین مجموعه و همین مهاجرت در اندروید و دسکتاپ):

۱. **Aether (wifi)** — آدرس `162.159.198.2:443`، پروتکل MASQUE، انتقال HTTP/3،
اسکن ironclad، آی‌پی both و Opener روی STUN.

۲. **Ather/Mobile** — آدرس `[2606:4700:103::1]:443`، پروتکل MASQUE، انتقال
HTTP/3، مقدار masqueSni برابر www.chess.com، اسکن balanced، Obfuscation خودکار،
exit-node روی freedom، dialMode خروجی default، سایفون و Tor خاموش، آی‌پی both،
مقدار MTU برابر 1280 و اتصال مجدد سریع روشن.

۳. **Masque -> Psiphon king** (به‌روزشده) — آدرس `162.159.199.2:4443`، پروتکل
MASQUE، انتقال HTTP/3، اسکن balanced، آی‌پی v4، فینگرپرینت go، مقدار dialMode
برابر oob.0، مقدار masqueSni برابر www.chess.com، Obfuscation خودکار و **بدون
Opener**.

هنگام ارتقا، پیش‌فرض‌های قبلیِ دست‌نخورده (All/Hamrah و Aether (irancell) و
Aether (irancell 2) و فرم‌های قدیمی King) با همین سه جایگزین یا حذف می‌شوند و
تکراری ساخته نمی‌شود. کانفیگ دستی، اشتراک و کانفیگ هم‌نامی که خودتان ویرایش
کرده‌اید حفظ می‌شود و پیش‌فرضی که قبلاً حذف کرده‌اید برنمی‌گردد.

**نکتهٔ هویت (متن‌باز):** پروفایل Ather/Mobile ارسالی یک مقدار `identity` هم
دارد. آن مقدار شبیه اعتبارنامه است و در این ریپوزیتوری **منتشر نمی‌شود**. در
بیلد عمومی پارامتر حذف می‌شود (تزریق زمان بیلد `VAHID_MOBILE_IDENTITY`، پیش‌فرض
خالی): پروفایل همچنان ساخته می‌شود و Aether هویت محلی خودش را به کار می‌برد یا
می‌سازد (در اندروید پوشهٔ هویت از نام پروفایل می‌آید)، پس با هویت محلی وصل
می‌شود نه هویت ارسالی. هیچ پیش‌فرض دیگری اعتبارنامه ندارد؛ این‌ها پروفایل‌های
عمومی endpoint هستند، نه سابسکریپشن.

### امکانات PattNG

- ویرایشگرهای کامل با فیلد کشویی (نه تایپ دستی) برای انتخاب‌های ثابت: ECH
  روشن/خاموش، Scan mode، حالت Obfuscation
  (Automatic/Off/Light/Firewall/Balanced/GFW/Aggressive)، فینگرپرینت
  (Chrome/Chrome 120/Firefox/Semi-Python/Go/Chrome-PQ)، Opener
  (Automatic/STUN/QUIC v2/Off)، ‏exit-node، پیش‌تنظیم‌های finalMask
  (default/tlshello-0-len/tlshello/udp-noise/merge)، مقدار dialMode
  (default/oob.0/oob.0,0/ttl.10/Decoy222.auto.chatgpt.com)، سایفون
  (خاموش/داخل/اطراف/فقط سایفون، کشور خروجی، دست‌دهی از سایفون با انتخاب کشور)،
  Tor، نسخهٔ IP (both/IPv4/IPv6/auto) و بقیهٔ فیلدهای پروتکل و انتقال و امنیت.
- منوی افزودن سرور، مرتب‌شده بر اساس اهمیت و بدون مورد تکراری: کلیپ‌بورد، QR،
  فایل محلی، لینک/اشتراک، Policy group، ‏Proxy Chain چندعضوی (آی‌پی خروجی عضو
  آخر است)، VMess و VLESS و Shadowsocks و SOCKS و HTTP و Trojan و WireGuard (از
  جمله وارد کردن فایل `.conf` سازمانی و زنجیره‌کردن آن)، Hysteria2 و MASQUE و
  AETHER (فرم دستی، گرفتن کلید WARP جدید و اسکن/تست endpoint)، Custom و
  کانفیگ‌های عمومی رایگان.
- لینک‌های TLS پیشرفته (`cs` و `cp` و `esr=1` و `fp=unsafe`) از Xray اجرا
  می‌شوند؛ در وارد کردن Aether مقدارهای fingerprint و opener و dialMode و
  پارامترهای ناشناخته حفظ و برگردانده می‌شوند و نام‌های جایگزین
  (`sni`/`masqueSni` و `ip`/`ipVersion`) فهمیده می‌شوند.
- Policy group ‏(leastPing/fallback/selector/random/roundRobin)، به‌روزرسانی
  خودکار اشتراک، روتینگ و DNS (دامنه‌های مستقیم/پروکسی، قوانین سفارشی، DNS
  راه دور/مستقیم، به‌روزرسانی GeoIP/GeoSite و rule-set)، پشتیبان‌گیری/خروجی/
  ورودی و WebDAV.
- تنظیمات با بخش‌های هسته/Xray و روتینگ/DNS و geo و پشتیبان و اشتراکِ PattNG؛
  فیلدهای انتخابی کشویی فارسی‌اند و ویرایش‌ها ذخیره می‌شوند و بعد از بازکردن
  دوباره می‌مانند.

### اصلاحات و تغییرات دیگر

- **اصلاح پروفایل King:** پیش‌فرض‌های پنهان PattNG حالا رعایت می‌شوند (SNI
  برابر www.chess.com و Opener خودکار وقتی در لینک نیست) و fingerprint و
  dialMode حفظ می‌شوند. پروفایل King که قبلاً کار نمی‌کرد روی گوشی تست تأیید شد.
- **حذف Anti-DPI:** بخش ضد DPI حذف شد و دیگر ادعایی برایش نیست؛ برگشت آپلود با
  آن ثابت نشده بود. ذخیرهٔ تنظیمات هسته آن را خاموش می‌کند. (فیلدهای قدیمی
  `antiDpi` فقط برای مهاجرت امن تنظیمات قدیمی به `off` در ذخیره/کد مانده‌اند؛
  رابط و ادعای ضد DPI وجود ندارد.)
- **گزارش خرابی/کرش:** کرش فقط یک یادداشت پاک‌سازی‌شده روی گوشی می‌گذارد
  (لینک، توکن، UUID، آی‌پی و کلیدها حذف می‌شوند)؛ هیچ‌چیز خودکار ارسال نمی‌شود
  و فقط بعد از دیدن متن دقیق و زدن دکمهٔ ارسال می‌رود.
- اصلاح ورود/ثبت‌نام Firefox VPN، حذف موارد تکراری منوی افزودن سرور، آیکن V
  بال‌دار در برنامه/اعلان/تنظیمات سریع، به‌روزرسانی داخل برنامه از GitHub
  Releases، پاپ‌آپ مدیریت‌شده از پنل (دکمهٔ دوم «کانال وحید»)، ورود حساب و
  اشتراک خودتان، سرویس‌های رایگان و Proxy Chain حفظ شده‌اند.
- دسکتاپ: همان سه پیش‌فرض با مهاجرت، و فیلدهای پروفایل Aether در لینک حفظ و
  هرجا هسته پشتیبانی کند به هسته داده می‌شوند. منوی «افزودن سرور» دسکتاپ حالا
  مثل اندروید است (QR از فایل/دوربین، کلیپ‌بورد، فایل، Policy group،
  ‏Proxy Chain، ‏VMess، ‏VLESS، ‏Shadowsocks، ‏SOCKS، ‏HTTP، ‏Trojan،
  ‏WireGuard، ‏WireGuard سازمانی `.conf`، ‏Hysteria2، ‏MASQUE، ‏Aether دستی،
  Custom، لینک اشتراک/چسباندن لینک)، برای هر نوع ویرایشگر واقعی هست و تنظیمات
  PattNG دسکتاپ (رابط/VPN/هسته/DNS/لاگ/Mux/Observatory/پیشرفته، روتینگ و
  پشتیبان) اضافه شده؛ تنظیمی که هستهٔ همراه اجرا نمی‌کند با برچسب
  **Stored only** مشخص است و فعال ادعا نمی‌شود.
- **محدودیت صادقانهٔ ویندوز ۳۲ بیتی (x86):** هسته‌های رسمی ia32 (‏sing-box،
  ‏Xray، ‏Tor، ‏MasterDnsVPN و Windows Packet Filter نسخهٔ x86). برای
  Aether/Psiphon، هستهٔ Fox و Google relay هستهٔ رسمی ویندوز ۳۲ بیتی منتشر
  نشده، پس در بیلد ۳۲ بیتی نیستند و برنامه همین را می‌گوید؛ کانفیگ شخصی،
  Policy group و Proxy Chain آنجا کار می‌کنند. برای Free WARP و Psiphon و
  Firefox VPN و Google relay از بیلد ۶۴ بیتی استفاده کن.
- اندروید تی‌وی: همان APK، بنر leanback و ناوبری D-pad با حلقهٔ فوکوس مشخص از
  اول روی دکمهٔ اتصال. رابط فارسی/انگلیسی، روشن/تیره و تست سرعت داشبورد
  (پینگ/دانلود/آپلود).

### محدودیت‌های صادقانه

- **Decoy222:** مقدار `dialMode=Decoy222.auto.chatgpt.com` حفظ می‌شود و در منابع آمده است، ولی هسته‌های رسمی Xray/Aether همراه برنامه موتور
  Decoy222 را ندارند و ممکن است نادیده گرفته شود؛ فعال بودنش ادعا نمی‌شود.
- **فینگرپرینت‌ها:** Chrome و Chrome-PQ در هستهٔ Aether همراه برنامه خودشان
  اجرا می‌شوند. بقیهٔ مقدارها (از جمله Go) عیناً در پروفایل حفظ و با هشدار
  نشان داده می‌شوند، ولی فعلاً با Chrome اجرا می‌شوند.
- ‏exit-node فقط freedom/direct و سرور انتخابی را پشتیبانی می‌کند و فرم دیگری
  صوری ساخته نشده است. بعضی حالت‌های Aether به اپراتور/شبکه بستگی دارند و فقط
  روی گوشی و خط واقعی ثابت می‌شوند.
- **مک:** در این نسخه پکیجی نیست. بیلد macOS هسته‌های همراه برنامه اینجا نیست،
  مک برای امضا/نوتارایز و بررسی نیست و پکیج Electron با هستهٔ لینوکسی روی مک
  اجرا نمی‌شود؛ برای همین چیزی منتشر نشد. کانفیگ بیلد مک (dmg/zip برای
  arm64 و x64، hardened runtime، entitlement، آیکون icns و جای نوتارایز)
  آماده است و `npm run dist:mac` تا وقتی هستهٔ واقعی darwin نباشد پکیج
  نمی‌سازد (`desktop/docs/MACOS.md`).
- **آیفون/iOS:** در این نسخه IPA یا TestFlight نیست. به مک با Xcode، حساب پولی
  Apple Developer با تأیید entitlement شبکه و هستهٔ iOS نیاز دارد و زیرپروسه‌های
  Xray/Aether روی iOS اجرا نمی‌شوند. ساختار پروژه و entitlement و شناسه‌های
  آمادهٔ امضا (project.yml ایکس‌کدجن، Info.plist، مانیفست حریم خصوصی، آیکون
  ۱۰۲۴ و چک‌لیست اپ‌استور) آماده شده تا با فراهم‌شدن آن‌ها بازنویسی لازم
  نباشد؛ کامپایل نشده است (لینوکس، بدون Xcode/SDK).

## تصویرها

| داشبورد | سرورها | Firefox VPN |
|---|---|---|
| ![داشبورد](android/docs/home-fa.png) | ![سرورها](android/docs/servers-fa.png) | ![Firefox VPN](android/docs/firefox-fa.png) |

| Proxy Chain | راه‌های رایگان | دسکتاپ |
|---|---|---|
| ![Proxy Chain](android/docs/app-chain-fa.jpg) | ![راه‌های رایگان](android/docs/app-free-ways-fa.jpg) | ![داشبورد دسکتاپ](desktop/docs/dashboard-fa.png) |

<sub>حساب‌ها، سرورها و آدرس‌های داخل تصویرها ساختگی هستند.</sub>

## ساخت از سورس

```
android/    برنامهٔ اندروید (Kotlin/Compose، هسته‌های sing-box libbox و Xray/Aether)
desktop/    برنامهٔ ویندوز/لینوکس (Electron و React/TypeScript)
docs/       یادداشت نسخه‌ها، قرارداد اتصال پنل، READMEهای پروژه‌های پایه
.github/    گردش‌کارهای CI و ریلیز و پاک‌سازی تاریخچه، قالب ایشو، FUNDING
```

هسته‌های اجرایی (sing-box و Xray و Aether/Psiphon و هستهٔ Firefox و Tor و
ابزارهای راه‌های رایگان و rule-setهای geo) **به‌صورت باینری کامیت نمی‌شوند**؛
اسکریپت‌های fetch آن‌ها را از ریلیزهای بالادستی دانلود/ساخته و هرجا بالادست
هش منتشر کرده بررسی می‌کنند. فونت تجاری Yekan Bakh هم کامیت نمی‌شود (دسکتاپ به
فونت سیستم برمی‌گردد؛ اندروید Vazirmatn/Geist با لایسنس OFL دارد —
`android/licenses/`).

### اندروید

نیازمندی: JDK 17، ‏Android SDK ‏(compileSdk 36)، ‏Gradle 9.7.0، ‏Go 1.26.10
(برای libbox و ابزارهای راه‌های رایگان)، ‏NDK r28 برای libbox.

```bash
cd android
# 1) ساخت libbox.aar در app/libs/ — دستور دقیق gomobile در جاب libbox
#    گردش‌کار .github/workflows/build.yml هست؛ یا libbox آمادهٔ خودتان را بگذارید
# 2) هسته‌ها و rule-setها (با بررسی هش):
bash .github/get-xray.sh
bash .github/get-aether.sh
bash .github/get-fox.sh
bash .github/get-free.sh
mkdir -p app/src/main/assets/rules
for n in geoip-ir.srs geosite-ir.srs; do
  curl -fsSL -o "app/src/main/assets/rules/$n" \
    "https://raw.githubusercontent.com/Chocolate4U/Iran-sing-box-rules/rule-set/$n"
done
# 3) تست و ساخت (بدون BRIDGE_KEYSTORE خروجی بدون امضاست):
gradle --no-daemon :app:testDebugUnitTest
gradle --no-daemon :app:assembleRelease
```

مقدارهای اختیاری زمان بیلد (مقدار واقعی را هرگز کامیت نکن):
`VAHID_PANEL_BASE` (پیش‌فرض `https://panel.example.com`)،
`VAHID_MOBILE_IDENTITY` (پیش‌فرض خالی)، `BRIDGE_KEYSTORE` و
`BRIDGE_KEYSTORE_PASSWORD` (امضای ریلیز؛ بدون آن‌ها APK بدون امضاست و روی نسخهٔ
امضاشده نصب نمی‌شود).

### دسکتاپ (ویندوز/لینوکس)

نیازمندی: Node.js 22 به بالا و Go (برای fetch هسته‌ها/ابزارها).

```bash
cd desktop
npm ci
npm run typecheck
npm run selftest
npm run fetch-cores
npm run build
npm run dist:linux
npm run dist:win
```

مقدارهای اختیاری زمان بیلد: `VAHID_PANEL_BASE` و `VAHID_MOBILE_IDENTITY`
(همان پیش‌فرض‌های اندروید؛ با define در `electron.vite.config.ts` تزریق می‌شوند).

> **نکتهٔ نام‌گذاری:** نام فایل‌ها و شناسه‌ها هنوز `Private` دارند
> (`Vahid-VPN-Bridge-Private-…` و `io.github.m4hdisa.bridge.chain.private` و
> `ir.vahidgheiby.vahid-vpn-bridge-private`). این نام‌گذاری قدیمی برای نصب
> به‌روزرسانی روی نصب‌های موجود و کارکرد آپدیت داخل برنامه نگه داشته شده است؛
> خود سورس برنامه متن‌باز است. در فورکی که قرار است کاربران فعلی را ارتقا دهد
> آن‌ها را عوض نکن.

## چه چیزی در این ریپوزیتوری نیست

- **پنل مدیریت/فروش سرور** (حساب‌ها، تحویل اشتراک، بخش سروری اتصال
  Sanaei/3x-ui، صندوق گزارش‌ها، مدیریت پاپ‌آپ/اطلاعیه)، نصاب/ویزارد سرورش و
  صفحهٔ دانلود.
- هیچ آدرس واقعی پنل، رمز، توکن، لینک سابسکریپشن یا کانفیگ خصوصی. کد کلاینت
  به‌صورت پیش‌فرض با `panel.example.com` حرف می‌زند؛ قرارداد API سمت کلاینت
  برای خودمیزبان در [docs/panel-integration.md](docs/panel-integration.md) است.
- کلید امضا/keystore، فونت تجاری Yekan Bakh و باینری آمادهٔ هسته‌ها (زمان بیلد
  گرفته می‌شوند).

**پنل مدیریت سرور برای فروش VPN:** پنل جداگانه و با هزینهٔ کم، با شخصی‌سازی برند
شما و امکانات اضافه به سفارش، عرضه می‌شود. تماس:
[vahidgheiby.ir](https://vahidgheiby.ir/) یا تلگرام
[@Fcsignal_airdrop](https://t.me/Fcsignal_airdrop). خود برنامه، از جمله ورود
حساب به پنل خودتان، کاملاً متن‌باز و در همین ریپوزیتوری است.

## اعتبار پروژه‌های پایه

- **PattNG** — [patterniha/PattNG](https://github.com/patterniha/PattNG) ساختهٔ
  patterniha ‏(GPL-3.0)؛ امکانات و قالب لینک‌ها هماهنگ با **PattNG v2.4.7-P85** (نسخهٔ 0.13.0؛ قبلاً v2.4.7-P84).
  ‏PattNG فورک [v2rayNG](https://github.com/2dust/v2rayNG) ساختهٔ 2dust ‏(GPL-3.0) است.
- **Decoy222** — مقدار dialMode ضد SNI  (مقدار حفظ
  می‌شود؛ موتورش همراه برنامه نیست — محدودیت‌های صادقانه را ببین).
- **Bridge** — [m4hdisa/Bridge-Android](https://github.com/m4hdisa/Bridge-Android)
  و [m4hdisa/Bridge-app](https://github.com/m4hdisa/Bridge-app) ‏(GPL-3.0)، پایهٔ
  این برنامه. READMEهای بالادستی در [docs/upstream/](docs/upstream/) نگه داشته شده‌اند.
- هستهٔ غیررسمی Firefox VPN بدون تغییر استفاده شده است. این برنامه ساختهٔ
  Mozilla نیست و مورد تأیید آن هم نیست؛ Firefox نشان تجاری Mozilla Foundation است.
- هسته‌ها و داده‌هایی که زمان بیلد گرفته می‌شوند لایسنس خودشان را دارند:
  sing-box و Xray-core و Aether و Psiphon tunnel core و Tor/lyrebird و
  rule-setهای ایران و فونت‌های Geist/Vazirmatn ‏(OFL). نسخه و منبع دقیق در بخش
  Licenses داخل برنامه و اسکریپت‌های fetch است.

## حمایت مالی (Donate)

- **USDT (TRC20):** `TC2JW8Bff4adN1Zg94JczHQK4BsGiB5HG7`
- **USDT (BEP20):** `0xef063c9bc83f9d30d1196d58c005d214432cb5a5`

## مشارکت و امنیت

[CONTRIBUTING.md](CONTRIBUTING.md) و [SECURITY.md](SECURITY.md) و
[CODE_OF_CONDUCT.md](CODE_OF_CONDUCT.md) را ببین. لینک کانفیگ واقعی، لینک
سابسکریپشن، توکن یا آدرس پنل را هرگز در ایشو، PR یا اسکرین‌شات نگذار — اول
پاک‌سازی کن (گزارش کرش داخل برنامه خودش این کار را می‌کند).

## لایسنس

GPL-3.0-or-later — متن کامل در [LICENSE](LICENSE). بر پایهٔ Bridge-Android و
Bridge-app ‏(GPL-3.0)؛ امکانات هماهنگ با PattNG با اعتبار بالا.

</div>
