# Bridge VPN Vahid — Chain Proxy Xray
## وی‌پی‌ان وحید، پروکسی زنجیره‌ای ایکس‌ری

**v0.12.9**

PattNG features have been added, aligned with PattNG **v2.4.7-P84**.

### Downloads
- Android phone, tablet and Android TV: universal, arm64-v8a (V8), and armeabi-v7a (V7) APKs.
- Windows x64 and x86 (32-bit) installers; Linux x86_64 `.deb` (Ubuntu/Debian), `.rpm` (Fedora/RHEL), Arch `.pkg.tar.zst`, AppImage and portable `.tar.gz`.
- macOS / iPhone: **not in this release** — see “Honest gaps” below. No unsigned/fake package was made.
- Telegram: https://t.me/Bridge_solution and https://t.me/fcsignal_crypto
- Creator: Vahid Gheiby — https://vahidgheiby.ir

Windows installer is unsigned, so SmartScreen may warn. Download APKs completely; an incomplete download can show “package appears to be invalid”. Verify downloads with `SHA256SUMS.txt`.

### Exactly three default Aether profiles
Fresh installs get only these three (editable/deletable; deleted ones never return):
1. **Aether (wifi)** — `162.159.198.2:443`, MASQUE, HTTP/3, scan=ironclad, ip=both, opener=stun.
2. **Ather/Mobile** — `[2606:4700:103::1]:443`, MASQUE, HTTP/3, masqueSni=www.chess.com, scan=balanced, obfuscation=automatic, exit-node=freedom, exit dialMode=default, Psiphon/Tor off, ip=both, MTU 1280, quick-reconnect on. (The supplied profile identity is not published in the open source; see README identity note.)
3. **Masque -> Psiphon king** (updated) — `162.159.199.2:4443`, MASQUE, HTTP/3, scan=balanced, ip=v4, fingerprint=go, dialMode=oob.0, masqueSni=www.chess.com, obfuscation=automatic, **no opener**.

On upgrade, untouched previous defaults (All/Hamrah, Aether (irancell), Aether (irancell 2), older King forms) are replaced/removed in favour of these three, with no duplicates. Manual and subscription configs, and same-name configs you genuinely edited, are preserved. A default you already deleted stays deleted. The same three defaults and migration apply on desktop.

### PattNG v2.4.7-P84 features
- Full editors (dropdowns, not free text, for fixed choices): ECH on/off, Scan mode, Obfuscation (Automatic/Off/Light/Firewall/Balanced/GFW/Aggressive), Fingerprint (Chrome/Chrome 120/Firefox/Semi-Python/Go/Chrome-PQ), Opener (Automatic/STUN/QUIC v2/Off), exit-node, finalMask presets (default/tlshello-0-len/tlshello/udp-noise/merge), dialMode (default/oob.0/oob.0,0/ttl.10/Decoy222.auto.chatgpt.com), Psiphon (off/inside/around/only, exit country, handshake-through-Psiphon country, connection/tactics), Tor (off/inside/around/only), IP version (both/IPv4/IPv6/auto), targetStrategy, transport/security/network/ALPN/flow and protocol fields.
- Add-server menu, reordered by importance, with no duplicates: Clipboard, QR, local file, link/subscription, Policy group, Proxy Chain (multi-member, exit IP is the last member), VMess, VLESS, Shadowsocks, SOCKS, HTTP, Trojan, WireGuard (incl. corporate `.conf` import and chaining), Hysteria2, MASQUE, AETHER (manual form + Get new WARP keys + scan/test endpoint), Custom outbound/config, free public configs.
- Advanced TLS links (`cs`/`cp`/`esr=1`/`fp=unsafe`) run through Xray; Aether import keeps fingerprint/opener/dialMode and unknown parameters round-trip, with aliases (`sni`/`masqueSni`, `ip`/`ipVersion`) understood.
- Policy groups (leastPing/fallback/selector/random/roundRobin), subscription auto-update, routing/DNS (direct/proxy domains, custom rules, remote/direct DNS, GeoIP/GeoSite update, `.srs` rule-sets), backup/export/import and WebDAV.
- Settings reorganised with the PattNG core/Xray, routing/DNS, geo, backup and subscription options; fixed-choice fields are Persian dropdowns and edits save and survive reopening.

### Fixes and other changes
- **King profile fixed:** PattNG's hidden defaults are now honoured (MASQUE SNI www.chess.com, Opener Automatic when the link carries no opener), and fingerprint/dialMode are preserved. The previously non-working King profile was confirmed working on the test phone.
- **Anti-DPI removed:** the anti-DPI section was removed and is no longer claimed; it was not proven to restore upload. Saving core settings forces it off.
- **Crash/bug reporting:** a crash only leaves a sanitized note on the device (links, tokens, UUIDs, IPs and keys redacted); nothing is sent until you review the exact text and tap Send. Reports land in the panel inbox.
- **Panel:** Sanaei/3x-ui integration (existing clients imported, volume/expiry read as-is) and the report inbox, tested against a real 3x-ui panel.
- Firefox VPN login/signup fix (free saved ports instead of the taken dashboard/internal ports; login/create/retry always visible), duplicate Add-server entries removed, winged-V icon in the app/notification/quick-settings, in-app update and panel-managed popup, account sign-in with your own subscription, free services and Proxy Chain kept.
- Desktop: the same three defaults with migration, Aether profile fields (obfuscation/exit-node/Psiphon-off/Tor/MTU/quick-reconnect) preserved in links and passed to the core where it supports them.
- **Desktop Add-server menu now matches Android**, in this order: QR (import a QR image file or scan with the camera), clipboard, file import, Policy group, Proxy Chain, VMess, VLESS, Shadowsocks, SOCKS, HTTP, Trojan, WireGuard, Corporate WireGuard (.conf), Hysteria2, MASQUE, Aether manual, custom outbound, then subscription link and paste links. Every manual type has a real editor (dropdowns for fixed choices) and existing configs can be edited. Policy groups run as sing-box urltest/selector; Proxy Chains detour member by member; MASQUE and header-carrying HTTP run on Xray.
- **Desktop PattNG settings**: UI / VPN / Core / DNS / Log / Mux / Observatory / Advanced sections, routing direct/proxy/custom rules, local-proxy credentials, main-menu shortcuts and backup/restore by clipboard or file. Settings the bundled desktop core cannot execute are labelled **Stored only** — kept in the profile, never claimed as active (same for Aether exit-node/Tor/fingerprint/dialMode beyond core support).
- **Windows 32-bit**: official ia32 cores (sing-box, Xray, Tor, MasterDnsVPN, Windows Packet Filter x86). Aether/Psiphon, the Fox core and the Google relay publish no official Windows ia32 core, so they are absent from the 32-bit build and the app says so; own configs, Policy groups and Proxy Chains work there. Use the 64-bit build for Free WARP/Psiphon/Firefox VPN/Google relay.

### Open source
App source (Android + desktop) is public in this repository under GPL-3.0-or-later. The server/sales panel, installer/wizard, download page and private configs are separate and not included; public builds use `panel.example.com` and no profile identity (build-time injection for maintainer/self-hoster builds). The panel is available separately with customization via https://vahidgheiby.ir/ or Telegram https://t.me/Fcsignal_airdrop

### Honest gaps
- **Decoy222:** the dialMode value is preserved and credited to @parsa222, but the bundled official Xray/Aether cores do not include the Decoy222 engine, so it may be ignored; it is not claimed active.
- **Fingerprints:** Chrome and Chrome-PQ run as themselves in the bundled Aether core. Other values (including Go) are preserved verbatim in the profile and shown with a warning, but currently run as Chrome.
- exit-node supports freedom/direct and a chosen server; other exit-node forms are not faked. Some Aether modes still depend on the operator/network and can only be proven on a real phone/line.
- **macOS:** no package in this release. There are no macOS (darwin) builds of the bundled cores here, no Mac to sign/notarize or verify on, and an Electron package carrying Linux cores would not run — so none was shipped.
- **iPhone/iOS:** no IPA/TestFlight in this release. It needs a Mac with Xcode, a paid Apple Developer account with NetworkExtension entitlement approval, and an iOS arm64 core (libbox XCFramework); Xray/Aether subprocesses cannot run on iOS. A signing-ready project structure/entitlements/bundle-ID plan was prepared so this needs no rewrite once those exist.

### Sources / credits
- PattNG: https://github.com/patterniha/PattNG (patterniha)
- Decoy222: @parsa222
- Bridge-Android: https://github.com/m4hdisa/Bridge-Android
- Arman VPN: https://github.com/armanlife/arman-vpn-client

---

<div dir="rtl">

**نسخهٔ 0.12.9**

امکانات PattNG اضافه شد، هماهنگ با PattNG نسخهٔ **v2.4.7-P84**.

### دانلود
- اندروید گوشی، تبلت و تلویزیون: فایل‌های universal و arm64-v8a (V8) و armeabi-v7a (V7).
- ویندوز ۶۴ و ۳۲ بیتی و لینوکس x86_64: نصاب ویندوز x64 و x86، ‏`.deb` برای Ubuntu/Debian، ‏`.rpm` برای Fedora/RHEL، پکیج Arch ‏`.pkg.tar.zst`، ‏AppImage و نسخهٔ portable ‏`.tar.gz`.
- مک و آیفون: **در این نسخه نیستند** — بخش «محدودیت‌های صادقانه» را ببینید؛ هیچ پکیج جعلی یا بدون امضایی ساخته نشده است.
- تلگرام: https://t.me/Bridge_solution و https://t.me/fcsignal_crypto
- سازنده: وحید غیبی — https://vahidgheiby.ir

نصاب ویندوز امضای دیجیتال ندارد و SmartScreen ممکن است هشدار بدهد. APK را کامل دانلود کن؛ دانلود ناقص ممکن است «package appears to be invalid» نشان بدهد. فایل‌ها را با `SHA256SUMS.txt` بررسی کن.

### فقط سه کانفیگ پیش‌فرض Aether
در نصب تازه فقط همین سه کانفیگ اضافه می‌شوند (قابل ویرایش و حذف؛ حذف‌شده برنمی‌گردد):
1. **Aether (wifi)** — آدرس `162.159.198.2:443`، پروتکل MASQUE، انتقال HTTP/3، اسکن ironclad، آی‌پی both و Opener روی STUN.
2. **Ather/Mobile** — آدرس `[2606:4700:103::1]:443`، پروتکل MASQUE، انتقال HTTP/3، مقدار masqueSni برابر www.chess.com، اسکن balanced، Obfuscation خودکار، exit-node روی freedom، dialMode خروجی default، سایفون و Tor خاموش، آی‌پی both، مقدار MTU برابر 1280 و اتصال مجدد سریع روشن. (هویت پروفایل ارسالی در سورس متن‌باز منتشر نمی‌شود؛ نکتهٔ هویت در README را ببین.)
3. **Masque -> Psiphon king** (به‌روزشده) — آدرس `162.159.199.2:4443`، پروتکل MASQUE، انتقال HTTP/3، اسکن balanced، آی‌پی v4، فینگرپرینت go، مقدار dialMode برابر oob.0، مقدار masqueSni برابر www.chess.com، Obfuscation خودکار و **بدون Opener**.

هنگام ارتقا، پیش‌فرض‌های قبلیِ دست‌نخورده (All/Hamrah و Aether (irancell) و Aether (irancell 2) و فرم‌های قدیمی King) با همین سه جایگزین یا حذف می‌شوند و تکراری ساخته نمی‌شود. کانفیگ دستی، اشتراک و کانفیگ هم‌نامی که خودتان ویرایش کرده‌اید حفظ می‌شود و پیش‌فرضی که قبلاً حذف کرده‌اید برنمی‌گردد. همین سه پیش‌فرض و همین مهاجرت در نسخهٔ دسکتاپ هم هست.

### امکانات PattNG نسخهٔ v2.4.7-P84
- ویرایشگرهای کامل با فیلد کشویی (نه تایپ دستی) برای انتخاب‌های ثابت: ECH روشن/خاموش، Scan mode، حالت Obfuscation، فینگرپرینت، Opener، ‏exit-node، پیش‌تنظیم‌های finalMask، مقدار dialMode، سایفون (خاموش/داخل/اطراف/فقط سایفون، کشور خروجی، دست‌دهی از سایفون با انتخاب کشور)، Tor، نسخهٔ IP و بقیهٔ فیلدهای پروتکل و انتقال و امنیت.
- منوی افزودن سرور، مرتب‌شده بر اساس اهمیت و بدون مورد تکراری: کلیپ‌بورد، QR، فایل محلی، لینک/اشتراک، Policy group، ‏Proxy Chain چندعضوی (آی‌پی خروجی عضو آخر است)، VMess و VLESS و Shadowsocks و SOCKS و HTTP و Trojan و WireGuard (از جمله وارد کردن فایل `.conf` سازمانی و زنجیره‌کردن آن)، Hysteria2 و MASQUE و AETHER (فرم دستی، گرفتن کلید WARP جدید و اسکن/تست endpoint)، Custom و کانفیگ‌های عمومی رایگان.
- لینک‌های TLS پیشرفته (`cs` و `cp` و `esr=1` و `fp=unsafe`) از Xray اجرا می‌شوند؛ در وارد کردن Aether مقدارهای fingerprint و opener و dialMode و پارامترهای ناشناخته حفظ و برگردانده می‌شوند و نام‌های جایگزین (`sni`/`masqueSni` و `ip`/`ipVersion`) فهمیده می‌شوند.
- Policy group، به‌روزرسانی خودکار اشتراک، روتینگ و DNS (دامنه‌های مستقیم/پروکسی، قوانین سفارشی، DNS راه دور/مستقیم، به‌روزرسانی GeoIP/GeoSite و rule-set)، پشتیبان‌گیری/خروجی/ورودی و WebDAV.
- تنظیمات با بخش‌های هسته/Xray و روتینگ/DNS و geo و پشتیبان و اشتراکِ PattNG؛ فیلدهای انتخابی کشویی فارسی‌اند و ویرایش‌ها ذخیره می‌شوند و بعد از بازکردن دوباره می‌مانند.

### اصلاحات و تغییرات دیگر
- **اصلاح پروفایل King:** پیش‌فرض‌های پنهان PattNG حالا رعایت می‌شوند (SNI برابر www.chess.com و Opener خودکار وقتی در لینک نیست) و fingerprint و dialMode حفظ می‌شوند. پروفایل King که قبلاً کار نمی‌کرد روی گوشی تست تأیید شد.
- **حذف Anti-DPI:** بخش ضد DPI حذف شد و دیگر ادعایی برایش نیست؛ برگشت آپلود با آن ثابت نشده بود. ذخیرهٔ تنظیمات هسته آن را خاموش می‌کند.
- **گزارش خرابی/کرش:** کرش فقط یک یادداشت پاک‌سازی‌شده روی گوشی می‌گذارد (لینک، توکن، UUID، آی‌پی و کلیدها حذف می‌شوند)؛ هیچ‌چیز خودکار ارسال نمی‌شود و فقط بعد از دیدن متن دقیق و زدن دکمهٔ ارسال می‌رود. گزارش‌ها در صندوق پنل می‌نشینند.
- **پنل:** اتصال Sanaei/3x-ui (کلاینت‌های موجود وارد می‌شوند و حجم/انقضا همان‌طور که هست خوانده می‌شود) و صندوق گزارش‌ها، با پنل واقعی 3x-ui تست شده است.
- اصلاح ورود/ثبت‌نام Firefox VPN، حذف موارد تکراری منوی افزودن سرور، آیکن V بال‌دار در برنامه/اعلان/تنظیمات سریع، به‌روزرسانی داخل برنامه و پاپ‌آپ مدیریت‌شده از پنل، ورود حساب و اشتراک خودتان، سرویس‌های رایگان و Proxy Chain حفظ شده‌اند.
- دسکتاپ: همان سه پیش‌فرض با مهاجرت، و فیلدهای پروفایل Aether در لینک حفظ و هرجا هسته پشتیبانی کند به هسته داده می‌شوند.
- **منوی «افزودن سرور» دسکتاپ حالا مثل اندروید است:** QR (از فایل تصویر یا دوربین)، کلیپ‌بورد، وارد کردن فایل، Policy group، ‏Proxy Chain، ‏VMess، ‏VLESS، ‏Shadowsocks، ‏SOCKS، ‏HTTP، ‏Trojan، ‏WireGuard، ‏WireGuard سازمانی (`.conf`)، ‏Hysteria2، ‏MASQUE، ‏Aether دستی، Custom و بعد لینک اشتراک و چسباندن لینک. برای هر نوع ویرایشگر واقعی با فیلد کشویی هست و کانفیگ موجود هم ویرایش می‌شود. Policy group با urltest/selector هستهٔ sing-box و Proxy Chain عضو‌به‌عضو اجرا می‌شود؛ MASQUE و HTTP دارای هدر از Xray اجرا می‌شوند.
- **تنظیمات PattNG دسکتاپ:** بخش‌های رابط/VPN/هسته/DNS/لاگ/Mux/Observatory/پیشرفته، روتینگ مستقیم/پروکسی/سفارشی، رمز پروکسی محلی، میان‌برهای منوی اصلی و پشتیبان‌گیری/بازیابی با کلیپ‌بورد یا فایل. تنظیمی که هستهٔ دسکتاپ اجرا نمی‌کند برچسب **Stored only** دارد؛ در پروفایل می‌ماند و فعال ادعا نمی‌شود.
- **ویندوز ۳۲ بیتی:** هسته‌های رسمی ia32 (‏sing-box، ‏Xray، ‏Tor، ‏MasterDnsVPN و Windows Packet Filter نسخهٔ x86). برای Aether/Psiphon، هستهٔ Fox و Google relay هستهٔ رسمی ویندوز ۳۲ بیتی نیست، پس در بیلد ۳۲ بیتی غایب‌اند و برنامه همین را می‌گوید؛ کانفیگ شخصی، Policy group و Proxy Chain آنجا کار می‌کنند. برای Free WARP و Psiphon و Firefox VPN و Google relay بیلد ۶۴ بیتی را بگیر.

### محدودیت‌های صادقانه
- **Decoy222:** مقدار dialMode حفظ می‌شود و اعتبارش با @parsa222 است، ولی هسته‌های رسمی Xray/Aether همراه برنامه موتور Decoy222 را ندارند و ممکن است نادیده گرفته شود؛ فعال بودنش ادعا نمی‌شود.
- **فینگرپرینت‌ها:** Chrome و Chrome-PQ در هستهٔ Aether همراه برنامه خودشان اجرا می‌شوند. بقیهٔ مقدارها (از جمله Go) عیناً در پروفایل حفظ و با هشدار نشان داده می‌شوند، ولی فعلاً با Chrome اجرا می‌شوند.
- ‏exit-node فقط freedom/direct و سرور انتخابی را پشتیبانی می‌کند و فرم دیگری صوری ساخته نشده است. بعضی حالت‌های Aether به اپراتور/شبکه بستگی دارند و فقط روی گوشی و خط واقعی ثابت می‌شوند.
- **مک:** در این نسخه پکیجی نیست. بیلد macOS هسته‌های همراه برنامه اینجا نیست، مک برای امضا/نوتارایز و بررسی نیست و پکیج Electron با هستهٔ لینوکسی روی مک اجرا نمی‌شود؛ برای همین چیزی منتشر نشد.
- **آیفون/iOS:** در این نسخه IPA یا TestFlight نیست. به مک با Xcode، حساب پولی Apple Developer با تأیید entitlement شبکه و هستهٔ iOS نیاز دارد و زیرپروسه‌های Xray/Aether روی iOS اجرا نمی‌شوند. ساختار پروژه و entitlement و شناسه‌های آمادهٔ امضا آماده شده تا با فراهم‌شدن آن‌ها بازنویسی لازم نباشد.

### منابع و اعتبار پروژه‌های پایه
- PattNG: https://github.com/patterniha/PattNG (patterniha)
- Decoy222: @parsa222
- Bridge-Android: https://github.com/m4hdisa/Bridge-Android
- Arman VPN: https://github.com/armanlife/arman-vpn-client

</div>
