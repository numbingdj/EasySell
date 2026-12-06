# Preserve line numbers for Crashlytics / debugging
-keepattributes SourceFile,LineNumberTable,Signature,*Annotation*

# Retrofit / OkHttp / Gson models
-keepclassmembers,allowobfuscation class * {
  @com.google.gson.annotations.SerializedName <fields>;
}
-keep class com.easysell.paymentadmin.model.** { *; }
-keep class com.easysell.Catalogue { *; }
-keep class com.easysell.Product { *; }
-keep class com.easysell.ProductVariant { *; }
-keep class com.easysell.PriceSlab { *; }
-keep class com.easysell.Dimension { *; }
-keep class com.easysell.MediaItem { *; }
-keep class com.easysell.SellerProfile { *; }
-keep class com.easysell.Order { *; }
-keep class com.easysell.Order$** { *; }
-keep class com.easysell.OrderItem { *; }
-keep class com.easysell.OrderItem$** { *; }
-keep class com.easysell.UserRequest { *; }
-keep class com.easysell.RewardClaimRequest { *; }

# Keep @Keep annotated members & ViewModels instantiated by ViewModelProvider
-keep @androidx.annotation.Keep class * { *; }
-keepclassmembers class * {
  @androidx.annotation.Keep *;
}
-keep class com.easysell.viewmodel.** { <init>(...); }

# Suppress harmless warnings from third-party libraries
-dontwarn okhttp3.**
-dontwarn okio.**
-dontwarn retrofit2.**
