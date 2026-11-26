package application.usecases.implementation

import application.dtos.queries.CloseHikeQuery
import application.usecases.CloseHike
import domain.hikes.HikesFacade
import java.time.Clock

class CloseHikeImplementation(private val hikes: HikesFacade, private val clock: Clock) : CloseHike {
    override fun closeHike(query: CloseHikeQuery) {
        hikes.close(query.hikeId, clock.instant())
    }
}
