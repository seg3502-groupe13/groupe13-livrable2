package application.usecases.implementation

import application.dtos.queries.CancelSignUpQuery
import application.services.CurrentSession
import application.usecases.CancelSignUp
import domain.hikers.HikersFacade
import domain.hikes.HikesFacade
import domain.notifications.NotificationsFacade
import domain.registrations.RegistrationsFacade
import domain.shared.DomainRejection
import java.time.Clock

class CancelSignUpImplementation(
    private val hikers: HikersFacade,
    private val hikes: HikesFacade,
    private val registrations: RegistrationsFacade,
    private val notifications: NotificationsFacade,
    private val session: CurrentSession,
    private val clock: Clock,
) : CancelSignUp {
    override fun cancelSignUp(query: CancelSignUpQuery) {
        val account = session.account() ?: throw DomainRejection("L'authentification est requise.")
        val registration = registrations.find(query.registrationId)
            ?: throw DomainRejection("Inscription introuvable.")

        hikes.withHike(registration.hikeId) { hike ->
            val now = clock.instant()
            val result = registrations.cancel(hike, registration.id, account.accountId, now)
            hikes.recordCapacity(hike, result.spotsRemaining, account.accountId, now)
            result.promoted?.let { promoted ->
                val hiker = checkNotNull(hikers.find(promoted.hikerId))
                notifications.promotion(hike, hiker, promoted.id, now)
            }
        }
    }
}
