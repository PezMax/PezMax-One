# PezMax One · R8 规则
# release 开 minify + 资源压缩。本应用不靠反射：JSON 全部在 core 里按键手读（model/Payloads.kt），
# 没有 @Serializable 类、没有 Gson / Retrofit 接口；OkHttp 与 kotlinx 的规则随各自 AAR / JAR 自带。
# 以后真引入了反射型库，再在这里补 keep，并写清是哪个库、哪条崩溃促成的。

# release 崩溃栈能定位到源码行。
-keepattributes SourceFile, LineNumberTable
-renamesourcefileattribute SourceFile
