package domain.registrations

import domain.hikers.Hiker
import domain.hikers.MembershipStatus
import domain.hikes.Hike
import domain.hikes.isSuitableFor
import domain.shared.DomainEventEmitter
import domain.shared.DomainRejection
import java.time.Instant

data class RegistrationPlacement(
    val registration: Registration,
    val waitingListPosition: Int?,
    val spotsRemaining: Int,
)

data class RegistrationWithdrawal(
    val promoted: Registration?,
    val spotsRemaining: Int,
)

class RegistrationsFacade(
    private val repository: RegistrationRepository,
    private val factory: RegistrationFactory,
    private val events: DomainEventEmitter,
) {
    fun find(id: String): Registration? = repository.find(id)

    fun confirmed(hikeId: String): List<Registration> =
        repository.findByHike(hikeId).filter { it.status == RegistrationStatus.CONFIRMED }

    fun confirmedCount(hikeId: String): Int = confirmed(hikeId).size

    fun active(hikeId: String): List<Registration> =
        repository.findByHike(hikeId).filter { it.status != RegistrationStatus.CANCELLED }

    fun signUp(hike: Hike, hiker: Hiker, now: Instant): RegistrationPlacement {
        if (!hike.isRegistrationOpen(now)) throw DomainRejection("Les inscriptions sont closes.")
        if (hiker.id == hike.organizerId) {
            throw DomainRejection("L'organisateur ne réserve pas de place pour sa propre randonnée.")
        }
        if (hiker.membershipStatus != MembershipStatus.ACTIVE) {
            throw DomainRejection("L'adhésion doit être active.")
        }
        if (!hike.difficulty.isSuitableFor(hiker.skillLevel)) {
            throw DomainRejection("La randonnée dépasse la difficulté admissible.")
        }

        val active = active(hike.id)
        if (active.any { it.hikerId == hiker.id }) throw DomainRejection("Une inscription active existe déjà.")

        val available = hike.capacity - active.count { it.status == RegistrationStatus.CONFIRMED }
        val status = if (available > 0) RegistrationStatus.CONFIRMED else RegistrationStatus.WAITLISTED
        val waitingListPosition = if (status == RegistrationStatus.WAITLISTED) {
            active.count { it.status == RegistrationStatus.WAITLISTED } + 1
        } else {
            null
        }

        val registration = factory.create(hike.id, hiker.id, status, now)
        repository.save(registration)
        events.emit(RegistrationCreated(registration.id, hike.id, hiker.id, status, now))
        val spotsRemaining = if (status == RegistrationStatus.CONFIRMED) available - 1 else 0
        return RegistrationPlacement(registration, waitingListPosition, spotsRemaining)
    }

    fun cancel(hike: Hike, registrationId: String, actorId: String, now: Instant): RegistrationWithdrawal {
        if (!hike.isRegistrationOpen(now)) throw DomainRejection("Les inscriptions sont closes.")

        val registration = repository.find(registrationId)
            ?: throw DomainRejection("Inscription introuvable.")
        if (registration.hikerId != actorId || registration.hikeId != hike.id) {
            throw DomainRejection("Seul le propriétaire peut annuler son inscription.")
        }

        saveStatusChange(registration, registration.cancel(), actorId, now)
        val promoted = if (registration.status == RegistrationStatus.CONFIRMED) {
            active(hike.id).firstOrNull { it.status == RegistrationStatus.WAITLISTED }?.let { next ->
                next.promote().also { saveStatusChange(next, it, actorId, now) }
            }
        } else {
            null
        }
        return RegistrationWithdrawal(promoted, hike.capacity - confirmedCount(hike.id))
    }

    fun cancelAll(hikeId: String, actorId: String, now: Instant): List<Registration> =
        active(hikeId).map { registration ->
            registration.cancel().also { saveStatusChange(registration, it, actorId, now) }
        }

    private fun saveStatusChange(before: Registration, after: Registration, actorId: String, now: Instant) {
        repository.save(after)
        events.emit(
            RegistrationStatusChanged(
                after.id, after.hikeId, after.hikerId, before.status, after.status, actorId, now,
            ),
        )
    }
}
