package domain.hikes

import domain.shared.DomainEvent
import domain.shared.DomainEventEmitter
import domain.shared.DomainRejection
import domain.trails.TrailSnapshot
import java.time.Instant

interface HikeRepository {
    fun find(id: String): Hike?
    fun all(): List<Hike>
    fun save(hike: Hike)
}

fun interface HikeFactory {
    fun create(organizerId: String, plan: HikePlan, trail: TrailSnapshot, now: Instant): Hike
}

data class HikeCreated(val hikeId: String, val organizerId: String, override val occurredAt: Instant) : DomainEvent

data class HikeStatusChanged(
    val hikeId: String,
    val previous: HikeStatus,
    val change: HikeStatusChange,
) : DomainEvent {
    override val occurredAt: Instant get() = change.occurredAt
}

class HikesFacade(
    private val repository: HikeRepository,
    private val factory: HikeFactory,
    private val events: DomainEventEmitter,
) {
    @Synchronized
    fun find(hikeId: String): Hike? = repository.find(hikeId)

    @Synchronized
    fun all(): List<Hike> = repository.all()

    /** Keeps reads and writes for a change together when commands share this façade instance. */
    @Synchronized
    fun <T> withHike(hikeId: String, action: (Hike) -> T): T {
        val hike = repository.find(hikeId) ?: throw DomainRejection("Randonnée introuvable.")
        return action(hike)
    }

    @Synchronized
    fun create(organizerId: String, plan: HikePlan, trail: TrailSnapshot, now: Instant): Hike {
        plan.validateAt(now)
        val hike = factory.create(organizerId, plan, trail, now)
        repository.save(hike)
        events.emit(HikeCreated(hike.id, hike.organizerId, now))
        return hike
    }

    fun close(hikeId: String, now: Instant): Hike = withHike(hikeId) { hike ->
        saveChange(hike, hike.close(now))
    }

    @Synchronized
    fun recordCapacity(hike: Hike, remaining: Int, actorId: String, now: Instant): Hike =
        saveChange(hike, hike.recordCapacity(remaining, actorId, now))

    @Synchronized
    fun cancel(hike: Hike, reason: String, actorId: String, now: Instant): Hike =
        saveChange(hike, hike.cancel(reason, actorId, now))

    private fun saveChange(previous: Hike, updated: Hike): Hike {
        if (updated !== previous) {
            repository.save(updated)
            events.emit(HikeStatusChanged(updated.id, previous.status, updated.history.last()))
        }
        return updated
    }
}
