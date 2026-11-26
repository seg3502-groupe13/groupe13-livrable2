package domain.reporting

import domain.shared.DomainRejection
import java.time.LocalDate

data class ReportPeriod(val start: LocalDate, val end: LocalDate) {
    init {
        if (start > end) throw DomainRejection("La fin de la période précède son début.")
    }
}

data class TrailHikeUsage(val startDate: LocalDate, val cancelled: Boolean, val confirmedParticipants: Int)

data class TrailUsageReport(val hikes: Int, val participants: Int, val cancelledHikes: Int)

fun interface TrailUsageSource {
    fun forTrail(trailId: String): List<TrailHikeUsage>
}

class ReportingFacade(private val source: TrailUsageSource) {
    fun trailUsage(trailId: String, period: ReportPeriod): TrailUsageReport {
        val hikes = source.forTrail(trailId).filter { it.startDate in period.start..period.end }
        return TrailUsageReport(
            hikes = hikes.size,
            participants = hikes.filterNot { it.cancelled }.sumOf { it.confirmedParticipants },
            cancelledHikes = hikes.count { it.cancelled },
        )
    }
}
