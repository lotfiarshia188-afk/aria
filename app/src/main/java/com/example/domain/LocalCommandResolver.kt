package com.example.domain

sealed interface LocalCommandResult {
    data class TimeReply(
        val headline: String,
        val spokenText: String,
        val info: PersianDateTimeInfo
    ) : LocalCommandResult

    data class DateReply(
        val headline: String,
        val spokenText: String,
        val info: PersianDateTimeInfo
    ) : LocalCommandResult

    data class IdentityReply(
        val headline: String,
        val spokenText: String
    ) : LocalCommandResult
}

object LocalCommandResolver {

    private val timeKeywords = listOf(
        "ساعت چنده",
        "ساعت چند است",
        "ساعت چیه",
        "الان ساعت",
        "ساعت الان",
        "چند ساعته",
        "زمان چنده",
        "time is it",
        "what time"
    )

    private val dateKeywords = listOf(
        "تاریخ امروز",
        "امروز چندمه",
        "امروز چه روزی",
        "امروز چند شنبه",
        "امروز چندشنبه",
        "تاریخ چنده",
        "تاریخ چیه",
        "چندمه امروز",
        "امروز چنده",
        "چه ماهی هستیم",
        "چه سالی هستیم",
        "today date",
        "what date"
    )

    private val identityKeywords = listOf(
        "کی هستی",
        "اسمت چیه",
        "تو کی هستی",
        "معرفی کن",
        "خودتو معرفی کن",
        "چیکار میتونی بکنی",
        "چه کارهایی میکنی"
    )

    fun resolve(rawQuery: String): LocalCommandResult? {
        val normalized = WakePhraseMatcher.normalizeText(rawQuery)
        if (normalized.isEmpty()) return null

        val now = PersianCalendarHelper.now()

        if (timeKeywords.any { normalized.contains(WakePhraseMatcher.normalizeText(it)) } ||
            normalized == "ساعت") {
            val spoken = "الان ${now.timeSpokenPersian} است."
            return LocalCommandResult.TimeReply(
                headline = now.timeFormatted24,
                spokenText = spoken,
                info = now
            )
        }

        if (dateKeywords.any { normalized.contains(WakePhraseMatcher.normalizeText(it)) } ||
            normalized == "تاریخ") {
            val spoken = "امروز ${now.jalaliFormatted}، در فصل ${now.seasonName} و برابر با ${now.gregorianFormatted} است."
            return LocalCommandResult.DateReply(
                headline = now.jalaliFormatted,
                spokenText = spoken,
                info = now
            )
        }

        if (identityKeywords.any { normalized.contains(WakePhraseMatcher.normalizeText(it)) }) {
            return LocalCommandResult.IdentityReply(
                headline = "من آریا هستم، دستیار صوتی هوشمند شما",
                spokenText = "من آریا هستم! هر وقت بگویید «سلام آریا» روی صفحه ظاهر می‌شوم و می‌توانم ساعت، تاریخ شمسی و میلادی، و سوالات علمی، روزمره و کلیدی شما را پاسخ بدهم."
            )
        }

        return null
    }
}
