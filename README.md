# GitHub Uploader

GitHub-এর ডার্ক ডিজাইনের একটা ছোট Android অ্যাপ। ZIP বা ফোল্ডার থেকে পুরো প্রজেক্ট এক ক্লিকে GitHub-এ আপলোড, রিপ্লেস বা ডিলিট করে।

- সাইজ ছোট রাখতে: শুধু OkHttp নির্ভরতা, R8 দিয়ে ছোট করা release APK
- বিল্ড: `main`-এ push করলেই GitHub Actions চলে → Actions → Artifacts → GitHubUploader-apk
- টোকেন (Classic): repo, delete_repo, workflow
- টুলচেইন: AGP 8.13.0, Gradle 8.13, Kotlin 2.0.21, JDK 17, minSdk 26
