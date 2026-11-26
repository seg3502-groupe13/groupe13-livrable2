package application.usecases.implementation

import application.dtos.queries.CancelHikeQuery
import application.services.CurrentSession
import application.usecases.CancelHike
import domain.hikers.HikersFacade
import domain.hikes.HikesFacade
import domain.notifications.NotificationsFacade
import domain.registrations.RegistrationsFacade
import domain.shared.DomainRejection
import java.time.Clock

class CancelHikeImplementation(
    private val session: CurrentSession,
    private val hikes: HikesFacade,
    private val registrations: RegistrationsFacade,
    private val hikers: HikersFacade,
    private val notifications: NotificationsFacade,
    private val clock: Clock,
) : CancelHike {
    override fun cancelHike(query: CancelHikeQuery) {
        val actor = session.account() ?: throw DomainRejection("Une session authentifiée est requise.")
        hikes.withHike(query.hikeId) { hike ->
            if (!actor.isAdministrator && actor.accountId != hike.organizerId) {
                throw DomainRejection("Seuls l'organisateur et les administrateurs peuvent annuler cette randonnée.")
            }
            val now = clock.instant()
            val reason = query.reason.trim()
            val recipients = registrations.active(hike.id).associate { registration ->
                registration.id to (hikers.find(registration.hikerId)
                    ?: throw DomainRejection("Randonneur introuvable pour l'inscription ${registration.id}."))
            }
            val cancelledHike = hikes.cancel(hike, reason, actor.accountId, now)
            registrations.cancelAll(hike.id, actor.accountId, now).forEach { registration ->
                notifications.cancellation(cancelledHike, recipients.getValue(registration.id), registration.id, reason, now)
            }
        }
    }
}
