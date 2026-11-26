package application.usecases.implementation

import application.dtos.queries.ApproveOrganizerQuery
import application.dtos.queries.PersonalProfileQuery
import application.dtos.queries.UpdateHikerProfileQuery
import application.dtos.queries.UpdateMembershipStatusQuery
import application.services.CurrentSession
import application.usecases.UpdateHiker
import domain.hikers.Address
import domain.hikers.EmergencyContact
import domain.hikers.HikersFacade
import domain.hikers.OrganizerCertification
import domain.hikers.PersonalProfile
import domain.shared.DomainRejection
import java.time.Clock

class UpdateHikerImplementation(
    private val currentSession: CurrentSession,
    private val hikers: HikersFacade,
    private val clock: Clock,
) : UpdateHiker {
    override fun updateHikerProfile(query: UpdateHikerProfileQuery) {
        if (currentSession.account()?.accountId != query.hikerId) {
            throw DomainRejection("La modification du profil est réservée à son propriétaire.")
        }
        hikers.updateProfile(query.hikerId, query.profile.toDomain(), clock.instant())
    }

    override fun updateMembershipStatus(query: UpdateMembershipStatusQuery) {
        val administratorId = administratorId()
        hikers.updateMembership(query.hikerId, query.status, administratorId, clock.instant())
    }

    override fun approveOrganizer(query: ApproveOrganizerQuery) {
        val administratorId = administratorId()
        val certification = with(query.certification) {
            OrganizerCertification(certificateNumber.trim(), issuedOn, expiresOn, maximumDifficulty)
        }
        hikers.approveOrganizer(query.hikerId, certification, administratorId, clock.instant())
    }

    private fun administratorId(): String {
        val account = currentSession.account()
        if (account?.isAdministrator != true) {
            throw DomainRejection("Cette modification est réservée à un administrateur.")
        }
        return account.accountId
    }
}

internal fun PersonalProfileQuery.toDomain(): PersonalProfile = PersonalProfile(
    firstName.trim(),
    lastName.trim(),
    phone.trim(),
    with(address) { Address(street.trim(), city.trim(), province.trim(), postalCode.trim(), country.trim()) },
    with(emergencyContact) { EmergencyContact(name.trim(), phone.trim()) },
    skillLevel,
)
