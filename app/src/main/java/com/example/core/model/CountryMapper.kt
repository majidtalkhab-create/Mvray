package com.example.core.model

object CountryMapper {

    private val countries = listOf(
        CountryInfo("DE", "🇩🇪", "آلمان", "Germany"),
        CountryInfo("NL", "🇳🇱", "هلند", "Netherlands"),
        CountryInfo("US", "🇺🇸", "آمریکا", "United States"),
        CountryInfo("GB", "🇬🇧", "انگلستان", "United Kingdom"),
        CountryInfo("FR", "🇫🇷", "فرانسه", "France"),
        CountryInfo("FI", "🇫🇮", "فنلاند", "Finland"),
        CountryInfo("TR", "🇹🇷", "ترکیه", "Turkey"),
        CountryInfo("AE", "🇦🇪", "امارات", "UAE"),
        CountryInfo("CA", "🇨🇦", "کانادا", "Canada"),
        CountryInfo("SG", "🇸🇬", "سنگاپور", "Singapore"),
        CountryInfo("JP", "🇯🇵", "ژاپن", "Japan"),
        CountryInfo("SE", "🇸🇪", "سوئد", "Sweden"),
        CountryInfo("CH", "🇨🇭", "سوئیس", "Switzerland"),
        CountryInfo("AT", "🇦🇹", "اتریش", "Austria"),
        CountryInfo("PL", "🇵🇱", "لهستان", "Poland"),
        CountryInfo("IT", "🇮🇹", "ایتالیا", "Italy"),
        CountryInfo("ES", "🇪🇸", "اسپانیا", "Spain"),
        CountryInfo("AU", "🇦🇺", "استرالیا", "Australia"),
        CountryInfo("HK", "🇭🇰", "هنگ‌کنگ", "Hong Kong"),
        CountryInfo("KR", "🇰🇷", "کره جنوبی", "South Korea"),
        CountryInfo("IN", "🇮🇳", "هند", "India"),
        CountryInfo("IR", "🇮🇷", "ایران", "Iran"),
        CountryInfo("RU", "🇷🇺", "روسیه", "Russia"),
        CountryInfo("NO", "🇳🇴", "نروژ", "Norway"),
        CountryInfo("IE", "🇮🇪", "ایرلند", "Ireland"),
        CountryInfo("BE", "🇧🇪", "بلژیک", "Belgium"),
        CountryInfo("CZ", "🇨🇿", "جمهوری چک", "Czechia"),
        CountryInfo("BG", "🇧🇬", "بلغارستان", "Bulgaria"),
        CountryInfo("RO", "🇷🇴", "رومانی", "Romania"),
        CountryInfo("UA", "🇺🇦", "اوکراین", "Ukraine"),
        CountryInfo("DK", "🇩🇰", "دانمارک", "Denmark"),
        CountryInfo("PT", "🇵🇹", "پرتغال", "Portugal"),
        CountryInfo("GR", "🇬🇷", "یونان", "Greece"),
        CountryInfo("HU", "🇭🇺", "مجارستان", "Hungary"),
        CountryInfo("LU", "🇱🇺", "لوکزامبورگ", "Luxembourg"),
        CountryInfo("MD", "🇲🇩", "مولداوی", "Moldova"),
        CountryInfo("LV", "🇱🇻", "لتونی", "Latvia"),
        CountryInfo("LT", "🇱🇹", "لیتوانی", "Lithuania"),
        CountryInfo("EE", "🇪🇪", "استونی", "Estonia"),
        CountryInfo("BR", "🇧🇷", "برزیل", "Brazil"),
        CountryInfo("MX", "🇲🇽", "مکزیک", "Mexico"),
        CountryInfo("AR", "🇦🇷", "آرژانتین", "Argentina"),
        CountryInfo("ZA", "🇿🇦", "آفریقای جنوبی", "South Africa"),
        CountryInfo("TW", "🇹🇼", "تایوان", "Taiwan"),
        CountryInfo("MY", "🇲🇾", "مالزی", "Malaysia"),
        CountryInfo("TH", "🇹🇭", "تایلند", "Thailand"),
        CountryInfo("ID", "🇮🇩", "اندونزی", "Indonesia"),
        CountryInfo("VN", "🇻🇳", "ویتنام", "Vietnam"),
        CountryInfo("NZ", "🇳🇿", "نیوزیلند", "New Zealand"),
        CountryInfo("AM", "🇦🇲", "ارمنستان", "Armenia"),
        CountryInfo("GE", "🇬🇪", "گرجستان", "Georgia"),
        CountryInfo("AZ", "🇦🇿", "آذربایجان", "Azerbaijan"),
        CountryInfo("QA", "🇶🇦", "قطر", "Qatar"),
        CountryInfo("BH", "🇧🇭", "بحرین", "Bahrain"),
        CountryInfo("OM", "🇴🇲", "عمان", "Oman"),
        CountryInfo("KW", "🇰🇼", "کویت", "Kuwait"),
        CountryInfo("UN", "🌐", "بین‌المللی", "Global")
    )

    private val byCode = countries.associateBy { it.code }

    private val keywordMap = mapOf(
        "germany" to "DE", "frankfurt" to "DE", "falkenstein" to "DE", "hetzner" to "DE", "آلمان" to "DE", "🇩🇪" to "DE",
        "netherlands" to "NL", "amsterdam" to "NL", "هلند" to "NL", "🇳🇱" to "NL",
        "united states" to "US", "usa" to "US", "new york" to "US", "dallas" to "US", "miami" to "US", "آمریکا" to "US", "🇺🇸" to "US",
        "united kingdom" to "GB", "london" to "GB", "england" to "GB", "انگلستان" to "GB", "🇬🇧" to "GB",
        "france" to "FR", "paris" to "FR", "فرانسه" to "FR", "🇫🇷" to "FR",
        "finland" to "FI", "helsinki" to "FI", "فنلاند" to "FI", "🇫🇮" to "FI",
        "turkey" to "TR", "istanbul" to "TR", "ترکیه" to "TR", "🇹🇷" to "TR",
        "dubai" to "AE", "uae" to "AE", "امارات" to "AE", "🇦🇪" to "AE",
        "canada" to "CA", "toronto" to "CA", "کانادا" to "CA", "🇨🇦" to "CA",
        "singapore" to "SG", "سنگاپور" to "SG", "🇸🇬" to "SG",
        "japan" to "JP", "tokyo" to "JP", "ژاپن" to "JP", "🇯🇵" to "JP",
        "sweden" to "SE", "stockholm" to "SE", "سوئد" to "SE", "🇸🇪" to "SE",
        "switzerland" to "CH", "zurich" to "CH", "سوئیس" to "CH", "🇨🇭" to "CH",
        "austria" to "AT", "vienna" to "AT", "اتریش" to "AT", "🇦🇹" to "AT",
        "poland" to "PL", "warsaw" to "PL", "لهستان" to "PL", "🇵🇱" to "PL",
        "italy" to "IT", "milan" to "IT", "ایتالیا" to "IT", "🇮🇹" to "IT",
        "spain" to "ES", "madrid" to "ES", "اسپانیا" to "ES", "🇪🇸" to "ES",
        "australia" to "AU", "sydney" to "AU", "استرالیا" to "AU", "🇦🇺" to "AU",
        "hong kong" to "HK", "هنگ" to "HK", "🇭🇰" to "HK",
        "korea" to "KR", "seoul" to "KR", "کره" to "KR", "🇰🇷" to "KR",
        "india" to "IN", "mumbai" to "IN", "هند" to "IN", "🇮🇳" to "IN"
    )

    fun resolveByCode(code: String?, fallbackName: String = ""): CountryInfo {
        val clean = code?.uppercase()?.trim().orEmpty()
        byCode[clean]?.let { return it }
        if (clean.length == 2 && clean.all { it in 'A'..'Z' } && clean != "UN") {
            val label = fallbackName.ifBlank { clean }
            return CountryInfo(
                code = clean,
                flagEmoji = flagEmojiFromIsoCode(clean),
                nameFa = label,
                nameEn = label
            )
        }
        return byCode["UN"]!!
    }

    /** Converts any valid 2-letter ISO-3166 alpha-2 code (e.g. "DE") to its flag emoji (🇩🇪). */
    fun flagEmojiFromIsoCode(isoCode: String): String {
        val clean = isoCode.uppercase().trim()
        if (clean.length != 2 || !clean.all { it in 'A'..'Z' }) return "🌐"
        val first = Character.codePointAt(clean, 0) - 0x41 + 0x1F1E6
        val second = Character.codePointAt(clean, 1) - 0x41 + 0x1F1E6
        return String(Character.toChars(first)) + String(Character.toChars(second))
    }

    fun inferCountryCode(name: String, address: String): String {
        val combined = "$name $address".lowercase()
        for ((keyword, code) in keywordMap) {
            if (combined.contains(keyword)) return code
        }
        val tokenMatch = Regex("""(?:^|[\s\[\(\-_])([A-Z]{2})(?:$|[\s\]\)\-_0-9])""")
            .find(name.uppercase())
        if (tokenMatch != null) {
            val candidate = tokenMatch.groupValues[1]
            if (byCode.containsKey(candidate)) return candidate
        }
        val tld = address.lowercase().substringAfterLast('.', "").uppercase()
        if (tld.length == 2 && byCode.containsKey(tld)) return tld
        return "UN"
    }

    fun allCountries(): List<CountryInfo> = countries
}
