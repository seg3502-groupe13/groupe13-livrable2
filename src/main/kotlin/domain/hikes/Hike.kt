package domain.hikes

import domain.shared.DomainRejection
import domain.trails.TrailSnapshot
import java.time.Duration
import java.time.Instant
import java.time.ZoneId

val CLUB_ZONE: ZoneId = ZoneId.of("America/Toronto")
const val SYSTEM_ACTOR = "system"

data class HikePlan(
    val title: String,
    val description: String,
    val startAt: Instant,
    val expectedDurationMinutes: Long,
    val registrationDeadline: Instant,
    val capacity: Int,
) {
    fun validateAt(now: Instant) {
        if (title.isBlank() || description.isBlank() || expectedDurationMinutes <= 0 || capacity <= 0) {
            throw DomainRejection("Le titre, la description, la durée et la capacité sont obligatoires.")
        }
        if (!startAt.isAfter(now) || !registrationDeadline.isAfter(now) ||
            !registrationDeadline.isBefore(startAt) ||
            Duration.between(registrationDeadline, startAt) > Duration.ofDays(14)
        ) {
            throw DomainRejection("Le début et l'échéance de la randonnée sont incompatibles.")
        }
    }
}

data class HikeStatusChange(
    val status: HikeStatus,
    val occurredAt: Instant,
    val actorId: String,
    val reason: String? = null,
)

class Hike(
    val id: String,
    val organizerId: String,
    private val plan: HikePlan,
    val trail: TrailSnapshot,
    val createdAt: Instant,
    history: List<HikeStatusChange> = listOf(HikeStatusChange(HikeStatus.OPEN, createdAt, organizerId)),
) {
    val history: List<HikeStatusChange> = history.toList()
    val status: HikeStatus get() = history.last().status
    val title: String get() = plan.title
    val description: String get() = plan.description
    val startAt: Instant get() = plan.startAt
    val expectedDurationMinutes: Long get() = plan.expectedDurationMinutes
    val registrationDeadline: Instant get() = plan.registrationDeadline
    val capacity: Int get() = plan.capacity
    val trailId: String get() = trail.trailId
    val trailName: String get() = trail.name
    val difficulty: HikeDifficulty get() = trail.difficulty
    val meetingPoint: String get() = trail.meetingPoint

    fun statusAt(now: Instant): HikeStatus =
        if (status != HikeStatus.CANCELLED && !now.isBefore(startAt)) HikeStatus.COMPLETED else status

    fun isRegistrationOpen(now: Instant): Boolean = acceptsRegistrationStatus() && now.isBefore(registrationDeadline)

    internal fun recordCapacity(remaining: Int, actorId: String, now: Instant): Hike {
        require(remaining in 0..capacity)
        if (!isRegistrationOpen(now)) {
            throw DomainRejection("Les inscriptions à cette randonnée sont closes.")
        }
        val next = if (remaining == 0) HikeStatus.FULL else HikeStatus.OPEN
        return transition(next, actorId, now)
    }

    internal fun close(now: Instant): Hike =
        if (acceptsRegistrationStatus() && !now.isBefore(registrationDeadline) && now.isBefore(startAt)) {
            transition(HikeStatus.CLOSED, SYSTEM_ACTOR, now)
        } else {
            this
        }

    internal fun cancel(reason: String, actorId: String, now: Instant): Hike {
        if (status == HikeStatus.CANCELLED || !now.isBefore(startAt) || reason.isBlank()) {
            throw DomainRejection("Cette randonnée ne peut pas être annulée avec cette demande.")
        }
        return transition(HikeStatus.CANCELLED, actorId, now, reason.trim())
    }

    private fun acceptsRegistrationStatus(): Boolean = status == HikeStatus.OPEN || status == HikeStatus.FULL

    private fun transition(next: HikeStatus, actorId: String, now: Instant, reason: String? = null): Hike {
        if (status == next) return this
        val change = HikeStatusChange(next, now, actorId, reason)
        return Hike(id, organizerId, plan, trail, createdAt, history + change)
    }
}
