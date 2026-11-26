package contracts

import application.dtos.queries.CancelSignUpQuery
import application.dtos.queries.CloseHikeQuery
import application.dtos.queries.SignUpForHikeQuery
import application.usecases.implementation.CloseHikeImplementation
import domain.hikes.Hike
import domain.hikes.HikeStatus
import domain.hikes.HikeStatusChange
import domain.hikes.HikeStatusChanged
import domain.hikes.SYSTEM_ACTOR
import domain.identity.SessionAccount
import domain.registrations.Registration
import domain.registrations.RegistrationStatus
import domain.shared.DomainRejection
import io.cucumber.java8.En
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertTrue

class CloseHikeSteps : En {
    private val f = HikeFixtures()
    private val closeHike = CloseHikeImplementation(f.hikes, f.clock)
    private lateinit var initial: Hike

    init {
        Given("une randonnée {string} dont la date limite d'inscription est atteinte") { status: String ->
            val initialStatus = when (status) {
                "ouverte" -> HikeStatus.OPEN
                "complète" -> HikeStatus.FULL
                else -> error(status)
            }
            initial = f.putHike("to-close", initialStatus, registrationDeadline = f.now)
            f.registrationStore.save(
                Registration("existing", initial.id, f.beginner.id, RegistrationStatus.CONFIRMED, f.now.minusSeconds(300)),
            )
            if (initialStatus == HikeStatus.FULL) {
                for (id in listOf("r2", "r3")) {
                    f.registrationStore.save(
                        Registration(id, initial.id, id, RegistrationStatus.CONFIRMED, f.now.minusSeconds(300)),
                    )
                }
            }
        }
        Given("une randonnée ouverte dont la date limite est future") {
            initial = f.putHike("to-close")
        }
        When("le système invoque closeHike") {
            closeHike.closeHike(CloseHikeQuery(initial.id))
        }
        Then("la randonnée devient fermée et l'acteur système est consigné dans l'historique") {
            val closed = savedHike()
            val expected = HikeStatusChange(HikeStatus.CLOSED, f.now, SYSTEM_ACTOR)
            assertEquals(HikeStatus.CLOSED, closed.status)
            assertEquals(initial.history + expected, closed.history)
            assertEquals(HikeStatusChanged(initial.id, initial.status, expected), assertIs<HikeStatusChanged>(f.events.single()))
        }
        Then("aucune nouvelle inscription ni annulation d'inscription n'est acceptée") {
            val closed = savedHike()
            assertFalse(closed.isRegistrationOpen(f.now))
            val retained = f.registrationStore.findByHike(closed.id)
            assertEquals(if (initial.status == HikeStatus.FULL) 3 else 1, retained.size)
            f.currentAccount = SessionAccount(f.organizerId)
            assertFailsWith<DomainRejection> { f.signUp.signUpForHike(SignUpForHikeQuery(closed.id)) }
            f.currentAccount = SessionAccount(f.beginner.id)
            assertFailsWith<DomainRejection> { f.cancelSignUp.cancelSignUp(CancelSignUpQuery("existing")) }
            assertEquals(retained, f.registrationStore.findByHike(closed.id))
            assertEquals(closed.history, savedHike().history)
        }
        Then("la randonnée reste ouverte et aucune fermeture n'est enregistrée") {
            assertEquals(HikeStatus.OPEN, savedHike().status)
            assertEquals(initial.history, savedHike().history)
            assertTrue(f.events.isEmpty())
        }
    }

    private fun savedHike(): Hike = checkNotNull(f.hikeStore.find(initial.id))
}
