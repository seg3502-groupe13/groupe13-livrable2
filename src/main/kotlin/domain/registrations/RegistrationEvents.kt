package domain.registrations

import domain.shared.DomainEvent
import java.time.Instant

data class RegistrationCreated(
    val registrationId: String,
    val hikeId: String,
    val hikerId: String,
    val status: RegistrationStatus,
    override val occurredAt: Instant,
) : DomainEvent

data class RegistrationStatusChanged(
    val registrationId: String,
    val hikeId: String,
    val hikerId: String,
    val previousStatus: RegistrationStatus,
    val status: RegistrationStatus,
    val actorId: String,
    override val occurredAt: Instant,
) : DomainEvent
