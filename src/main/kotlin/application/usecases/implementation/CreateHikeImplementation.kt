package application.usecases.implementation

import application.dtos.queries.CreateHikeQuery
import application.services.CurrentSession
import application.services.NccTrailService
import application.services.NccUnavailable
import application.usecases.CreateHike
import domain.hikers.HikersFacade
import domain.hikes.CLUB_ZONE
import domain.hikes.HikePlan
import domain.hikes.HikesFacade
import domain.shared.DomainRejection
import domain.trails.TrailsFacade
import java.time.Clock

class CreateHikeImplementation(
    private val session: CurrentSession,
    private val hikers: HikersFacade,
    private val trails: TrailsFacade,
    private val ncc: NccTrailService,
    private val hikes: HikesFacade,
    private val clock: Clock,
) : CreateHike {
    override fun createHike(query: CreateHikeQuery): String {
        val organizerId = session.account()?.accountId
            ?: throw DomainRejection("Un organisateur authentifié est requis.")
        val certification = hikers.find(organizerId)?.organizerCertification
            ?: throw DomainRejection("Une certification d'organisateur approuvée est requise.")
        val startAt = query.startsAt.toInstant()
        val date = startAt.atZone(CLUB_ZONE).toLocalDate()
        val trail = try {
            ncc.find(query.trailId)
        } catch (_: NccUnavailable) {
            trails.cached(query.trailId)
        }
        val snapshot = trails.forHike(query.trailId, date, trail)
        if (!certification.covers(date, snapshot.difficulty)) {
            throw DomainRejection("La certification ne couvre pas la date ou la difficulté de la randonnée.")
        }
        val plan = HikePlan(
            query.title.trim(), query.description.trim(), startAt, query.expectedDurationMinutes,
            query.registrationDeadline.toInstant(), query.capacity,
        )
        return hikes.create(organizerId, plan, snapshot, clock.instant()).id
    }
}
