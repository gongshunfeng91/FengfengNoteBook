# 正式包（R8）混淆规则。
#
# 依赖库（Hilt / Room / Retrofit / kotlinx.serialization / Tink / OkHttp）
# 都自带 consumer rules，这里只补「崩溃日志可定位」这类通用项。

# 保留行号与源文件名，线上崩溃堆栈才有意义
-keepattributes SourceFile,LineNumberTable
-renamesourcefileattribute SourceFile

# 注解与泛型签名（Retrofit 的 suspend 返回值、kotlinx.serialization 都要用）
-keepattributes Signature,InnerClasses,EnclosingMethod,*Annotation*

# ⚠️ Retrofit 接口的泛型参数类必须保留。
#
# 真实踩过的坑（1.0.1 正式包）：
#   `suspend fun deleteRecord(...): FeishuResponse<DeleteRecordData>`
# 里 DeleteRecordData 只出现在**泛型签名**中，字节码里没有直接引用，
# R8 认为它没用 → 删除该类 → 把签名改写成 `FeishuResponse<Object>`
# → 运行时 kotlinx.serialization 找不到 Object 的序列化器，报
#   「Unable to create converter for w2.o<java.lang.Object> for method a.f」
#
# 之前同类受害的还有：OAuthTokenData（登录）、SendMessageData（私信通知）、
# WikiNodeData（wiki 链接解析）—— 全都只在签名里出现过。
#
# 因此整包保留 DTO；允许混淆（签名会同步改写为混淆后的名字）。
-keep,allowobfuscation class com.fengfeng.notebook.network.dto.** { *; }

# JavaMail / Activation：SMTP 备份依赖反射加载协议实现
-keep class javax.mail.** { *; }
-keep class javax.activation.** { *; }
-keep class com.sun.mail.** { *; }
-dontwarn javax.mail.**
-dontwarn javax.activation.**
