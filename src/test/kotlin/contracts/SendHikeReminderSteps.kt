package contracts

import application.dtos.queries.CancelHikeQuery
import application.dtos.queries.SendHikeReminderQuery
import domain.hikes.HikeStatus
import domain.notifications.DeliveryStatus
import domain.notifications.NotificationKind
import domain.notifications.NotificationQueued
import domain.notifications.NotificationSent
import domain.notifications.Precipitation
import io.cucumber.java8.En
import kotlin.test.assertContains
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class SendHikeReminderSteps : En {
    private val scenario = HikeNotificationScenario()
    private var warning = ""

    init {
        Given("une randonnée non annulée prévue dans un jour") { scenario.setupHike() }
        Given("des inscriptions confirmées, en attente et annulées") { scenario.setupRegistrations() }
        Given("des prévisions sans pluie ni neige") { scenario.precipitation = Precipitation.NONE }
        Given("une randonnée non annulée prévue dans un jour avec des participants confirmés") {
            scenario.setupHike()
            scenario.setupRegistrations()
        }
        Given("des prévisions de {string} au point de départ à la date de la randonnée") { forecast: String ->
            warning = forecast
            scenario.precipitation = when (forecast) {
                "pluie" -> Precipitation.RAIN
                "neige" -> Precipitation.SNOW
                else -> error("Prévision inconnue : $forecast")
            }
        }
        Given("le service météorologique indisponible") { scenario.precipitation = null }
        Given("le service de courriel indisponible") { scenario.notificationStubs.unavailable = true }
        Given("une randonnée annulée prévue dans un jour") {
            scenario.setupHike(HikeStatus.CANCELLED)
            scenario.setupRegistrations()
        }
        Given("une randonnée dont le début est dans deux jours avec des participants confirmés") {
            scenario.setupHike(startAt = scenario.now.plusSeconds(172_800))
            scenario.setupRegistrations()
        }
        Given("une randonnée non annulée dont le rappel était prévu il y a une minute") {
            scenario.setupHike(startAt = scenario.now.plusSeconds(86_340))
            scenario.setupRegistrations()
        }
        When("le système invoque sendHikeReminder") { invoke() }
        When("le service de courriel redevient disponible et le système réinvoque sendHikeReminder deux fois") {
            scenario.notificationStubs.unavailable = false
            repeat(2) { invoke() }
        }
        When("la randonnée est annulée pendant la panne de courriel") {
            scenario.cancel.cancelHike(CancelHikeQuery(scenario.hikeId, "Sentier fermé"))
        }
        When("le service de courriel redevient disponible et le système reprend les envois") {
            scenario.notificationStubs.unavailable = false
            scenario.notificationStubs.facade.retryPendingNotices(scenario.now)
            invoke()
        }
        Then("seuls les participants confirmés reçoivent un courriel") { assertReminderDelivered() }
        Then("le rappel contient la date, l'heure, le sentier et son point de départ") {
            val content = scenario.notificationStubs.messages.single().content.body
            listOf("2026-10-21", "10:00", "Lac Rose", "Stationnement P4").forEach { assertContains(content, it) }
            assertEquals(listOf("Stationnement P4" to scenario.hike().startAt), scenario.forecastRequests)
        }
        Then("les rappels comprennent un avertissement météorologique") {
            assertReminderDelivered()
            val content = scenario.notificationStubs.messages.single().content.body
            assertContains(content, "Avertissement météo")
            assertContains(content, warning)
            assertEquals(listOf("Stationnement P4" to scenario.hike().startAt), scenario.forecastRequests)
        }
        Then("les rappels sont envoyés sans avertissement météorologique") {
            assertReminderDelivered()
            assertFalse("Avertissement" in scenario.notificationStubs.messages.single().content.body)
        }
        Then("aucun rappel n'est envoyé") {
            assertTrue(scenario.notificationStubs.messages.isEmpty())
            assertTrue(scenario.notificationStubs.delivered.isEmpty())
            assertTrue(scenario.forecastRequests.isEmpty())
            assertTrue(scenario.events.isEmpty())
        }
        Then("le rappel reste en attente et aucun courriel n'est envoyé") {
            assertEquals(DeliveryStatus.PENDING, scenario.notificationStubs.messages.single().status)
            assertTrue(scenario.notificationStubs.delivered.isEmpty())
            assertEquals(1, scenario.events.filterIsInstance<NotificationQueued>().size)
            assertTrue(scenario.events.filterIsInstance<NotificationSent>().isEmpty())
        }
        Then("le rappel est envoyé une seule fois") { assertReminderDelivered() }
        Then("seuls les avis d'annulation sont envoyés") {
            val messages = scenario.notificationStubs.messages
            val sent = messages.filter { it.status == DeliveryStatus.SENT }
            assertEquals(List(2) { NotificationKind.HIKE_CANCELLATION }, sent.map { it.key.kind })
            assertEquals(sent.map { it.content.recipientEmail }, scenario.notificationStubs.delivered)
            assertEquals(1, scenario.forecastRequests.size)
        }
    }

    private fun invoke() = scenario.reminder.sendHikeReminder(SendHikeReminderQuery(scenario.hikeId))

    private fun assertReminderDelivered() {
        assertEquals(listOf("confirmed@example.test"), scenario.notificationStubs.delivered)
        assertEquals(DeliveryStatus.SENT, scenario.notificationStubs.messages.single().status)
        assertEquals(1, scenario.events.filterIsInstance<NotificationQueued>().size)
        assertEquals(1, scenario.events.filterIsInstance<NotificationSent>().size)
    }
}
