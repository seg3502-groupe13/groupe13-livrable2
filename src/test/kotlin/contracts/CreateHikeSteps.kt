package contracts

import application.dtos.queries.BrowseHikesQuery
import application.dtos.queries.CreateHikeQuery
import application.dtos.queries.SignUpForHikeQuery
import application.usecases.implementation.BrowseHikesImplementation
import application.usecases.implementation.CreateHikeImplementation
import contracts.stubs.CachedTrails
import contracts.stubs.StubNccTrails
import domain.hikers.OrganizerCertification
import domain.hikes.CLUB_ZONE
import domain.hikes.Hike
import domain.hikes.HikeCreated
import domain.hikes.HikeDifficulty
import domain.hikes.HikeStatus
import domain.hikes.HikeStatusChange
import domain.identity.SessionAccount
import domain.registrations.RegistrationStatus
import domain.shared.DomainRejection
import domain.trails.Trail
import domain.trails.TrailSeason
import domain.trails.TrailsFacade
import io.cucumber.java8.En
import java.time.Instant
import java.time.MonthDay
import java.time.OffsetDateTime
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CreateHikeSteps : En {
    private val f = HikeFixtures()
    private val ncc = StubNccTrails()
    private val cache = CachedTrails()
    private val trails = TrailsFacade(cache)
    private val date = f.startAt.atZone(CLUB_ZONE).toLocalDate()
    private var organizerCertification: OrganizerCertification? = null
    private lateinit var query: CreateHikeQuery
    private var result: Result<String>? = null

    init {
        Given("un organisateur approuvé et authentifié") {
            f.currentAccount = SessionAccount(f.organizerId)
            organizerCertification = OrganizerCertification(
                "CERT-2026", date.minusYears(1), date, HikeDifficulty.HARD,
            )
        }
        Given("une demande complète pour un sentier CCN réel et autorisé dans la région et la saison prévues") {
            ncc.trail = trail()
            query = CreateHikeQuery(
                "Randonnée au Lac Rose", "Une sortie en forêt", "ncc-1",
                localOffset(f.startAt), 90, localOffset(f.deadline), 3,
            )
        }
        Given("un début futur, une durée et une capacité positives") {
            assertTrue(query.startsAt.toInstant() > f.now)
            assertTrue(query.expectedDurationMinutes > 0 && query.capacity > 0)
        }
        Given("une certification couvrant la date de randonnée avec un niveau suffisant") {
            assertTrue(assertNotNull(organizerCertification).covers(date, HikeDifficulty.MODERATE))
        }
        Given("une date limite future avant le début et au plus 14 jours avant celui-ci") {
            assertTrue(query.registrationDeadline.toInstant() > f.now)
            assertTrue(query.registrationDeadline < query.startsAt)
        }
        Given("le service CCN disponible pour vérifier les informations du sentier") { ncc.available = true }
        Given("le sentier dans la situation {string}") { issue: String ->
            ncc.trail = when (issue) {
                "absent des données CCN" -> null
                "hors de la région de la capitale nationale" -> trail(inRegion = false)
                "randonnée interdite" -> trail(hikingPermitted = false)
                "fermé pendant la saison prévue" -> trail(seasons = listOf(TrailSeason(MonthDay.of(5, 1), MonthDay.of(9, 30))))
                else -> error(issue)
            }
        }
        Given("une certification avec {string}") { issue: String ->
            val cert = assertNotNull(organizerCertification)
            organizerCertification = when (issue) {
                "expiration avant la date de la randonnée" -> cert.copy(expiresOn = date.minusDays(1))
                "niveau inférieur à la difficulté du sentier" -> cert.copy(maximumDifficulty = HikeDifficulty.EASY)
                else -> error(issue)
            }
        }
        Given("la demande avec {string}") { issue: String ->
            query = when (issue) {
                "échéance plus de 14 jours avant le début" -> {
                    val laterStart = query.registrationDeadline.plusDays(15)
                    val cert = assertNotNull(organizerCertification)
                    organizerCertification = cert.copy(expiresOn = laterStart.toLocalDate())
                    query.copy(startsAt = laterStart)
                }
                "échéance atteinte" -> query.copy(registrationDeadline = localOffset(f.now))
                "échéance après le début" -> query.copy(registrationDeadline = query.startsAt.plusHours(1))
                "titre manquant" -> query.copy(title = "  ")
                "durée nulle" -> query.copy(expectedDurationMinutes = 0)
                "capacité nulle" -> query.copy(capacity = 0)
                else -> error(issue)
            }
        }
        Given("un randonneur authentifié sans certification approuvée") { organizerCertification = null }
        Given("le service CCN indisponible") { ncc.available = false }
        Given("une copie locale des données requises {string}") { copy: String ->
            cache.trail = when (copy) {
                "validée et en lecture seule" -> trail()
                "absente" -> null
                else -> error(copy)
            }
        }
        When("l'organisateur invoque createHike") { createHike() }
        When("il invoque createHike") { createHike() }
        Then("la randonnée reçoit un identifiant unique et le statut ouverte") {
            val created = savedHike()
            assertTrue(created.id.isNotBlank())
            assertEquals(HikeStatus.OPEN, created.status)
            val nextId = command().createHike(query.copy(title = "Une autre sortie"))
            assertNotEquals(created.id, nextId)
            assertEquals(2, f.hikeStore.all().size)
        }
        Then("sa difficulté et son point de départ proviennent du sentier") {
            val created = savedHike()
            assertEquals(ncc.trail?.difficulty, created.difficulty)
            assertEquals(ncc.trail?.meetingPoint, created.meetingPoint)
        }
        Then("son organisateur et l'instant de création sont enregistrés dans l'historique") {
            val created = savedHike()
            assertEquals(f.organizerId, created.organizerId)
            assertEquals(f.now, created.createdAt)
            assertEquals(listOf(HikeStatusChange(HikeStatus.OPEN, f.now, f.organizerId)), created.history)
            assertEquals(HikeCreated(created.id, f.organizerId, f.now), f.events.first())
        }
        Then("les randonneurs peuvent immédiatement s'y inscrire") {
            f.currentAccount = SessionAccount(f.beginner.id)
            assertEquals(RegistrationStatus.CONFIRMED, f.signUp.signUpForHike(SignUpForHikeQuery(savedHike().id)).status)
        }
        Then("aucune randonnée n'est créée") { assertRejected() }
        Then("une erreur d'autorisation est retournée sans création") { assertRejected() }
        Then("la création est {string}") { expected: String ->
            when (expected) {
                "acceptée" -> assertEquals(cache.trail?.meetingPoint, savedHike().meetingPoint)
                "refusée" -> assertRejected()
                else -> error(expected)
            }
        }
        Then("les autres fonctions du système restent accessibles") {
            val previous = f.putHike("previous")
            val browse = BrowseHikesImplementation(f.session, f.hikes, hikers().facade, f.registrations, f.clock)
            assertTrue(browse.browseHikes(BrowseHikesQuery()).hikes.any { it.hikeId == previous.id })
        }
    }

    private fun trail(
        inRegion: Boolean = true,
        hikingPermitted: Boolean = true,
        seasons: List<TrailSeason> = listOf(TrailSeason(MonthDay.of(5, 1), MonthDay.of(11, 30))),
    ) = Trail("ncc-1", "Lac Rose", HikeDifficulty.MODERATE, "Stationnement du Lac Rose", inRegion, hikingPermitted, seasons)

    private fun hikers() = TestHikers(
        listOf(testHiker(f.organizerId, organizerCertification = organizerCertification, name = f.organizerName)),
    )

    private fun command() = CreateHikeImplementation(f.session, hikers().facade, trails, ncc, f.hikes, f.clock)

    private fun createHike() {
        result = runCatching { command().createHike(query) }
    }

    private fun localOffset(instant: Instant): OffsetDateTime = instant.atZone(CLUB_ZONE).toOffsetDateTime()

    private fun savedHike(): Hike = assertNotNull(f.hikeStore.find(checkNotNull(result).getOrThrow()))

    private fun assertRejected() {
        assertIs<DomainRejection>(checkNotNull(result).exceptionOrNull())
        assertTrue(f.hikeStore.all().isEmpty())
        assertTrue(f.events.isEmpty())
    }
}
