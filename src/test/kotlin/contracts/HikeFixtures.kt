package contracts

import application.services.CurrentSession
import application.usecases.implementation.CancelSignUpImplementation
import application.usecases.implementation.SignUpForHikeImplementation
import contracts.stubs.HikeStore
import contracts.stubs.NotificationStubs
import contracts.stubs.RegistrationStore
import contracts.stubs.SequentialHikeFactory
import contracts.stubs.SequentialRegistrationFactory
import domain.hikers.SkillLevel
import domain.hikes.CLUB_ZONE
import domain.hikes.Hike
import domain.hikes.HikeDifficulty
import domain.hikes.HikePlan
import domain.hikes.HikeStatus
import domain.hikes.HikeStatusChange
import domain.hikes.HikesFacade
import domain.identity.SessionAccount
import domain.registrations.RegistrationsFacade
import domain.shared.DomainEvent
import domain.shared.DomainEventEmitter
import domain.trails.TrailSnapshot
import java.time.Clock
import java.time.Instant

internal class HikeFixtures {
    val now: Instant = Instant.parse("2026-10-17T15:00:00Z")
    val startAt: Instant = Instant.parse("2026-10-20T15:00:00Z")
    val deadline: Instant = Instant.parse("2026-10-19T15:00:00Z")
    val clock: Clock = Clock.fixed(now, CLUB_ZONE)
    val organizerId = "organizer"
    val organizerName = "Camille Roy"
    val events = mutableListOf<DomainEvent>()
    private val emitter = DomainEventEmitter { events.add(it) }
    val hikeStore = HikeStore()
    val hikes = HikesFacade(hikeStore, SequentialHikeFactory(), emitter)
    val registrationStore = RegistrationStore()
    val registrations = RegistrationsFacade(registrationStore, SequentialRegistrationFactory(), emitter)
    val beginner = testHiker("beginner", skillLevel = SkillLevel.BEGINNER)
    val organizer = testHiker(organizerId, name = organizerName)
    val hikers = TestHikers(listOf(organizer, beginner))
    var currentAccount: SessionAccount? = null
    val session = CurrentSession { currentAccount }
    private val notifications = NotificationStubs(emitter).facade
    val signUp = SignUpForHikeImplementation(hikers.facade, hikes, registrations, notifications, session, clock)
    val cancelSignUp = CancelSignUpImplementation(hikers.facade, hikes, registrations, notifications, session, clock)

    fun putHike(
        id: String,
        status: HikeStatus = HikeStatus.OPEN,
        starts: Instant = startAt,
        registrationDeadline: Instant = deadline,
        trailName: String = "Lac Rose",
        difficulty: HikeDifficulty = HikeDifficulty.MODERATE,
    ): Hike {
        val createdAt = now.minusSeconds(60)
        val plan = HikePlan("Randonnée $id", "Une sortie en forêt", starts, 90, registrationDeadline, 3)
        val trail = TrailSnapshot("trail-$id", trailName, difficulty, "Aire de stationnement P4")
        val opening = HikeStatusChange(HikeStatus.OPEN, createdAt, organizerId)
        val history = if (status == HikeStatus.OPEN) listOf(opening)
            else listOf(opening, HikeStatusChange(status, now, organizerId))
        return Hike(id, organizerId, plan, trail, createdAt, history).also(hikeStore::save)
    }
}
