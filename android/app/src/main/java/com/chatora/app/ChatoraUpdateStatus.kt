package com.chatora.app

internal object ChatoraUpdateStatus {
    private val stableTag = Regex("android-v[0-9]+[.][0-9]+[.][0-9]+-([1-9][0-9]{0,8})")

    fun releaseCode(tag: String): Long? =
        stableTag.matchEntire(tag)?.groupValues?.get(1)?.toLongOrNull()

    fun hasPublishedChannel(status: Int): Boolean = when (status) {
        200 -> true
        404 -> false
        else -> error("Release lookup failed: $status")
    }

    fun noUpdateMessage(published: Boolean): String =
        if (published) "چتورا به‌روز است."
        else "هنوز نسخه‌ای در کانال به‌روزرسانی چتورا منتشر نشده است."
}
