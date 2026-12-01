package com.fengfeng.notebook.data.mail

/** 常见邮箱 SMTP 预设，用户也可以选“自定义”手填服务器和端口。 */
enum class MailProvider(
    val label: String,
    val host: String,
    val port: Int,
) {
    QQ("QQ邮箱", "smtp.qq.com", 465),
    MAIL_163("163邮箱", "smtp.163.com", 465),
    GMAIL("Gmail", "smtp.gmail.com", 465),
    CUSTOM("自定义", "", 465);

    companion object {
        fun fromKey(key: String): MailProvider =
            entries.firstOrNull { it.name == key } ?: QQ
    }
}

data class MailConfig(
    val provider: String = MailProvider.QQ.name,
    val host: String = MailProvider.QQ.host,
    val port: Int = MailProvider.QQ.port,
    val password: String = "",
    val zipPassword: String = "",
    val from: String = "",
    val to: String = "",
) {
    val configured: Boolean
        get() = host.isNotBlank() && port > 0 && password.isNotBlank() &&
            from.isNotBlank() && to.isNotBlank()
}
