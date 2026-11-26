package contracts.stubs

import domain.registrations.Registration
import domain.registrations.RegistrationFactory
import domain.registrations.RegistrationRepository
import domain.registrations.RegistrationStatus
import java.time.Instant

class RegistrationStore : RegistrationRepository {
    private val registrations = linkedMapOf<String, Registration>()

    override fun find(id: String): Registration? = registrations[id]

    override fun findByHike(hikeId: String): List<Registration> =
        registrations.values.filter { it.hikeId == hikeId }

    override fun save(registration: Registration) {
        registrations[registration.id] = registration
    }
}

class SequentialRegistrationFactory : RegistrationFactory {
    private var nextId = 1

    override fun create(hikeId: String, hikerId: String, status: RegistrationStatus, registeredAt: Instant): Registration =
        Registration("registration-${nextId++}", hikeId, hikerId, status, registeredAt)
}
