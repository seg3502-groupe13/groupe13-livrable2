package domain.trails

import domain.shared.DomainRejection
import java.time.LocalDate

/** Read-only access to the last verified NCC records available locally. */
fun interface TrailRepository {
    fun find(trailId: String): Trail?
}

class TrailsFacade(private val repository: TrailRepository) {
    fun cached(trailId: String): Trail? = repository.find(trailId)

    fun forHike(trailId: String, date: LocalDate, trail: Trail?): TrailSnapshot {
        if (trail == null || trail.id != trailId || trail.name.isBlank() || trail.meetingPoint.isBlank()) {
            throw DomainRejection("Sentier CCN introuvable ou incomplet.")
        }
        if (!trail.inNationalCapitalRegion || !trail.hikingPermitted || trail.seasons.none { it.includes(date) }) {
            throw DomainRejection("Ce sentier ne permet pas la randonnée au lieu ou à la date prévus.")
        }
        return TrailSnapshot(trail.id, trail.name, trail.difficulty, trail.meetingPoint)
    }
}
