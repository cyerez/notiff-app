# شاخ گاو — وب‌سایت (لندینگ + وب‌اپ دستی)

پوشهٔ `web/` یک سایت کامل استاتیک است: بدون بیلد، بدون فریم‌ورک، بدون وابستگی خارجی. همین پوشه روی سرور لیوسا در `/var/www/shakhegav` قرار می‌گیرد و روی `https://shakhegav.liyosa.com` سرو می‌شود.

```
web/
  index.html            لندینگ معرفی اپ (فارسی، RTL)
  privacy.html          صفحهٔ حریم خصوصی
  css/landing.css       استایل لندینگ و صفحهٔ حقوقی (سایه‌های بریده، رنگ‌بندی سبز/زعفرانی/بادمجانی)
  js/landing.js         قیمت زندهٔ دلار/طلا/سکه در کاشی قیمت‌ها از /api/prices (فایل جدا به‌خاطر CSP)
  fonts/                Vazirmatn (400/500/700) و Lalezar — خودمیزبان
  assets/               لوگو، ماسکوت (cow-cut)، آیکون‌ها و اسکرین‌شات‌های اپ اندروید (assets/shots)
  app/                  وب‌اپ (PWA)
    index.html          پوستهٔ اپ
    manifest.webmanifest
    sw.js               سرویس‌ورکر: صفحات/کد network-first، عکس/فونت cache-first
    css/app.css
    icons/              آیکون‌های PWA و apple-touch-icon
    js/
      jalali.js         تبدیل تاریخ شمسی/میلادی
      util.js           قالب‌بندی عدد، تومان، تاریخ فارسی (SG.F)
      store.js          ذخیره‌سازی در localStorage + کلیدها (SG.Store)
      logic.js          منطق خالص: مانده، قسط‌ها، بودجه، روزانه، بدهی‌ها (SG.Logic)
      ui.js             آیکون‌ها، شیت‌ها، توست، میکروفون/صدا (SG.UI)
      views.js          رندر صفحه‌ها (SG.Views)
      forms.js          فرم‌ها و شیت‌های افزودن/ویرایش (SG.Forms)
      app.js            روتر هش، تب‌بار، رخدادها، قیمت‌ها، تم، پشتیبان، سرویس‌ورکر (SG.App)
  deploy/
    liyosa-shakhegav              کانفیگ nginx سایت (پورت 8443، فقط IPهای آروان)
    shakhegav-headers.conf        هدرهای امنیتی (CSP و …)
```

## آدرس‌ها

| مسیر | چه چیزی |
|---|---|
| `/` | لندینگ معرفی (اندروید + وب‌اپ) |
| `/privacy.html` | حریم خصوصی |
| `/app/` | وب‌اپ دستی — روی گوشی «افزودن به صفحهٔ اصلی» |
| `/api/prices` | رلهٔ هم‌دامنه به `https://call1.tgju.org/ajax.json` (قیمت دلار، طلا ۱۸، سکه) |

## داده‌ها

- همه‌چیز در `localStorage` مرورگر کاربر ذخیره می‌شود (`sg.v1`)، هیچ سروری داده‌ای نگه نمی‌دارد.
- «تنظیمات ← خروجی گرفتن» یک فایل JSON (`shakhegav-backup-YYYY-MM-DD.json`) می‌سازد و «بازگردانی» همان را برمی‌گرداند (`{app:'shakhegav-web', v:1, data}`).
- ساختار `SG.Store` طوری نوشته شده که بعداً همگام‌سازی یا حساب کاربری اضافه شود؛ منطق در `logic.js` خالص است و با `t1.cjs` تست شده.

## تست محلی

```powershell
node C:\Users\rezag\AppData\Local\Temp\webtest\serve.cjs "E:\Work\shakhe gav\notiff-work\web" 8099
```

سرور محلی `/api/prices` را هم پروکسی می‌کند. سپس `http://localhost:8099/` (لندینگ) و `http://localhost:8099/app/` (وب‌اپ).
منطق خالص: `node C:\Users\rezag\AppData\Local\Temp\webtest\t1.cjs` → `ALL OK`.

## استقرار روی سرور لیوسا

```bash
ssh -p 9011 root@155.117.234.9
# 1) فایل‌ها
mkdir -p /var/www/shakhegav
tar -C web --exclude=deploy --exclude=README.md -czf - . | ssh … 'tar -C /var/www/shakhegav -xzf -'
# 2) کانفیگ
install -m 644 web/deploy/liyosa-shakhegav /etc/nginx/sites-available/liyosa-shakhegav
install -m 644 web/deploy/shakhegav-headers.conf /etc/nginx/snippets/shakhegav-headers.conf
ln -sf /etc/nginx/sites-available/liyosa-shakhegav /etc/nginx/sites-enabled/liyosa-shakhegav
nginx -t && systemctl reload nginx
```

پیش‌نیاز DNS: در پنل آروان‌کلاد رکورد `A` برای `shakhegav` به IP آروان (مثل `liyosa.com`، مثلاً `185.143.233.235`) اضافه شود؛ بعد از آن `https://shakhegav.liyosa.com` بالا می‌آید (لبهٔ آروان TLS را می‌بندد و به `:8443` سرور می‌فرستد که فقط IPهای آروان را می‌پذیرد).

## نکته‌های نگهداری

- بعد از تغییر فایل‌های وب‌اپ، نام کش `sw.js` (`shakhegav-web-v2`) را یکی بالا ببر تا گوشی‌های نصب‌شده زودتر پوستهٔ جدید را بردارند (کد‌ها network-first هستند، پس معمولاً لازم نمی‌شود).
- CSP در `shakhegav-headers.conf` هیچ دامنهٔ خارجی ندارد؛ اگر روزی منبع خارجی اضافه شد باید همان‌جا باز شود.
- `X-Robots-Tag` عمداً نیست تا لندینگ ایندکس شود.
- اسکرین‌شات‌های `assets/shots/*.jpg` از نسخهٔ ریلیز تخت (نسخهٔ ۳٫۱) روی امولاتور گرفته شده‌اند: `home`, `apps`, `ledger`, `calendar` (۵۴۰×۹۶۰).
