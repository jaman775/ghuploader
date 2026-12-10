# GitHub Uploader

একটা Android অ্যাপ (Kotlin, সাধারণ Views): ZIP বা ফোল্ডার থেকে পুরো প্রজেক্ট এক ক্লিকে GitHub-এ আপলোড, রিপ্লেস বা ডিলিট করে।

## GitHub-এ বিল্ড
`main` ব্রাঞ্চে push করলেই GitHub Actions চলে (Actions ট্যাব)।
বিল্ড শেষে রান পেজের নিচে **Artifacts → GitHubUploader-debug-apk** থেকে APK নামান।

## টোকেন
Classic Personal Access Token, অনুমতি: `repo`, `delete_repo`, আর `.github/workflows` আপলোডের জন্য `workflow`।

## টুলচেইন
AGP 8.13.0 • Gradle 8.13 • Kotlin 2.0.21 • JDK 17 • compileSdk 34 • minSdk 24
