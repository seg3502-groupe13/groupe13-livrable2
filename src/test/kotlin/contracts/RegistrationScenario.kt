package contracts

import application.services.CurrentSession
import application.usecases.implementation.CancelSignUpImplementation
import application.usecases.implementation.SignUpForHikeImplementation
import contracts.stubs.HikeStore
import contracts.stubs.NotificationStubs
import contracts.stubs.RegistrationStore
import contracts.stubs.SequentialHikeFactory
import contracts.stubs.SequentialRegistrationFactory
import domain.hikes.Hike
import domain.hikes.HikeDifficulty
import domain.hikes.HikePlan
import domain.hikes.HikeStatus
import domain.hikes.HikeStatusChange
import domain.hikes.HikesFacade
import domain.identity.SessionAccount
import domain.registrations.Registration
import domain.registrations.RegistrationStatus
import domain.registrations.RegistrationsFacade
import domain.shared.DomainEvent
import domain.shared.DomainEventEmitter
import domain.trails.TrailSnapshot
import java.time.Clock
import java.time.Instant
import java.time.ZoneOffset

internal class RegistrationScenario {
    val now = Instant.parse("2026-11-27T17:00:00Z")
    val events = mutableListOf<DomainEvent>()
    private val emitter = DomainEventEmitter { events += it }
    private val clock = Clock.fixed(now, ZoneOffset.UTC)
    private val hikeStore = HikeStore()
    val registrations = RegistrationStore()
    val hikers = TestHikers(
        listOf(testHiker(HIKER), testHiker("R1"), testHiker("R2"), testHiker("R3")),
        emitter,
    )
    val notifications = NotificationStubs(emitter)
    private val hikeFacade = HikesFacade(hikeStore, SequentialHikeFactory(), emitter)
    private val registrationFacade = RegistrationsFacade(registrations, SequentialRegistrationFactory(), emitter)
    var account: SessionAccount? = SessionAccount(HIKER)
    private val session = CurrentSession { account }

    val signUp = SignUpForHikeImplementation(
        hikers.facade, hikeFacade, registrationFacade, notifications.facade, session, clock,
    )
    val cancelSignUp = CancelSignUpImplementation(
        hikers.facade, hikeFacade, registrationFacade, notifications.facade, session, clock,
    )

    val hike: Hike get() = checkNotNull(hikeStore.find(HIKE_ID))

    fun setHike(
        status: HikeStatus = HikeStatus.OPEN,
        difficulty: HikeDifficulty = HikeDifficulty.MODERATE,
        deadline: Instant = now.plusSeconds(24 * 60 * 60),
        capacity: Int = 1,
    ) {
        val created = now.minusSeconds(48 * 60 * 60)
        val history = mutableListOf(HikeStatusChange(HikeStatus.OPEN, created, "organizer"))
        if (status != HikeStatus.OPEN) {
            history += HikeStatusChange(status, now.minusSeconds(60), "organizer")
        }
        hikeStore.save(
            Hike(
                HIKE_ID,
                "organizer",
                HikePlan("Tour du Lac Rose", "Randonnée", now.plusSeconds(3 * 24 * 60 * 60), 120, deadline, capacity),
                TrailSnapshot("trail-1", "Lac Rose", difficulty, "Stationnement P1"),
                created,
                history,
            ),
        )
    }

    fun seed(registrationId: String, hikerId: String, status: RegistrationStatus) {
        registrations.save(Registration(registrationId, HIKE_ID, hikerId, status, now.minusSeconds(60)))
    }

    companion object {
        const val HIKER = "owner"
        const val HIKE_ID = "hike-1"
        const val REGISTRATION_ID = "existing-registration"
    }
}
