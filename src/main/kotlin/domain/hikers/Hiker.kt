package domain.hikers

import domain.hikes.HikeDifficulty
import domain.shared.DomainRejection
import java.time.Instant
import java.time.LocalDate

data class Address(
    val street: String,
    val city: String,
    val province: String,
    val postalCode: String,
    val country: String,
) {
    init {
        requireFields(street, city, province, postalCode, country)
    }
}

data class EmergencyContact(val name: String, val phone: String) {
    init {
        requireFields(name, phone)
    }
}

data class PersonalProfile(
    val firstName: String,
    val lastName: String,
    val phone: String,
    val address: Address,
    val emergencyContact: EmergencyContact,
    val skillLevel: SkillLevel,
) {
    init {
        requireFields(firstName, lastName, phone)
    }
}

data class LiabilityWaiver(val acceptedAt: Instant, val legalGuardianName: String?)

data class OrganizerCertification(
    val certificateNumber: String,
    val issuedOn: LocalDate,
    val expiresOn: LocalDate,
    val maximumDifficulty: HikeDifficulty,
) {
    init {
        requireFields(certificateNumber)
        if (issuedOn.isAfter(expiresOn)) {
            throw DomainRejection("La délivrance du certificat doit précéder ou coïncider avec son expiration.")
        }
    }

    fun covers(date: LocalDate, difficulty: HikeDifficulty): Boolean =
        date in issuedOn..expiresOn && difficulty <= maximumDifficulty
}

class Hiker(
    val id: String,
    val email: String,
    val dateOfBirth: LocalDate,
    val profile: PersonalProfile,
    val waiver: LiabilityWaiver,
    val membershipStatus: MembershipStatus = MembershipStatus.ACTIVE,
    val organizerCertification: OrganizerCertification? = null,
) {
    val name: String get() = "${profile.firstName} ${profile.lastName}".trim()
    val skillLevel: SkillLevel get() = profile.skillLevel

    fun withProfile(profile: PersonalProfile): Hiker =
        if (profile == this.profile) this
        else Hiker(id, email, dateOfBirth, profile, waiver, membershipStatus, organizerCertification)

    fun withMembership(status: MembershipStatus): Hiker =
        if (status == membershipStatus) this
        else Hiker(id, email, dateOfBirth, profile, waiver, status, organizerCertification)

    fun withCertification(certification: OrganizerCertification): Hiker =
        if (certification == organizerCertification) this
        else Hiker(id, email, dateOfBirth, profile, waiver, membershipStatus, certification)
}

private fun requireFields(vararg fields: String) {
    if (fields.any { it.isBlank() }) {
        throw DomainRejection("Des renseignements obligatoires sont manquants.")
    }
}
