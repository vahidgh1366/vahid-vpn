# انتشار Release — یک قدم دستی

ابزار گیت‌هاب Muse اجازهٔ ساخت فایل workflow و ساخت Release ندارد (403)، پس این یک قدم با دست انجام می‌شود و بعدش همه‌چیز خودکار است:

1. در ریپو https://github.com/vahidgh1366/vahid-vpn برو به تب **Actions**.
2. **New workflow ← set up a workflow yourself** را بزن.
3. اسم فایل را بگذار: `publish-release.yml`
4. متن فایل `docs/publish-release-workflow.yml.txt` همین ریپو را کامل کپی و آنجا بچسبان.
5. **Commit changes** را بزن.

Workflow خودش اجرا می‌شود: اسکرین‌شات‌ها و فایل‌های باینری را به ریپو اضافه می‌کند و Release نسخهٔ v0.7.4 را با همهٔ فایل‌ها می‌سازد: اندروید گوشی و تلویزیون (universal و arm64-v8a)، ویندوز x64 و لینوکس deb/AppImage/rpm و SHA256SUMS.txt.

تا آن لحظه همهٔ فایل‌ها از لینک مستقیم هم در دسترس‌اند:
- https://downloads.vahidgheiby.cv/vahid-vpn.apk
- https://downloads.vahidgheiby.cv/vahid-vpn-arm64-v8a.apk
- https://downloads.vahidgheiby.cv/vahid-vpn-windows-x64.exe
- https://downloads.vahidgheiby.cv/vahid-vpn-linux-amd64.deb
- https://downloads.vahidgheiby.cv/vahid-vpn-linux-x86_64.AppImage
- https://downloads.vahidgheiby.cv/vahid-vpn-linux-x86_64.rpm
