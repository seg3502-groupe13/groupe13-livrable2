package contracts

import application.dtos.queries.SignUpForHikeQuery
import application.dtos.responses.SignUpForHikeResponse
import contracts.RegistrationScenario.Companion.HIKE_ID
import contracts.RegistrationScenario.Companion.HIKER
import contracts.RegistrationScenario.Companion.REGISTRATION_ID
import domain.hikers.MembershipStatus
import domain.hikers.SkillLevel
import domain.hikes.Hike
import domain.hikes.HikeDifficulty
import domain.hikes.HikeStatus
import domain.identity.SessionAccount
import domain.notifications.DeliveryStatus
import domain.registrations.Registration
import domain.registrations.RegistrationCreated
import domain.registrations.RegistrationStatus
import domain.shared.DomainRejection
import io.cucumber.java8.En
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class SignUpForHikeSteps : En {
    private val scenario = RegistrationScenario()
    private lateinit var hikeBefore: Hike
    private lateinit var registrationsBefore: List<Registration>
    private var response: Result<SignUpForHikeResponse>? = null

    init {
        Given("un randonneur authentifié avec une adhésion active et un niveau admissible") {
            scenario.hikers.repository.save(testHiker(HIKER))
        }
        Given("une randonnée ouverte avant son échéance avec une place restante") {
            scenario.setHike(capacity = 2)
            scenario.seed("confirmed-r1", "R1", RegistrationStatus.CONFIRMED)
        }
        Given("une randonnée complète avant son échéance avec deux randonneurs en attente") {
            scenario.setHike(status = HikeStatus.FULL)
            scenario.seed("confirmed-r1", "R1", RegistrationStatus.CONFIRMED)
            scenario.seed("waitlisted-r2", "R2", RegistrationStatus.WAITLISTED)
            scenario.seed("waitlisted-r3", "R3", RegistrationStatus.WAITLISTED)
        }
        Given("un randonneur authentifié de niveau {string} avec une adhésion active") { skill: String ->
            assertEquals("intermédiaire", skill)
            scenario.hikers.repository.save(testHiker(HIKER, skillLevel = SkillLevel.INTERMEDIATE))
        }
        Given("une randonnée ouverte de difficulté {string} avant son échéance avec une place disponible") {
            difficulty: String ->
            val hikeDifficulty = when (difficulty) {
                "facile" -> HikeDifficulty.EASY
                "modérée" -> HikeDifficulty.MODERATE
                "difficile" -> HikeDifficulty.HARD
                else -> error("Difficulté inconnue : $difficulty")
            }
            scenario.setHike(difficulty = hikeDifficulty)
        }
        Given("une demande d'inscription avec {string}") { problem: String ->
            scenario.setHike()
            when (problem) {
                "aucune session authentifiée" -> scenario.account = null
                "adhésion expirée" -> scenario.hikers.repository.save(
                    testHiker(HIKER, membershipStatus = MembershipStatus.EXPIRED),
                )
                "adhésion suspendue" -> scenario.hikers.repository.save(
                    testHiker(HIKER, membershipStatus = MembershipStatus.SUSPENDED),
                )
                "difficulté supérieure de deux niveaux" -> {
                    scenario.hikers.repository.save(testHiker(HIKER, skillLevel = SkillLevel.BEGINNER))
                    scenario.setHike(difficulty = HikeDifficulty.HARD)
                }
                "date limite atteinte" -> scenario.setHike(deadline = scenario.now)
                "randonnée fermée" -> scenario.setHike(status = HikeStatus.CLOSED)
                "randonnée annulée" -> scenario.setHike(status = HikeStatus.CANCELLED)
                "le randonneur organise cette randonnée" -> {
                    val organizerId = scenario.hike.organizerId
                    scenario.hikers.repository.save(testHiker(organizerId))
                    scenario.account = SessionAccount(organizerId)
                }
                "inscription déjà confirmée" -> {
                    scenario.setHike(status = HikeStatus.FULL)
                    scenario.seed(REGISTRATION_ID, HIKER, RegistrationStatus.CONFIRMED)
                }
                "inscription déjà en attente" -> {
                    scenario.setHike(status = HikeStatus.FULL)
                    scenario.seed("confirmed-r1", "R1", RegistrationStatus.CONFIRMED)
                    scenario.seed(REGISTRATION_ID, HIKER, RegistrationStatus.WAITLISTED)
                }
                else -> error("Problème inconnu : $problem")
            }
        }

        When("il invoque signUpForHike") { invoke() }
        When("signUpForHike est invoquée") { invoke() }

        Then("une inscription confirmée et horodatée est enregistrée") {
            assertRegistration(RegistrationStatus.CONFIRMED, null)
        }
        Then("la randonnée devient complète en consignant le randonneur responsable du changement") {
            assertEquals(HikeStatus.FULL, scenario.hike.status)
            val change = scenario.hike.history.last()
            assertEquals(HIKER, change.actorId)
            assertEquals(scenario.now, change.occurredAt)
        }
        Then("un courriel de confirmation est envoyé") {
            val notification = scenario.notifications.messages.single()
            assertEquals(DeliveryStatus.SENT, notification.status)
            val message = notification.content
            assertEquals("$HIKER@example.test", message.recipientEmail)
            assertEquals("Inscription confirmée", message.subject)
            assertTrue(scenario.hike.title in message.body)
        }
        Then("son inscription est horodatée et placée en attente en position {int}") { position: Int ->
            assertRegistration(RegistrationStatus.WAITLISTED, position)
            assertEquals(hikeBefore.history, scenario.hike.history)
        }
        Then("un courriel lui indique sa position dans la liste") {
            val notification = scenario.notifications.messages.single()
            assertEquals(DeliveryStatus.SENT, notification.status)
            val message = notification.content
            assertEquals("$HIKER@example.test", message.recipientEmail)
            assertEquals("Liste d'attente", message.subject)
            assertTrue(Regex("""\b3\b""").containsMatchIn(message.body))
        }
        Then("son inscription est confirmée") {
            assertRegistration(RegistrationStatus.CONFIRMED, null)
        }
        Then("l'inscription est refusée sans modification") {
            assertIs<DomainRejection>(assertNotNull(response).exceptionOrNull())
            assertEquals(hikeBefore.history, scenario.hike.history)
            assertEquals(registrationsBefore, scenario.registrations.findByHike(HIKE_ID))
            assertTrue(scenario.events.isEmpty())
            assertTrue(scenario.notifications.messages.isEmpty())
        }
    }

    private fun invoke() {
        hikeBefore = scenario.hike
        registrationsBefore = scenario.registrations.findByHike(HIKE_ID)
        response = runCatching { scenario.signUp.signUpForHike(SignUpForHikeQuery(HIKE_ID)) }
    }

    private fun assertRegistration(expectedStatus: RegistrationStatus, position: Int?) {
        val result = assertNotNull(response).getOrThrow()
        assertEquals(expectedStatus, result.status)
        assertEquals(position, result.waitingListPosition)
        val registration = assertNotNull(scenario.registrations.find(result.registrationId))
        assertEquals(HIKE_ID, registration.hikeId)
        assertEquals(HIKER, registration.hikerId)
        assertEquals(expectedStatus, registration.status)
        assertEquals(scenario.now, registration.registeredAt)
        assertEquals(
            RegistrationCreated(registration.id, HIKE_ID, HIKER, expectedStatus, scenario.now),
            scenario.events.filterIsInstance<RegistrationCreated>().single(),
        )
    }
}
