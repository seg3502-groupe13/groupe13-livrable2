package contracts

import application.dtos.queries.CancelHikeQuery
import domain.hikes.HikeStatus
import domain.hikes.HikeStatusChanged
import domain.identity.SessionAccount
import domain.notifications.NotificationQueued
import domain.notifications.NotificationSent
import domain.registrations.RegistrationStatus
import domain.registrations.RegistrationStatusChanged
import domain.shared.DomainRejection
import io.cucumber.java8.En
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertTrue

class CancelHikeSteps : En {
    private val scenario = HikeNotificationScenario()
    private var reason = "Conditions dangereuses"
    private var result: Result<Unit>? = null

    init {
        Given("{string} authentifié et une randonnée non commencée") { actor: String ->
            scenario.actor = when (actor) {
                "l'organisateur de la randonnée" -> SessionAccount(scenario.organizerId)
                "un administrateur" -> SessionAccount("admin", isAdministrator = true)
                else -> error("Acteur inconnu : $actor")
            }
            scenario.setupHike()
        }
        Given("des inscriptions confirmées, en attente et déjà annulées") { scenario.setupRegistrations() }
        Given("l'organisateur authentifié et sa randonnée fermée mais non commencée") {
            scenario.setupHike(HikeStatus.CLOSED)
            scenario.setupRegistrations()
        }
        Given("une demande d'annulation de randonnée avec {string}") { issue: String ->
            scenario.setupHike()
            scenario.setupRegistrations()
            when (issue) {
                "autre organisateur sans droit administratif" -> scenario.actor = SessionAccount("other-organizer")
                "motif vide" -> reason = " "
                "début de la randonnée atteint" -> scenario.setupHike(startAt = scenario.now)
                "aucune session authentifiée" -> scenario.actor = null
                "randonnée déjà annulée" -> scenario.setupHike(HikeStatus.CANCELLED)
                else -> error("Problème inconnu : $issue")
            }
        }
        When("cet acteur invoque cancelHike avec le motif {string}") { input: String ->
            reason = input
            invoke()
        }
        When("il invoque cancelHike avec un motif non vide") { invoke() }
        When("cancelHike est invoquée") {
            val beforeHike = scenario.hike()
            val beforeRegistrations = scenario.registrations()
            invoke()
            assertEquals(beforeHike.history, scenario.hike().history)
            assertEquals(beforeRegistrations, scenario.registrations())
        }
        Then("la randonnée et toutes ses inscriptions actives deviennent annulées") {
            assertNotNull(result).getOrThrow()
            assertEquals(HikeStatus.CANCELLED, scenario.hike().status)
            assertEquals(List(3) { RegistrationStatus.CANCELLED }, scenario.registrations().map { it.status })
            val changes = scenario.events.filterIsInstance<RegistrationStatusChanged>()
            assertEquals(setOf("reg-confirmed", "reg-waiting"), changes.map { it.registrationId }.toSet())
            assertTrue(changes.all { it.occurredAt == scenario.now && it.actorId == scenario.actor?.accountId })
        }
        Then("chaque participant concerné reçoit un courriel avec le motif") { assertCancellationEmails() }
        Then("les participants concernés sont avisés par courriel") { assertCancellationEmails() }
        Then("l'acteur, l'instant et le motif sont consignés") {
            val entry = scenario.hike().history.last()
            assertEquals(scenario.actor?.accountId, entry.actorId)
            assertEquals(scenario.now, entry.occurredAt)
            assertEquals(reason, entry.reason)
            assertEquals(entry, scenario.events.filterIsInstance<HikeStatusChanged>().single().change)
        }
        Then("la randonnée et les inscriptions restent inchangées") {
            assertIs<DomainRejection>(assertNotNull(result).exceptionOrNull())
            assertTrue(scenario.events.isEmpty())
            assertTrue(scenario.notificationStubs.messages.isEmpty())
        }
    }

    private fun invoke() {
        result = runCatching { scenario.cancel.cancelHike(CancelHikeQuery(scenario.hikeId, reason)) }
    }

    private fun assertCancellationEmails() {
        assertEquals(listOf("confirmed@example.test", "waiting@example.test"), scenario.notificationStubs.delivered.sorted())
        assertTrue(scenario.notificationStubs.messages.all { reason in it.content.body })
        assertEquals(2, scenario.events.filterIsInstance<NotificationQueued>().size)
        assertEquals(2, scenario.events.filterIsInstance<NotificationSent>().size)
    }
}
