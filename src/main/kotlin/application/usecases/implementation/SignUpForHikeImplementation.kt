package application.usecases.implementation

import application.dtos.queries.SignUpForHikeQuery
import application.dtos.responses.SignUpForHikeResponse
import application.services.CurrentSession
import application.usecases.SignUpForHike
import domain.hikers.HikersFacade
import domain.hikes.HikesFacade
import domain.notifications.NotificationsFacade
import domain.registrations.RegistrationsFacade
import domain.shared.DomainRejection
import java.time.Clock

class SignUpForHikeImplementation(
    private val hikers: HikersFacade,
    private val hikes: HikesFacade,
    private val registrations: RegistrationsFacade,
    private val notifications: NotificationsFacade,
    private val session: CurrentSession,
    private val clock: Clock,
) : SignUpForHike {
    override fun signUpForHike(query: SignUpForHikeQuery): SignUpForHikeResponse {
        val account = session.account() ?: throw DomainRejection("L'authentification est requise.")
        val hiker = hikers.find(account.accountId) ?: throw DomainRejection("Randonneur introuvable.")

        return hikes.withHike(query.hikeId) { hike ->
            val now = clock.instant()
            val result = registrations.signUp(hike, hiker, now)
            hikes.recordCapacity(hike, result.spotsRemaining, hiker.id, now)
            notifications.signUp(hike, hiker, result.registration.id, result.waitingListPosition, now)
            SignUpForHikeResponse(result.registration.id, result.registration.status, result.waitingListPosition)
        }
    }
}
