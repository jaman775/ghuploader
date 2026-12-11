# Add project-specific R8 rules here (e.g. for Retrofit/Moshi models once the GitHub API layer is added).
-dontwarn okhttp3.internal.platform.**
-dontwarn org.conscrypt.**
-dontwarn org.bouncycastle.**
-dontwarn org.openjsse.**

# security-crypto (Tink) references compile-time-only annotations that are not shipped
-dontwarn com.google.errorprone.annotations.**
-dontwarn javax.annotation.**
-dontwarn javax.annotation.concurrent.**
