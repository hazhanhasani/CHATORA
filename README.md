# CHATORA | چتورا

Persian RTL Android anonymous chat app for adults (18+).

## V1 scope (approved)

ثبت‌نام و پروفایل، چت ناشناس تصادفی، فیلتر جنسیت، فیلتر سن، فیلتر شهر، چت متنی آنلاین، لیست دوستان، حالت روح، کشف هویت دوطرفه، سیستم سکه، دعوت دوستان، اعلان گوشی، پنل مدیریت، حالت تاریک و روشن، گزارش و مسدودسازی، کنترل سن و امنیت، اتصال براساس علایق، اتاق گفت‌وگوی عمومی، بازی دونفره، دستیار هوش مصنوعی، پیام صوتی، ارسال تصویر، اشتراک VIP.

## Architecture
Android Kotlin / Compose; Cloudflare Workers + Durable Objects + D1; R2 for media; FCM notifications; GitHub Actions for builds.

## Current milestone
Offline UI prototype. No live chat, authentication, payment or server is deployed. Do not enter real personal data. Age assurance, consent, moderation and abuse reporting must work before public release.

## Build
GitHub Actions > Build Android preview > artifact CHATORA-debug. Locally with JDK 17, Android SDK 35 and Gradle 8.9: `cd android && gradle :app:assembleDebug`.
