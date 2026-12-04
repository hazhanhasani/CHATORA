# CHATORA | چتورا

Persian RTL Android anonymous chat app for adults (18+).

## V1 scope (approved)

ثبت‌نام و پروفایل، چت ناشناس تصادفی، فیلتر جنسیت، فیلتر سن، فیلتر شهر، چت متنی آنلاین، لیست دوستان، حالت روح، کشف هویت دوطرفه، سیستم سکه، دعوت دوستان، اعلان گوشی، پنل مدیریت، حالت تاریک و روشن، گزارش و مسدودسازی، کنترل سن و امنیت، اتصال براساس علایق، اتاق گفت‌وگوی عمومی، بازی دونفره، دستیار هوش مصنوعی، پیام صوتی، ارسال تصویر، اشتراک VIP.

## Architecture
Android Kotlin / Compose; Cloudflare Workers + Durable Objects + D1; R2 for media; FCM notifications; GitHub Actions for builds.

## Android 1.0.0 candidate
Android uses the passwordless guest API deployed to the CHATORA Worker. Guest sessions are stored with Android Keystore encryption and restored on the same handset. Each account gets a private recovery code at registration. Existing signed-in accounts can generate a recovery code in Profile. Saving that code outside the app enables account restoration after reinstall or on a new device. Lost codes cannot be recovered without a still-signed-in device. Chat remains gated on independently verified adult status. Merely declaring a birth age during signup does not unlock chat. The app is a release candidate until real-device checks, an operational age-verification and moderation process, and disclosure and account-deletion flows are ready.

## Build
GitHub Actions > Build Android APK > artifact CHATORA-signed (requires signing secrets). Locally with JDK 17, Android SDK 35 and Gradle 8.9: `cd android && gradle :app:assembleDebug`.

## APK signing
Keep application ID com.chatora.app stable. CI uses its workflow run number as versionCode and signs with the fixed chatora key after compiling an unsigned release. Configure Actions secrets CHATORA_KEYSTORE_BASE64 and CHATORA_KEYSTORE_PASSWORD. Never commit private keys or passwords. The public SHA-256 certificate fingerprint is eb071145d08826779f7c26d44b419f12a6beb24c21927a90f0c12b5c0dd92d2e. Builds reject different keys. Preserve the workflow run number sequence and private key across releases. Local debug builds use a different key and are not update-compatible with signed releases.


## Sideloaded Android updates
Android checks GitHub's latest stable release for a tag of the form `android-v1.0.<patch>-<versionCode>`. The Android version name advances automatically using the existing workflow run number minus five (build 5 = 1.0.0, build 6 = 1.0.1). The release must contain exactly the signed `CHATORA.apk` asset. Use the actual workflow run number recorded in the APK as `versionCode`, not the Actions run ID. Publish only verified artifacts from the approved release commit; do not promote a candidate by publishing its APK as latest. GitHub must report the asset's SHA-256 digest. The app verifies the asset size, SHA-256, application ID, version code and permanent signing certificate before handing the APK to Android's installer. Users must approve installation. Install the first build with the updater over the previous signed build manually; it cannot add updating functionality to an already installed binary.

Before public release, validate the signed upgrade on two physical devices without removing the existing app; reopen the app to verify session persistence and reinstall once to verify recovery using the displayed code; confirm an unverified account cannot match; use independently verified adult accounts to test matchmaking, messages, block and report; and verify the in-app check, download and installation using a newer signed APK. Preserve the existing package ID and signing key.
