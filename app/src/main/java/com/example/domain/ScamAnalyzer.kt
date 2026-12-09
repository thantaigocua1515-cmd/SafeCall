package com.example.domain

import java.text.Normalizer
import java.util.Locale

data class CachedBlacklistRecord(
    val normalizedPhone: String,
    val displayPhone: String,
    val category: ScamCategory,
    val riskLevel: RiskLevel,
    val description: String,
    val reportCount: Long
)

object ScamAnalyzer {

    private data class PatternRule(
        val keywords: List<String>,
        val category: ScamCategory,
        val weight: Int,
        val reasonVi: String
    )

    private val smsRules: List<PatternRule> = listOf(
        PatternRule(
            keywords = listOf(
                "ma otp", "nhap otp", "cung cap otp", "gui ma xac thuc",
                "xac minh sinh trac", "cap nhat sinh trac", "tai khoan bi khoa",
                "tai khoan ngan hang bi dinh chi", "khoa the tam thoi",
                "dang nhap bat thuong", "cap nhat thong tin the"
            ),
            category = ScamCategory.BANK_OTP,
            weight = 48,
            reasonVi = "Yêu cầu mã OTP, xác minh sinh trắc học hoặc cảnh báo khóa tài khoản ngân hàng giả mạo."
        ),
        PatternRule(
            keywords = listOf(
                "cong an", "vien kiem sat", "toa an", "lenh bat", "trieu tap",
                "phat nguoi", "cuc thue", "vneid muc 2", "dinh danh dien tu",
                "cai dat app dich vu cong", "file apk"
            ),
            category = ScamCategory.IMPERSONATION,
            weight = 52,
            reasonVi = "Có dấu hiệu giả danh cơ quan công an, thuế, tòa án hoặc dịch vụ công."
        ),
        PatternRule(
            keywords = listOf(
                "viec nhe luong cao", "cong tac vien", "chot don", "lam nhiem vu",
                "nap tien nhan hoa hong", "tang tuong tac", "hoa hong moi ngay",
                "tuyen ctv tai nha", "thu nhap 500k", "thu nhap 1 trieu"
            ),
            category = ScamCategory.JOB_SCAM,
            weight = 44,
            reasonVi = "Nội dung mời chào việc nhẹ lương cao, chốt đơn hoặc nạp tiền làm nhiệm vụ."
        ),
        PatternRule(
            keywords = listOf(
                "trung thuong", "chuc mung quy khach trung", "nhan qua mien phi",
                "qua tri an", "hoan thanh phi nhan thuong", "giai thuong tri gia"
            ),
            category = ScamCategory.PRIZE_SCAM,
            weight = 40,
            reasonVi = "Thông báo trúng thưởng hoặc nhận quà bất thường kèm yêu cầu thao tác."
        ),
        PatternRule(
            keywords = listOf(
                "vay khong the chap", "giai ngan trong 5 phut", "ho tro no xau",
                "vay sieu toc", "chuyen phi ho so", "khong can chung minh thu nhap"
            ),
            category = ScamCategory.LOAN_SHARK,
            weight = 38,
            reasonVi = "Quảng cáo vay tiền siêu tốc, hỗ trợ nợ xấu hoặc tín dụng đen."
        ),
        PatternRule(
            keywords = listOf(
                "chuyen khoan ngay", "gap lam", "dung goi lai", "muon tien gap",
                "nap the cao", "click ngay", "truy cap gap"
            ),
            category = ScamCategory.PHISHING_SMS,
            weight = 28,
            reasonVi = "Ngôn ngữ thúc ép hành động khẩn cấp hoặc yêu cầu chuyển tiền ngay."
        )
    )

    private val suspiciousUrlRegex = Regex(
        pattern = """(https?://[^\s]+|www\.[^\s]+|\b[a-z0-9\-]+\.(xyz|top|click|vip|icu|buzz|gq|tk|ml|cf|work|loan|cc|pw)\b)""",
        option = RegexOption.IGNORE_CASE
    )

    private val shortenedLinkRegex = Regex(
        pattern = """\b(bit\.ly|tinyurl\.com|t\.ly|cutt\.ly|rb\.gy|shorturl\.at|is\.gd|s\.id)/[^\s]+""",
        option = RegexOption.IGNORE_CASE
    )

    private val ipLinkRegex = Regex(
        pattern = """https?://\d{1,3}(\.\d{1,3}){3}""",
        option = RegexOption.IGNORE_CASE
    )

    private val fakeBrandUrlHintRegex = Regex(
        pattern = """(vietcombank|vcb|techcombank|mbbank|bidv|agribank|vpbank|acb|sacombank|momo|zalopay|vneid|dichvucong|vnpost)[a-z0-9\-]*\.(xyz|top|click|vip|icu|info|online|site|club|net|cc|co)""",
        option = RegexOption.IGNORE_CASE
    )

    private val suspiciousInternationalPrefixes = listOf(
        "+224", "+232", "+252", "+269", "+375", "+381", "+881", "+882"
    )

    fun analyzePhoneNumber(
        rawPhone: String,
        cachedRecord: CachedBlacklistRecord?
    ): ScanResult {
        val normalized = PhoneNormalizer.normalize(rawPhone)
        val display = PhoneNormalizer.formatForDisplay(rawPhone)
        val reasons = mutableListOf<String>()
        var score = 0
        var category = ScamCategory.OTHER
        var reportCount = 0L
        var matchedDesc: String? = null

        if (cachedRecord != null) {
            reportCount = cachedRecord.reportCount
            category = cachedRecord.category
            matchedDesc = cachedRecord.description
            val communityWeight = when {
                cachedRecord.riskLevel == RiskLevel.DANGER || cachedRecord.reportCount >= 3L -> 85
                cachedRecord.reportCount >= 2L -> 72
                else -> 58
            }
            score += communityWeight
            reasons.add(
                "Số điện thoại có trong danh sách đen cộng đồng (${cachedRecord.reportCount} lượt báo cáo — ${cachedRecord.category.shortLabelVi})."
            )
            if (cachedRecord.description.isNotBlank()) {
                reasons.add("Ghi chú cộng đồng: \"${cachedRecord.description}\"")
            }
        }

        if (suspiciousInternationalPrefixes.any { normalized.startsWith(it) }) {
            score = (score + 42).coerceAtMost(100)
            if (category == ScamCategory.OTHER) category = ScamCategory.SPAM_CALL
            reasons.add("Đầu số quốc tế thuộc nhóm rủi ro cao thường bị lợi dụng nháy máy / lừa đảo cước.")
        }

        val finalScore = score.coerceIn(0, 100)
        val riskLevel = when {
            finalScore >= 70 || cachedRecord?.riskLevel == RiskLevel.DANGER -> RiskLevel.DANGER
            finalScore >= 35 || cachedRecord != null -> RiskLevel.SUSPICIOUS
            else -> RiskLevel.SAFE
        }

        if (reasons.isEmpty()) {
            reasons.add("Chưa ghi nhận báo cáo lừa đảo nào từ cộng đồng đối với số điện thoại này.")
        }

        return ScanResult(
            normalizedPhone = normalized,
            displayPhone = display,
            riskLevel = riskLevel,
            riskScore = finalScore,
            category = category,
            reasons = reasons,
            communityReportCount = reportCount,
            matchedCommunityDescription = matchedDesc,
            isSmsScan = false
        )
    }

    fun analyzeCallLogEntry(
        rawPhone: String,
        contactName: String?,
        callTypeLabel: String,
        cachedRecord: CachedBlacklistRecord?
    ): ScanResult {
        val base = analyzePhoneNumber(rawPhone, cachedRecord)
        if (base.riskLevel == RiskLevel.SAFE && !contactName.isNullOrBlank()) {
            return base.copy(
                reasons = listOf(
                    "Số đã lưu trong danh bạ ($contactName) • $callTypeLabel — không có trong danh sách đen."
                )
            )
        }
        return base
    }

    fun analyzeSms(
        rawSender: String,
        messageBody: String,
        cachedRecord: CachedBlacklistRecord?
    ): ScanResult {
        val normalizedPhone = PhoneNormalizer.normalize(rawSender)
        val displayPhone = if (normalizedPhone.isNotEmpty()) {
            PhoneNormalizer.formatForDisplay(rawSender)
        } else {
            rawSender.trim().ifEmpty { "Người gửi ẩn danh" }
        }

        val reasons = mutableListOf<String>()
        var score = 0
        var primaryCategory = ScamCategory.OTHER
        var topWeight = 0
        var reportCount = 0L
        var matchedDesc: String? = null

        if (cachedRecord != null) {
            reportCount = cachedRecord.reportCount
            matchedDesc = cachedRecord.description
            val w = if (cachedRecord.riskLevel == RiskLevel.DANGER) 65 else 45
            score += w
            topWeight = w
            primaryCategory = cachedRecord.category
            reasons.add(
                "Số người gửi nằm trong danh sách đen cộng đồng (${cachedRecord.reportCount} lượt báo cáo)."
            )
        }

        val folded = stripVietnameseDiacritics(messageBody).lowercase(Locale.ROOT)

        if (fakeBrandUrlHintRegex.containsMatchIn(messageBody)) {
            score += 55
            if (55 > topWeight) {
                topWeight = 55
                primaryCategory = ScamCategory.PHISHING_SMS
            }
            reasons.add("Phát hiện tên miền giả mạo thương hiệu ngân hàng / ví điện tử / cơ quan nhà nước.")
        }

        if (ipLinkRegex.containsMatchIn(messageBody)) {
            score += 45
            if (45 > topWeight) {
                topWeight = 45
                primaryCategory = ScamCategory.PHISHING_SMS
            }
            reasons.add("Tin nhắn chứa liên kết trỏ trực tiếp tới địa chỉ IP đáng ngờ.")
        } else if (shortenedLinkRegex.containsMatchIn(messageBody)) {
            score += 34
            if (34 > topWeight) {
                topWeight = 34
                primaryCategory = ScamCategory.PHISHING_SMS
            }
            reasons.add("Tin nhắn chứa đường link rút gọn che giấu trang đích.")
        } else if (suspiciousUrlRegex.containsMatchIn(messageBody)) {
            score += 24
            if (primaryCategory == ScamCategory.OTHER) {
                primaryCategory = ScamCategory.PHISHING_SMS
            }
            reasons.add("Tin nhắn chứa đường dẫn lạ cần cẩn trọng trước khi bấm.")
        }

        for (rule in smsRules) {
            if (rule.keywords.any { kw -> folded.contains(kw) }) {
                score += rule.weight
                if (rule.weight > topWeight) {
                    topWeight = rule.weight
                    primaryCategory = rule.category
                }
                reasons.add(rule.reasonVi)
            }
        }

        val finalScore = score.coerceIn(0, 100)
        val riskLevel = when {
            finalScore >= 65 -> RiskLevel.DANGER
            finalScore >= 30 -> RiskLevel.SUSPICIOUS
            else -> RiskLevel.SAFE
        }

        if (reasons.isEmpty()) {
            reasons.add("Không phát hiện dấu hiệu lừa đảo hay đường dẫn độc hại trong nội dung tin nhắn.")
        }

        return ScanResult(
            normalizedPhone = normalizedPhone.ifEmpty { displayPhone },
            displayPhone = displayPhone,
            riskLevel = riskLevel,
            riskScore = finalScore,
            category = primaryCategory,
            reasons = reasons.distinct(),
            communityReportCount = reportCount,
            matchedCommunityDescription = matchedDesc,
            isSmsScan = true,
            messageSnippet = messageBody.trim().take(480)
        )
    }

    private fun stripVietnameseDiacritics(input: String): String {
        val replacedD = input.replace('đ', 'd').replace('Đ', 'D')
        val normalized = Normalizer.normalize(replacedD, Normalizer.Form.NFD)
        return normalized.replace(Regex("\\p{InCombiningDiacriticalMarks}+"), "")
    }
}
