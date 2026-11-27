package com.textsnap.app.card

data class BusinessCardData(
    val fullName: String = "",
    val jobTitle: String = "",
    val company: String = "",
    val phone: String = "",
    val email: String = "",
    val website: String = "",
    val address: String = "",
    val rawText: String = ""
)

object BusinessCardParser {

    private val emailRegex = Regex("[a-zA-Z0-9._%+-]+@[a-zA-Z0-9.-]+\\.[a-zA-Z]{2,}")
    private val websiteRegex = Regex(
        "(?:https?://)?(?:www\\.)?[a-zA-Z0-9-]+\\.[a-zA-Z]{2,}(?:/[\\w./?%&=-]*)?",
        RegexOption.IGNORE_CASE
    )
    private val phoneRegex = Regex("(?:\\+?\\d[\\d\\s().-]{6,}\\d|[০-৯+][০-৯\\s().-]{6,}[০-৯])")

    private val titleKeywords = listOf(
        "ceo", "cto", "cfo", "coo", "founder", "co-founder", "director", "manager",
        "engineer", "developer", "designer", "architect", "consultant", "officer",
        "executive", "specialist", "lead", "head", "president", "vp", "professor",
        "lecturer", "doctor", "advocate", "analyst", "coordinator",
        "ব্যবস্থাপক", "পরিচালক", "প্রকৌশলী", "কর্মকর্তা"
    )

    private val companyKeywords = listOf(
        "ltd", "limited", "inc", "llc", "corp", "corporation", "technologies",
        "solutions", "systems", "group", "bank", "university", "college",
        "institute", "studio", "agency", "enterprises", "industries", "pvt",
        "লিমিটেড", "ব্যাংক", "বিশ্ববিদ্যালয়"
    )

    private val addressKeywords = listOf(
        "road", "rd", "street", "st", "avenue", "ave", "house", "floor", "suite",
        "block", "sector", "dhaka", "chattogram", "rajshahi", "sylhet", "khulna",
        "bangladesh", "zip", "postal", "রোড", "বাড়ি", "তলা", "ঢাকা", "বাংলাদেশ"
    )

    fun parse(rawText: String): BusinessCardData {
        val lines = rawText.lines()
            .map { it.trim() }
            .filter { it.isNotEmpty() }

        var email = ""
        var website = ""
        var phone = ""
        var jobTitle = ""
        var company = ""
        val addressLines = mutableListOf<String>()
        val remainingLines = mutableListOf<String>()

        for (line in lines) {
            val emailMatch = emailRegex.find(line)
            if (email.isEmpty() && emailMatch != null) {
                email = emailMatch.value
                continue
            }

            val phoneMatch = phoneRegex.find(line)
            if (phone.isEmpty() && phoneMatch != null && !line.contains("@")) {
                phone = phoneMatch.value.trim()
                continue
            }

            val webMatch = websiteRegex.find(line)
            if (website.isEmpty() && webMatch != null && !line.contains("@")) {
                website = webMatch.value
                continue
            }

            val lower = line.lowercase()
            if (jobTitle.isEmpty() && titleKeywords.any { lower.contains(it) }) {
                jobTitle = line
                continue
            }

            if (company.isEmpty() && companyKeywords.any { lower.contains(it) }) {
                company = line
                continue
            }

            if (addressKeywords.any { lower.contains(it) } || line.count { it == ',' } >= 2) {
                addressLines.add(line)
                continue
            }

            remainingLines.add(line)
        }

        val fullName = remainingLines.firstOrNull().orEmpty()
        if (company.isEmpty() && remainingLines.size > 1) {
            company = remainingLines[1]
        }

        return BusinessCardData(
            fullName = fullName,
            jobTitle = jobTitle,
            company = company,
            phone = phone,
            email = email,
            website = website,
            address = addressLines.joinToString(", "),
            rawText = rawText
        )
    }
}
