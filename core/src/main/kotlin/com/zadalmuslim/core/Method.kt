package com.zadalmuslim.core

/**
 * How dawn and nightfall are defined. Isha is an angle, or a number of minutes after Maghrib
 * when [ishaMinutes] is above zero. [offsets] are minutes that the authority itself adds, in the
 * order of [Prayer].
 */
enum class Method(
    val fajrAngle: Double,
    val ishaAngle: Double,
    val ishaMinutes: Int = 0,
    val maghribAngle: Double = 0.0,
    val offsets: IntArray = NONE,
) {
    EGYPT(19.5, 17.5, offsets = DHUHR_PLUS_ONE),
    UMM_AL_QURA(18.5, 0.0, ishaMinutes = 90),
    MUSLIM_WORLD_LEAGUE(18.0, 17.0, offsets = DHUHR_PLUS_ONE),
    KARACHI(18.0, 18.0, offsets = DHUHR_PLUS_ONE),
    NORTH_AMERICA(15.0, 15.0, offsets = DHUHR_PLUS_ONE),
    TURKEY(18.0, 17.0, offsets = intArrayOf(0, -7, 5, 4, 7, 0)),
    DUBAI(18.2, 18.2, offsets = intArrayOf(0, -3, 3, 3, 3, 0)),
    QATAR(18.0, 0.0, ishaMinutes = 90),
    KUWAIT(18.0, 17.5),
    TUNISIA(18.0, 18.0),
    ALGERIA(18.0, 17.0),
    MOROCCO(19.0, 17.0),
    SOUTH_EAST_ASIA(20.0, 18.0, offsets = DHUHR_PLUS_ONE),
    TEHRAN(17.7, 14.0, maghribAngle = 4.5),
    ;

    companion object {
        /** The method used in a country, from its ISO code. Anything not listed gets the Muslim World League. */
        fun forCountry(iso: String): Method = BY_COUNTRY[iso.uppercase()] ?: MUSLIM_WORLD_LEAGUE

        /** Where Asr is commonly prayed by the Hanafi rule. */
        fun asrRuleFor(iso: String): AsrRule =
            if (iso.uppercase() in HANAFI_ASR) AsrRule.HANAFI else AsrRule.MAJORITY

        private val BY_COUNTRY: Map<String, Method> = buildMap {
            fun put(method: Method, codes: String) = codes.split(' ').forEach { put(it, method) }
            put(EGYPT, "LY EG SD SS SY LB IQ PS JO")
            put(UMM_AL_QURA, "SA YE BH OM")
            put(KARACHI, "PK IN BD AF NP LK MV")
            put(NORTH_AMERICA, "US CA")
            put(TURKEY, "TR")
            put(DUBAI, "AE")
            put(QATAR, "QA")
            put(KUWAIT, "KW")
            put(TUNISIA, "TN")
            put(ALGERIA, "DZ")
            put(MOROCCO, "MA EH")
            put(SOUTH_EAST_ASIA, "MY SG ID BN")
            put(TEHRAN, "IR")
        }
        private val HANAFI_ASR = setOf("PK", "IN", "BD", "AF", "NP", "UZ", "TJ", "KG", "KZ", "TM")
    }
}

private val NONE = intArrayOf(0, 0, 0, 0, 0, 0)
private val DHUHR_PLUS_ONE = intArrayOf(0, 0, 1, 0, 0, 0)
