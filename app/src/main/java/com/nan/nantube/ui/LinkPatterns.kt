package com.nan.nantube.ui

/**
 * YouTube thường hiển thị link không kèm "https://" (ví dụ "scriptblox.com/script/abc-123") nên regex chỉ
 * bắt "http(s)://" và "www." sẽ bỏ sót. Ở đây mọi tên miền dạng "xxx.com", "abc.gg/path" đều được nhận là link.
 * Chỉ nhận các đuôi tên miền phổ biến trong [TLDS] để không biến tên file ("anh.png", "node.js"), số phiên bản
 * hay câu viết dính chấm thành link. Thiếu đuôi nào thì thêm vào danh sách.
 */
object LinkPatterns {
    private val TLDS = listOf(
        "com", "net", "org", "io", "gg", "me", "co", "vn", "app", "dev", "xyz", "tv", "info", "biz", "edu", "gov",
        "us", "uk", "ly", "cc", "ai", "fm", "gl", "link", "site", "online", "store", "tech", "live", "pro", "club",
        "top", "cloud", "vip", "fun", "icu", "ru", "de", "jp", "kr", "cn", "fr", "ws", "lol", "wtf", "page", "space",
        "world", "shop", "blog", "games", "wiki", "id", "in", "th", "ph", "sg", "my", "tw", "hk", "au", "ca", "br"
    ).sortedByDescending { it.length }.joinToString("|")

    /**
     * Mẫu cho tên miền trần (không có nhóm bắt, an toàn để ghép vào regex có đánh số nhóm sẵn).
     * Không khớp khi đứng sau chữ/số/@/./- (tránh email và phần giữa một từ) hoặc khi đuôi còn nối tiếp chữ/số
     * ("abc.community" không bị cắt thành "abc.com"). [tail] là lớp ký tự cho phần đường dẫn phía sau.
     */
    fun bare(tail: String = "\\S"): String =
        "(?i:(?<![\\p{L}\\p{N}_@./-])(?:[a-z0-9](?:[a-z0-9-]*[a-z0-9])?\\.)+(?:$TLDS)" +
            "(?![\\p{L}\\p{N}-]|\\.[\\p{L}\\p{N}])(?::\\d{1,5})?(?:[/?#]$tail*)?)"

    /** Thêm "https://" nếu link chưa có scheme (www.xxx hoặc tên miền trần). */
    fun href(url: String): String =
        if (url.startsWith("http://", true) || url.startsWith("https://", true)) url else "https://$url"
}
