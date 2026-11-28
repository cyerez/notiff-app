package com.rez.notif.classify

/**
 * Which bank an SMS sender (or a ledger account "<sender> <last 4>") belongs to: its name, brand color and
 * logo id (the logo is res/drawable-nodpi/bank_<id>.png, from github.com/amastaneh/IranianBankLogos).
 * Pure Kotlin, tested.
 */
object Banks {
    /** [hasLogo] false: the UI draws a circle in [color] with the first letter instead. */
    data class Bank(val id: String, val fa: String, val en: String, val color: Long, val hasLogo: Boolean = true)

    private class Rule(val bank: Bank, val words: List<String>)

    private fun b(id: String, fa: String, en: String, color: Long, vararg words: String, logo: Boolean = true) =
        Rule(Bank(id, fa, en, color, logo), words.toList())

    /** Order matters: longer names first ("توسعه صادرات" before "صادرات"). Words are compared without spaces/dots, lower case. */
    private val RULES = listOf(
        b("blu", "بلو", "Blu", 0xFF2F6BFF, "blu", "بلو", "989999987641", logo = false),
        b("edbi", "توسعه صادرات", "EDBI", 0xFF0D4C8B, "edbi", "toseesaderat", "توسعهصادرات"),
        b("taavon", "توسعه تعاون", "Tosee Taavon", 0xFF00753A, "ttbank", "taavon", "توسعهتعاون"),
        b("mehriran", "مهر ایران", "Mehr Iran", 0xFF00A859, "mehriran", "qmb", "مهرایران"),
        b("middleeast", "خاورمیانه", "Middle East", 0xFFF39200, "middleeast", "khavarmianeh", "خاورمیانه"),
        b("iranzamin", "ایران زمین", "Iran Zamin", 0xFF6A2C91, "iranzamin", "ایرانزمین"),
        b("novin", "اقتصاد نوین", "EN Bank", 0xFF7A1F5C, "eghtesad", "novin", "enbank", "اقتصادنوین"),
        b("pasargad", "پاسارگاد", "Pasargad", 0xFFE8A900, "pasargad", "bpi", "پاسارگاد", "5000114"),
        b("tejarat", "تجارت", "Tejarat", 0xFF1F3B8F, "tejarat", "تجارت"),
        b("mellat", "ملت", "Mellat", 0xFFE2262A, "mellat", "ملت"),
        b("melli", "ملی", "Melli", 0xFF0B4EA2, "melli", "bmi", "ملی"),
        b("sepah", "سپه", "Sepah", 0xFF0E4D92, "sepah", "سپه"),
        b("saderat", "صادرات", "Saderat", 0xFF283C8E, "saderat", "bsi", "صادرات"),
        b("saman", "سامان", "Saman", 0xFF1B9BD7, "saman", "سامان", "989999920000"),
        b("parsian", "پارسیان", "Parsian", 0xFF8B1E3F, "parsian", "پارسیان"),
        b("keshavarzi", "کشاورزی", "Keshavarzi", 0xFF2E8B57, "keshavarzi", "agribank", "bki", "کشاورزی"),
        b("maskan", "مسکن", "Maskan", 0xFFF58220, "maskan", "مسکن"),
        b("refah", "رفاه", "Refah", 0xFF3949AB, "refah", "رفاه"),
        b("ayandeh", "آینده", "Ayandeh", 0xFF6D2077, "ayandeh", "آینده"),
        b("karafarin", "کارآفرین", "Karafarin", 0xFF00875A, "karafarin", "کارآفرین"),
        b("sina", "سینا", "Sina", 0xFF0072BC, "sinabank", "banksina", "سینا"),
        b("shahr", "شهر", "Shahr", 0xFFD71920, "shahr", "بانکشهر"),
        b("dey", "دی", "Dey", 0xFF00838F, "daybank", "deybank", "bankdey", "bankday", "بانکدی"),
        b("resalat", "رسالت", "Resalat", 0xFF00A651, "resalat", "رسالت"),
        b("sarmayeh", "سرمایه", "Sarmayeh", 0xFF5B2C83, "sarmayeh", "سرمایه"),
        b("post", "پست بانک", "Post Bank", 0xFF00599C, "postbank", "پستبانک"),
        b("ansar", "انصار", "Ansar", 0xFF00796B, "ansar", "انصار"),
        b("ghavamin", "قوامین", "Ghavamin", 0xFF2E7D32, "ghavamin", "قوامین"),
        b("hekmat", "حکمت", "Hekmat", 0xFF1565C0, "hekmat", "حکمت"),
        b("tourism", "گردشگری", "Tourism", 0xFF00897B, "tourism", "gardeshgari", "گردشگری"),
        b("sanat", "صنعت و معدن", "Sanat Madan", 0xFF37474F, "sanatmadan", "bim", "صنعتومعدن"),
        b("melal", "ملل", "Melal", 0xFF1A237E, "melal", "ملل"),
        b("ivbb", "ایران و ونزوئلا", "Iran-Venezuela", 0xFFC62828, "ivbb", "ونزوئلا"),
    )

    /** Arabic letters some banks write (ي ك ة ى), as Persian; also the half-space as a space. "بانك ملي" == "بانک ملی". */
    fun normFa(s: String): String =
        s.replace('ي', 'ی').replace('ى', 'ی').replace('ك', 'ک').replace('ة', 'ه').replace('ۀ', 'ه').replace('‌', ' ')

    private fun norm(s: String) = normFa(s).lowercase().filter { it.isLetterOrDigit() }

    /** The bank of a sender name or number, or null when unknown. */
    fun of(sender: String): Bank? {
        val n = norm(sender)
        if (n.isEmpty()) return null
        // Short Latin codes ("bmi", "bsi") must be the whole name, or "Bimeh" would look like "bim".
        return RULES.firstOrNull { r -> r.words.any { w -> if (w.length <= 3 && w.all { it in 'a'..'z' }) n == w || n == w + "bank" else n.contains(w) } }?.bank
    }

    fun byId(id: String): Bank? = RULES.firstOrNull { it.bank.id == id }?.bank

    // ---------- formats: telling the bank from the numbers in a message ----------

    /** First 6 digits of a card number -> bank (Shaparak BINs). */
    val CARD_PREFIX: Map<String, String> = mapOf(
        "603799" to "melli", "170019" to "melli", "589210" to "sepah", "627648" to "edbi", "207177" to "edbi",
        "627961" to "sanat", "603770" to "keshavarzi", "639217" to "keshavarzi", "628023" to "maskan", "627760" to "post",
        "502908" to "taavon", "627412" to "novin", "622106" to "parsian", "639194" to "parsian", "627884" to "parsian",
        "502229" to "pasargad", "639347" to "pasargad", "627488" to "karafarin", "502910" to "karafarin", "621986" to "saman",
        "639346" to "sina", "639607" to "sarmayeh", "502806" to "shahr", "504706" to "shahr", "502938" to "dey",
        "603769" to "saderat", "610433" to "mellat", "991975" to "mellat", "627353" to "tejarat", "585983" to "tejarat",
        "589463" to "refah", "627381" to "ansar", "505785" to "iranzamin", "636214" to "ayandeh", "504172" to "resalat",
        "606373" to "mehriran", "505416" to "tourism", "636949" to "hekmat", "585947" to "middleeast", "606256" to "melal",
        "639599" to "ghavamin",
    )

    /** Bank code in a Sheba number (IRkk + these 3 digits) -> bank. */
    val SHEBA_CODE: Map<String, String> = mapOf(
        "011" to "sanat", "012" to "mellat", "013" to "refah", "014" to "maskan", "015" to "sepah", "016" to "keshavarzi",
        "017" to "melli", "018" to "tejarat", "019" to "saderat", "020" to "edbi", "021" to "post", "022" to "taavon",
        "052" to "ghavamin", "053" to "karafarin", "054" to "parsian", "055" to "novin", "056" to "saman", "057" to "pasargad",
        "058" to "sarmayeh", "059" to "sina", "060" to "mehriran", "061" to "shahr", "062" to "ayandeh", "063" to "ansar",
        "064" to "tourism", "065" to "hekmat", "066" to "dey", "069" to "iranzamin", "070" to "resalat", "075" to "melal",
        "078" to "middleeast", "095" to "ivbb",
    )

    /** Account number shapes only one bank uses (Saman and Blu: 830-800-1234567-1, Pasargad: 205.8000.12345678.1). */
    private val ACCOUNT_FORMATS: List<Pair<Regex, String>> = listOf(
        Regex("(?<![0-9])[0-9]{3}-[0-9]{3}-[0-9]{6,8}-[0-9](?![0-9])") to "saman",
        Regex("(?<![0-9])[0-9]{3}\\.[0-9]{3,4}\\.[0-9]{6,8}\\.[0-9](?![0-9])") to "pasargad",
    )

    private fun latinDigits(s: String) = s.map { c -> if (c in '۰'..'۹') '0' + (c - '۰') else if (c in '٠'..'٩') '0' + (c - '٠') else c }.joinToString("")

    /**
     * Guesses the bank of a sender from its messages. Banks put their own name in the first line ("بانك ملي ايران",
     * "*بانکداري ديجيتالي پاسارگاد*"), which counts most; account number shapes count less; card and Sheba numbers
     * count least (they are often the other side of a transfer). Null when unsure.
     */
    fun detect(texts: List<String>): Bank? {
        val votes = HashMap<String, Int>()
        for (raw in texts) {
            val text = latinDigits(normFa(raw))
            val header = text.lineSequence().map { it.trim() }.filter { it.isNotEmpty() }.take(2).joinToString(" ")
            val h = norm(header)
            RULES.firstOrNull { r -> r.words.any { w -> w.length >= 3 && w.any { c -> c !in 'a'..'z' && !c.isDigit() } && h.contains(w) } }
                ?.let { votes.merge(it.bank.id, 3, Int::plus) }
            for ((re, id) in ACCOUNT_FORMATS) if (re.containsMatchIn(text)) votes.merge(id, 2, Int::plus)
            Regex("(?<![0-9])([0-9]{4})[- ]?([0-9]{2})[0-9*xX]{2}").findAll(text).forEach { m ->
                CARD_PREFIX[m.groupValues[1] + m.groupValues[2]]?.let { votes.merge(it, 1, Int::plus) }
            }
            Regex("IR[0-9]{2}([0-9]{3})", RegexOption.IGNORE_CASE).findAll(text).forEach { m ->
                SHEBA_CODE[m.groupValues[1]]?.let { votes.merge(it, 1, Int::plus) }
            }
        }
        val total = votes.values.sum()
        val best = votes.maxByOrNull { it.value } ?: return null
        return if (best.value >= 3 && best.value * 10 >= total * 6) byId(best.key) else null
    }

    // ---------- Blu credit ----------

    /** Suffix of a credit account (the Blu credit line): its spending is real, its "balance" is credit, not money. */
    const val CREDIT = " اعتبار"

    fun isCredit(account: String): Boolean = split(account).first.endsWith(CREDIT)

    /** A Blu message about the credit line rather than the deposit account. */
    fun isCreditText(text: String): Boolean {
        val t = normFa(text)
        if ("اعتبارسنجی" in t) return false
        return listOf("از اعتبار", "اعتبار بلو", "خرید اعتباری", "اعتبار خرید", "حساب اعتباری", "کیف اعتبار", "کیف پول اعتباری", "از محل اعتبار", "پرداخت اعتباری")
            .any { it in t }
    }

    /**
     * What to show for a ledger account. [names]: names the user typed for senders the app did not know
     * (sender -> name, e.g. "9830009417" -> "ملت حقوق"); the bank is then found from that name.
     * [auto]: banks found from the messages themselves ([detect], sender -> bank id); for number senders they beat the
     * sender rules. [name] is the user name, else the bank name ([fa] tells which language), else the sender.
     */
    data class Shown(val bank: Bank?, val name: String, val last4: String?)

    fun shown(account: String, names: Map<String, String>, fa: Boolean = true, auto: Map<String, String> = emptyMap()): Shown {
        val (full, last4) = split(account)
        val credit = full.endsWith(CREDIT)
        val sender = full.removeSuffix(CREDIT)
        val custom = names[full]?.trim()?.takeIf { it.isNotEmpty() } ?: names[sender]?.trim()?.takeIf { it.isNotEmpty() && !credit }
        val detected = auto[sender]?.let { byId(it) }
        val numberSender = sender.none { it.isLetter() }
        val bank = custom?.let { of(it) } ?: (if (numberSender) detected ?: of(sender) else of(sender) ?: detected)
        val bankName = bank?.let { if (fa) it.fa else it.en }
        val name = custom ?: when {
            credit -> (if (fa) "اعتبار " else "Credit ") + (bankName ?: sender)
            else -> bankName ?: sender
        }
        return Shown(bank, name, last4)
    }

    /** Splits a ledger account "<sender> <last 4>" into (sender, last 4 or null). */
    fun split(account: String): Pair<String, String?> {
        val last = account.substringAfterLast(' ', "")
        return if (last.length == 4 && last.all(Char::isDigit)) account.dropLast(5) to last else account to null
    }
}
