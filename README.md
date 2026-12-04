# CHATORA | چتورا

Persian RTL Android anonymous chat app for adults (18+).

## V1 scope (approved)

ثبت‌نام و پروفایل، چت ناشناس تصادفی، فیلتر جنسیت، فیلتر سن، فیلتر شهر، چت متنی آنلاین، لیست دوستان، حالت روح، کشف هویت دوطرفه، سیستم سکه، دعوت دوستان، اعلان گوشی، پنل مدیریت، حالت تاریک و روشن، گزارش و مسدودسازی، کنترل سن و امنیت، اتصال براساس علایق، اتاق گفت‌وگوی عمومی، بازی دونفره، دستیار هوش مصنوعی، پیام صوتی، ارسال تصویر، اشتراک VIP.

## Architecture
Android Kotlin / Compose; Cloudflare Workers + Durable Objects + D1; R2 for media; FCM notifications; GitHub Actions for builds.

## Current milestone
Closed technical beta: HTTPS registration with operator-provided beta key, in-memory bearer session and WebSocket matchmaking/text chat are wired to the deployed Worker. Only synthetic adult test profiles are permitted. No payments, public registration, verified age assurance or public launch. Test two devices with different aliases and compatible filters; enter the beta key on device, never in source. The APK contains no beta/admin secret.

## Build
GitHub Actions > Build Android preview > artifact CHATORA-signed (requires signing secrets). Locally with JDK 17, Android SDK 35 and Gradle 8.9: `cd android && gradle :app:assembleDebug`.

## APK signing
Keep application ID com.chatora.app stable. CI uses its workflow run number as versionCode and signs with the fixed chatora key after compiling an unsigned release. Configure Actions secrets CHATORA_KEYSTORE_BASE64 and CHATORA_KEYSTORE_PASSWORD. Never commit private keys or passwords. The public SHA-256 certificate fingerprint is eb071145d08826779f7c26d44b419f12a6beb24c21927a90f0c12b5c0dd92d2e. Builds reject different keys. Preserve the workflow run number sequence and private key across releases. Local debug builds use a different key and are not update-compatible with signed releases.
