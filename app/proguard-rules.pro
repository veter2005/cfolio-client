# Retrofit и kotlinx.serialization поставляют свои правила R8; здесь — страховка для моделей API.
-keep,includedescriptorclasses class cc.vmukha.cfolio.data.**$$serializer { *; }
-keepclassmembers class cc.vmukha.cfolio.data.** {
    *** Companion;
    kotlinx.serialization.KSerializer serializer(...);
}
# Интерфейс Retrofit и generic-сигнатуры suspend-функций
-keep interface cc.vmukha.cfolio.data.CfolioApi { *; }
-keepattributes Signature, InnerClasses, EnclosingMethod, RuntimeVisibleAnnotations, AnnotationDefault
-keep,allowobfuscation,allowshrinking class kotlin.coroutines.Continuation
-keep,allowobfuscation,allowshrinking class retrofit2.Response
