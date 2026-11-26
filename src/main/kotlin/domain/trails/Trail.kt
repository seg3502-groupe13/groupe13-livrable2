package domain.trails

import domain.hikes.HikeDifficulty
import java.time.LocalDate
import java.time.MonthDay

data class TrailSeason(val from: MonthDay, val through: MonthDay) {
    fun includes(date: LocalDate): Boolean {
        val day = MonthDay.from(date)
        return if (from <= through) day in from..through else day >= from || day <= through
    }
}

class Trail(
    val id: String,
    val name: String,
    val difficulty: HikeDifficulty,
    val meetingPoint: String,
    val inNationalCapitalRegion: Boolean,
    val hikingPermitted: Boolean,
    seasons: List<TrailSeason>,
) {
    val seasons: List<TrailSeason> = seasons.toList()
}

data class TrailSnapshot(
    val trailId: String,
    val name: String,
    val difficulty: HikeDifficulty,
    val meetingPoint: String,
)
