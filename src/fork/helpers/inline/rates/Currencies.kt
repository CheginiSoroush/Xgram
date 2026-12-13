// xgram: currency symbols/words recognized by the inline parser, ported from exteraGram (GPLv3)
// GRAM/TON entries now resolve to our ExchangeRates TON code; Persian words added for our users
package com.xgram.helpers.inline.rates

import com.xgram.helpers.inline.math.MathUnit

import java.util.Currency
import java.util.Locale

object Currencies {

    const val FALLBACK = "USD"
    const val STARS = "XTR"
    const val TON = "TON"

    private val symbols = mapOf(
        '$' to "USD",
        '€' to "EUR",
        '₽' to "RUB",
        '£' to "GBP",
        '¥' to "JPY",
        '₸' to "KZT",
        '₴' to "UAH",
        '₺' to "TRY",
        '₹' to "INR",
        '₪' to "ILS",
        '₩' to "KRW",
        '₾' to "GEL",
        '₼' to "AZN",
        '֏' to "AMD",
        '₫' to "VND",
        '฿' to "THB",
        '₱' to "PHP",
        '₦' to "NGN",
        '₿' to "BTC",
        '⭐' to STARS,
        '★' to STARS
    )

    private val labels: Map<String, String> = symbols.entries
        .filter { it.value != "BTC" && it.key != '★' }
        .associate { it.value to it.key.toString() }

    private val lowercaseCodes = setOf(
        "usd", "eur", "rub", "gbp", "kzt", "uah", "byn", "cny", "jpy", "pln", "czk", "aed", "inr", "ils",
        "chf", "cad", "aud", "uzs", "kgs", "azn", "krw", "thb", "vnd", "sgd", "hkd", "brl", "mxn", "sek",
        "huf", "btc", "eth", "usdt", "xtr", "irr"
    )

    private val conversions = setOf("в", "to", "in", "به", "در")

    private val words: Map<String, String> = buildMap {
        fun add(code: String, vararg forms: String) = forms.forEach { put(it, code) }
        add(
            "USD", "доллар", "доллара", "долларов", "доллары", "долларах", "долл",
            "бакс", "бакса", "баксов", "баксы", "баксах", "dollar", "dollars", "buck", "bucks",
            "دلار", "دلارها"
        )
        add("EUR", "евро", "euro", "euros", "یورو", "یوروها")
        add("RUB", "рубль", "рубля", "рублей", "рубли", "рублях", "руб", "р", "ruble", "rubles", "rouble", "roubles", "روبل")
        add("GBP", "фунт", "фунта", "фунтов", "фунты", "фунтах", "پوند", "پوندها")
        add("KZT", "тенге", "tenge", "تنگه")
        add("UAH", "гривна", "гривны", "гривен", "гривнах", "грн", "hryvnia", "hryvnias")
        add("CNY", "юань", "юаня", "юаней", "юани", "юанях", "yuan", "یوان")
        add("JPY", "иена", "иены", "иен", "иенах", "йена", "йены", "йен", "йенах", "yen", "ین")
        add("TRY", "лира", "лиры", "лир", "лирах", "lira", "liras", "لیر", "لیرها")
        add("PLN", "злотый", "злотого", "злотых", "злотые", "zloty", "zlotys", "zł")
        add("CZK", "kč")
        add("INR", "рупия", "рупии", "рупий", "рупиях", "rupee", "rupees", "روپیه")
        add("ILS", "шекель", "шекеля", "шекелей", "шекели", "шекелях", "shekel", "shekels", "شکل")
        add("CHF", "франк", "франка", "франков", "франки", "франках", "franc", "francs", "فرانک")
        add("AED", "дирхам", "дирхама", "дирхамов", "дирхамы", "дирхамах", "dirham", "dirhams", "درهم", "دیرهم")
        add("THB", "бат", "бата", "батов", "баты", "батах", "baht", "بات")
        add("GEL", "лари", "lari", "لاری")
        add("AMD", "драм", "драмов", "драмы", "драмах", "dram", "drams", "درام")
        add("UZS", "сум", "сумов", "сумы", "сумах", "سوم")
        add("KGS", "сом", "сомов", "сомах", "som")
        add(
            "BTC", "биткоин", "биткоина", "биткоинов", "биткоины", "биткоинах",
            "биткойн", "биткойна", "биткойнов", "биткойны", "биткойнах", "bitcoin", "bitcoins",
            "بیت‌کوین", "بیت کوین"
        )
        add("ETH", "эфириум", "эфириума", "эфириумов", "эфириумах", "ethereum", "ether", "اتریوم")
        add(
            TON, "gram", "grams", "грам", "грама", "грамов", "грамы", "грамах",
            "ton", "тон", "тона", "тонов", "тонах", "toncoin", "toncoins", "тонкоин", "тонкоина", "тонкоинов",
            "تون", "تون‌کوین"
        )
        add("USDT", "tether", "تتر")
        add("IRR", "ریال", "rial", "rials", "ریال ایران")
        add(
            STARS, "звезда", "звезды", "звёзды", "звезд", "звёзд", "звездах", "звёздах", "звездами", "звёздами",
            "звезду", "star", "stars", "ستاره", "ستاره‌ها"
        )
    }

    val symbolChars: Set<Char> = symbols.keys

    fun isConversion(word: String): Boolean = word.lowercase(Locale.ROOT) in conversions

    fun symbol(c: Char, rates: CurrencyRates): MathUnit? {
        val code = symbols[c] ?: return null
        return if (rates.supports(code)) MathUnit(code, if (code == STARS) label(code) else c.toString()) else null
    }

    fun word(word: String, rates: CurrencyRates): MathUnit? {
        val lower = word.lowercase(Locale.ROOT)
        val alias = words[lower]
        val code = when {
            alias != null -> alias
            word.all { it in 'A'..'Z' } -> word
            lower in lowercaseCodes -> lower.uppercase(Locale.ROOT)
            else -> return null
        }
        if (!rates.supports(code)) {
            return null
        }
        return MathUnit(code, if (alias != null) label(code) else code)
    }

    fun unit(code: String): MathUnit = MathUnit(code, label(code))

    fun fractionDigits(code: String): Int = if (code == STARS) 0 else try {
        Currency.getInstance(code).defaultFractionDigits
    } catch (e: IllegalArgumentException) {
        -1
    }

    private fun label(code: String): String = labels[code] ?: code
}
