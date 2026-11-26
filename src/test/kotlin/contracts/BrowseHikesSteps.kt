package contracts

import application.dtos.queries.BrowseHikesQuery
import application.dtos.responses.PublicHikeResponse
import application.usecases.implementation.BrowseHikesImplementation
import domain.hikes.HikeDifficulty
import domain.hikes.HikeStatus
import domain.identity.SessionAccount
import domain.registrations.Registration
import domain.registrations.RegistrationStatus
import io.cucumber.java8.En
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BrowseHikesSteps : En {
    private val f = HikeFixtures()
    private val browse = BrowseHikesImplementation(f.session, f.hikes, f.hikers.facade, f.registrations, f.clock)
    private var results = emptyList<PublicHikeResponse>()
    private lateinit var filters: BrowseHikesQuery

    init {
        Given("des randonnées ouvertes, complètes, fermées et annulées") {
            f.putHike("open", starts = f.startAt.plus(1, ChronoUnit.DAYS))
            f.putHike("full", HikeStatus.FULL)
            f.putHike("closed", HikeStatus.CLOSED)
            f.putHike("cancelled", HikeStatus.CANCELLED)
            f.putHike("expired", registrationDeadline = f.now)
            confirm("open", 1)
            (1..3).forEach { confirm("full", it) }
        }
        Given("plusieurs randonnées ouvertes aux inscriptions") {
            f.putHike("match")
            f.putHike("other-trail", trailName = "Sentier des pins")
            f.putHike("other-date", starts = f.startAt.plus(1, ChronoUnit.DAYS))
            f.putHike("other-difficulty", difficulty = HikeDifficulty.HARD)
        }
        Given("un randonneur débutant authentifié") {
            f.currentAccount = SessionAccount(f.beginner.id)
        }
        Given("des randonnées ouvertes faciles, modérées et difficiles") {
            f.putHike("easy", difficulty = HikeDifficulty.EASY)
            f.putHike("moderate", difficulty = HikeDifficulty.MODERATE)
            f.putHike("hard", difficulty = HikeDifficulty.HARD)
        }
        When("un visiteur invoque browseHikes sans filtre") { results = search() }
        When("il invoque browseHikes sans filtre") { results = search() }
        When("un utilisateur invoque browseHikes avec le nom {string}, la date {string} et la difficulté modérée") { name: String, date: String ->
            filters = BrowseHikesQuery(name, LocalDate.parse(date), HikeDifficulty.MODERATE)
            results = search(filters)
        }
        Then("seules les randonnées ouvertes ou complètes avant leur date limite sont retournées par date de début") {
            assertEquals(listOf("full", "open"), results.map { it.hikeId })
        }
        Then("chaque résultat présente les informations de la randonnée, le nom de l'organisateur et les places restantes") {
            val open = results.single { it.hikeId == "open" }
            val original = checkNotNull(f.hikeStore.find("open"))
            assertEquals(original.title, open.title)
            assertEquals(original.description, open.description)
            assertEquals(original.trailId, open.trailId)
            assertEquals(original.trailName, open.trailName)
            assertEquals(original.difficulty, open.difficulty)
            assertEquals(original.startAt, open.startsAt)
            assertEquals(original.expectedDurationMinutes, open.expectedDurationMinutes)
            assertEquals(original.registrationDeadline, open.registrationDeadline)
            assertEquals(original.capacity, open.capacity)
            assertEquals(original.meetingPoint, open.startingPoint)
            assertEquals(f.organizerName, open.organizerDisplayName)
            assertEquals(2, open.remainingPlaces)
            assertNull(open.matchesMySkill)
            assertTrue(f.events.isEmpty())
        }
        Then("les randonnées complètes affichent zéro place et permettent de rejoindre la liste d'attente") {
            val full = results.single { it.status == HikeStatus.FULL }
            assertEquals(0, full.remainingPlaces)
            assertTrue(checkNotNull(f.hikeStore.find(full.hikeId)).isRegistrationOpen(f.now))
        }
        Then("seuls les résultats correspondant aux trois filtres sont retournés") {
            assertEquals(listOf("match"), results.map { it.hikeId })
        }
        Then("chaque filtre peut aussi être utilisé seul ou être omis") {
            assertEquals(setOf("match", "other-date", "other-difficulty"), ids(BrowseHikesQuery(trailName = filters.trailName)))
            assertEquals(setOf("match", "other-trail", "other-difficulty"), ids(BrowseHikesQuery(date = filters.date)))
            assertEquals(setOf("match", "other-trail", "other-date"), ids(BrowseHikesQuery(difficulty = filters.difficulty)))
            assertEquals(setOf("match", "other-trail", "other-date", "other-difficulty"), ids(BrowseHikesQuery()))
            assertTrue(search(BrowseHikesQuery(trailName = "inconnu")).isEmpty())
        }
        Then("les trois difficultés restent visibles") {
            assertEquals(setOf(HikeDifficulty.EASY, HikeDifficulty.MODERATE, HikeDifficulty.HARD), results.map { it.difficulty }.toSet())
        }
        Then("les randonnées faciles et modérées sont indiquées comme adaptées à son niveau") {
            assertEquals(mapOf("easy" to true, "moderate" to true, "hard" to false), results.associate { it.hikeId to it.matchesMySkill })
        }
    }

    private fun search(query: BrowseHikesQuery = BrowseHikesQuery()): List<PublicHikeResponse> =
        browse.browseHikes(query).hikes

    private fun ids(query: BrowseHikesQuery): Set<String> = search(query).map { it.hikeId }.toSet()

    private fun confirm(hikeId: String, index: Int) {
        val key = "$hikeId-confirmed-$index"
        f.registrationStore.save(Registration(key, hikeId, key, RegistrationStatus.CONFIRMED, f.now))
    }
}
