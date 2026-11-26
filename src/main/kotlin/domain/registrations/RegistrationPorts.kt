package domain.registrations

import java.time.Instant

fun interface RegistrationFactory {
    fun create(hikeId: String, hikerId: String, status: RegistrationStatus, registeredAt: Instant): Registration
}

interface RegistrationRepository {
    fun find(id: String): Registration?

    /** Returns registrations in creation order, including when timestamps are equal. */
    fun findByHike(hikeId: String): List<Registration>

    fun save(registration: Registration)
}
