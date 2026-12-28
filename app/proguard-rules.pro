-keepattributes *Annotation*, InnerClasses, EnclosingMethod, Signature

-keep,allowoptimization,allowobfuscation public class * extends io.github.libxposed.api.XposedModule {
    public <init>();
}
-adaptresourcefilecontents META-INF/xposed/java_init.list

# DexKit 原生 JNI 入口
-keep class org.luckypray.dexkit.** { *; }

# FastKV
-keep class io.fastkv.** { *; }

# 自动生成的入口列表
-keep class com.haifeng.motionhub.core.hook.gen.** { *; }

-dontwarn io.github.libxposed.annotation.**
-dontwarn org.jetbrains.annotations.**
-dontwarn org.intellij.lang.annotations.**
-dontwarn androidx.compose.**

# miuix 全屏设置页：Dialog 中的 ComposeView owner 通过反射按类名设置
-keep class androidx.lifecycle.ViewTreeLifecycleOwner { *; }
-keep class androidx.lifecycle.ViewTreeViewModelStoreOwner { *; }
-keep class androidx.savedstate.ViewTreeSavedStateRegistryOwner { *; }
