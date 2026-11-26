package contracts

import application.services.CurrentSession
import application.services.WeatherService
import application.usecases.implementation.CancelHikeImplementation
import application.usecases.implementation.SendHikeReminderImplementation
import contracts.stubs.HikeStore
import contracts.stubs.NotificationStubs
import contracts.stubs.RegistrationStore
import contracts.stubs.SequentialHikeFactory
import contracts.stubs.SequentialRegistrationFactory
import domain.hikes.CLUB_ZONE
import domain.hikes.Hike
import domain.hikes.HikeDifficulty
import domain.hikes.HikePlan
import domain.hikes.HikeStatus
import domain.hikes.HikeStatusChange
import domain.hikes.HikesFacade
import domain.identity.SessionAccount
import domain.notifications.Precipitation
import domain.registrations.Registration
import domain.registrations.RegistrationStatus
import domain.registrations.RegistrationsFacade
import domain.shared.DomainEvent
import domain.shared.DomainEventEmitter
import domain.trails.TrailSnapshot
import java.time.Clock
import java.time.Instant

internal class HikeNotificationScenario {
    val now: Instant = Instant.parse("2026-10-20T14:00:00Z")
    val hikeId = "hike-1"
    val organizerId = "organizer"
    val events = mutableListOf<DomainEvent>()
    private val emitter = DomainEventEmitter { events.add(it) }
    private val hikeStore = HikeStore()
    private val registrationStore = RegistrationStore()
    private val hikes = HikesFacade(hikeStore, SequentialHikeFactory(), emitter)
    private val registrations = RegistrationsFacade(registrationStore, SequentialRegistrationFactory(), emitter)
    private val hikers = TestHikers(listOf(testHiker("confirmed"), testHiker("waiting"), testHiker("cancelled"))).facade
    val notificationStubs = NotificationStubs(emitter)
    var actor: SessionAccount? = SessionAccount(organizerId)
    var precipitation: Precipitation? = Precipitation.NONE
    val forecastRequests = mutableListOf<Pair<String, Instant>>()
    private val clock = Clock.fixed(now, CLUB_ZONE)
    private val weather = WeatherService { meetingPoint, startAt ->
        forecastRequests.add(meetingPoint to startAt)
        precipitation
    }
    val cancel = CancelHikeImplementation(CurrentSession { actor }, hikes, registrations, hikers, notificationStubs.facade, clock)
    val reminder = SendHikeReminderImplementation(hikes, registrations, hikers, weather, notificationStubs.facade, clock)

    fun setupHike(status: HikeStatus = HikeStatus.OPEN, startAt: Instant = now.plusSeconds(86_400)) {
        val createdAt = now.minusSeconds(172_800)
        val initial = HikeStatusChange(HikeStatus.OPEN, createdAt, organizerId)
        val history = if (status == HikeStatus.OPEN) listOf(initial) else
            listOf(initial, HikeStatusChange(status, now.minusSeconds(300), organizerId))
        val plan = HikePlan("Randonnée automnale", "Découvrir le parc", startAt, 90, startAt.minusSeconds(14_400), 3)
        val trail = TrailSnapshot("trail-1", "Lac Rose", HikeDifficulty.EASY, "Stationnement P4")
        hikeStore.save(Hike(hikeId, organizerId, plan, trail, createdAt, history))
    }

    fun setupRegistrations() {
        seedRegistration("confirmed", RegistrationStatus.CONFIRMED)
        seedRegistration("waiting", RegistrationStatus.WAITLISTED)
        seedRegistration("cancelled", RegistrationStatus.CANCELLED)
    }

    fun hike(): Hike = checkNotNull(hikes.find(hikeId))
    fun registrations(): List<Registration> = registrationStore.findByHike(hikeId)

    private fun seedRegistration(hikerId: String, status: RegistrationStatus) {
        registrationStore.save(Registration("reg-$hikerId", hikeId, hikerId, status, now.minusSeconds(3_600)))
    }
}
