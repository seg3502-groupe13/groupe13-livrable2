package contracts

import application.dtos.queries.CancelSignUpQuery
import contracts.RegistrationScenario.Companion.HIKE_ID
import contracts.RegistrationScenario.Companion.HIKER
import contracts.RegistrationScenario.Companion.REGISTRATION_ID
import domain.hikes.Hike
import domain.hikes.HikeStatus
import domain.notifications.DeliveryStatus
import domain.registrations.Registration
import domain.registrations.RegistrationStatus
import domain.registrations.RegistrationStatusChanged
import domain.shared.DomainRejection
import io.cucumber.java8.En
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CancelSignUpSteps : En {
    private val scenario = RegistrationScenario()
    private lateinit var hikeBefore: Hike
    private lateinit var registrationsBefore: List<Registration>
    private var response: Result<Unit>? = null
    private var originalStatus = RegistrationStatus.CONFIRMED

    init {
        Given("un randonneur authentifié propriétaire d'une inscription confirmée") {
            scenario.seed(REGISTRATION_ID, HIKER, RegistrationStatus.CONFIRMED)
        }
        Given("une randonnée complète avant son échéance avec R2 puis R3 en liste d'attente") {
            scenario.setHike(status = HikeStatus.FULL)
            scenario.seed("waitlisted-r2", "R2", RegistrationStatus.WAITLISTED)
            scenario.seed("waitlisted-r3", "R3", RegistrationStatus.WAITLISTED)
        }
        Given("un randonneur authentifié propriétaire d'une inscription {string}") { registration: String ->
            originalStatus = when (registration) {
                "confirmée" -> RegistrationStatus.CONFIRMED
                "en attente" -> RegistrationStatus.WAITLISTED
                else -> error("Statut inconnu : $registration")
            }
            scenario.seed(REGISTRATION_ID, HIKER, originalStatus)
        }
        Given("la randonnée avant son échéance dans la situation {string}") { situation: String ->
            scenario.setHike(status = HikeStatus.FULL)
            when (situation) {
                "complète sans liste d'attente" -> Unit
                "complète avec liste d'attente" -> {
                    scenario.seed("confirmed-r1", "R1", RegistrationStatus.CONFIRMED)
                    scenario.seed("waitlisted-r2", "R2", RegistrationStatus.WAITLISTED)
                }
                else -> error("Situation inconnue : $situation")
            }
        }
        Given("une demande de retrait de l'inscription avec {string}") { problem: String ->
            scenario.setHike(status = HikeStatus.FULL)
            val owner = if (problem == "inscription d'un autre compte") "R1" else HIKER
            scenario.seed(REGISTRATION_ID, owner, RegistrationStatus.CONFIRMED)
            when (problem) {
                "date limite atteinte" -> scenario.setHike(status = HikeStatus.FULL, deadline = scenario.now)
                "inscription d'un autre compte" -> Unit
                "aucune session authentifiée" -> scenario.account = null
                else -> error("Problème inconnu : $problem")
            }
        }

        When("il invoque cancelSignUp pour son inscription") { invoke() }
        When("cancelSignUp est invoquée") { invoke() }

        Then("son inscription devient annulée") { assertCancellation() }
        Then("R2 est confirmé automatiquement et informé par courriel") {
            assertEquals(RegistrationStatus.CONFIRMED, scenario.registrations.find("waitlisted-r2")?.status)
            val promotion = scenario.events.filterIsInstance<RegistrationStatusChanged>().last()
            assertEquals(
                RegistrationStatusChanged(
                    "waitlisted-r2", HIKE_ID, "R2", RegistrationStatus.WAITLISTED,
                    RegistrationStatus.CONFIRMED, HIKER, scenario.now,
                ),
                promotion,
            )
            val notification = scenario.notifications.messages.single()
            assertEquals(DeliveryStatus.SENT, notification.status)
            val message = notification.content
            assertEquals("R2@example.test", message.recipientEmail)
            assertEquals("Place confirmée", message.subject)
        }
        Then("R3 reste en attente et la randonnée reste complète") {
            assertEquals(RegistrationStatus.WAITLISTED, scenario.registrations.find("waitlisted-r3")?.status)
            assertEquals(HikeStatus.FULL, scenario.hike.status)
            assertEquals(hikeBefore.history, scenario.hike.history)
        }
        Then("son inscription devient annulée et aucune autre inscription n'est promue") {
            assertCancellation()
            assertEquals(
                registrationsBefore.filter { it.id != REGISTRATION_ID },
                scenario.registrations.findByHike(HIKE_ID).filter { it.id != REGISTRATION_ID },
            )
            assertEquals(1, scenario.events.filterIsInstance<RegistrationStatusChanged>().size)
            assertTrue(scenario.notifications.messages.isEmpty())
        }
        Then("la randonnée est {string}") { status: String ->
            val expected = when (status) {
                "ouverte" -> HikeStatus.OPEN
                "complète" -> HikeStatus.FULL
                else -> error("Statut inconnu : $status")
            }
            assertEquals(expected, scenario.hike.status)
        }
        Then("tout changement de statut conserve son responsable") {
            val changes = scenario.hike.history.drop(hikeBefore.history.size)
            if (scenario.hike.status == HikeStatus.OPEN) {
                val change = changes.single()
                assertEquals(HIKER, change.actorId)
                assertEquals(scenario.now, change.occurredAt)
            } else {
                assertTrue(changes.isEmpty())
            }
        }
        Then("aucune inscription n'est modifiée") {
            assertIs<DomainRejection>(assertNotNull(response).exceptionOrNull())
            assertEquals(registrationsBefore, scenario.registrations.findByHike(HIKE_ID))
            assertEquals(hikeBefore.history, scenario.hike.history)
            assertTrue(scenario.events.isEmpty())
            assertTrue(scenario.notifications.messages.isEmpty())
        }
    }

    private fun invoke() {
        hikeBefore = scenario.hike
        registrationsBefore = scenario.registrations.findByHike(HIKE_ID)
        response = runCatching { scenario.cancelSignUp.cancelSignUp(CancelSignUpQuery(REGISTRATION_ID)) }
    }

    private fun assertCancellation() {
        assertNotNull(response).getOrThrow()
        val registration = assertNotNull(scenario.registrations.find(REGISTRATION_ID))
        assertEquals(RegistrationStatus.CANCELLED, registration.status)
        assertEquals(
            RegistrationStatusChanged(
                REGISTRATION_ID, HIKE_ID, HIKER, originalStatus, RegistrationStatus.CANCELLED, HIKER, scenario.now,
            ),
            scenario.events.filterIsInstance<RegistrationStatusChanged>().first(),
        )
    }
}
