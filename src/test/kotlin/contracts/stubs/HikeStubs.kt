package contracts.stubs

import application.services.NccTrailService
import application.services.NccUnavailable
import domain.hikes.Hike
import domain.hikes.HikeFactory
import domain.hikes.HikePlan
import domain.hikes.HikeRepository
import domain.trails.Trail
import domain.trails.TrailRepository
import domain.trails.TrailSnapshot
import java.time.Instant

class HikeStore : HikeRepository {
    private val hikes = linkedMapOf<String, Hike>()

    override fun find(id: String): Hike? = hikes[id]

    override fun all(): List<Hike> = hikes.values.toList()

    override fun save(hike: Hike) {
        hikes[hike.id] = hike
    }
}

class SequentialHikeFactory : HikeFactory {
    private var nextId = 1

    override fun create(organizerId: String, plan: HikePlan, trail: TrailSnapshot, now: Instant): Hike =
        Hike("hike-${nextId++}", organizerId, plan, trail, now)
}

class CachedTrails(var trail: Trail? = null) : TrailRepository {
    override fun find(trailId: String): Trail? = trail?.takeIf { it.id == trailId }
}

class StubNccTrails(var trail: Trail? = null) : NccTrailService {
    var available = true

    override fun find(trailId: String): Trail? {
        if (!available) throw NccUnavailable()
        return trail?.takeIf { it.id == trailId }
    }
}
