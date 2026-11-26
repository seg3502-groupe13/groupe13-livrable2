package domain.registrations

import domain.shared.DomainRejection
import java.time.Instant

data class Registration(
    val id: String,
    val hikeId: String,
    val hikerId: String,
    val status: RegistrationStatus,
    val registeredAt: Instant,
) {
    internal fun cancel(): Registration {
        if (status == RegistrationStatus.CANCELLED) {
            throw DomainRejection("L'inscription est déjà annulée.")
        }
        return copy(status = RegistrationStatus.CANCELLED)
    }

    internal fun promote(): Registration {
        check(status == RegistrationStatus.WAITLISTED)
        return copy(status = RegistrationStatus.CONFIRMED)
    }
}
