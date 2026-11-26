package application.usecases.implementation

import application.dtos.queries.RegisterHikerQuery
import application.services.PasswordHasher
import application.usecases.RegisterHiker
import domain.hikers.HikersFacade
import domain.hikes.CLUB_ZONE
import domain.identity.IdentityFacade
import domain.shared.DomainRejection
import java.time.Clock

class RegisterHikerImplementation(
    private val identity: IdentityFacade,
    private val hikers: HikersFacade,
    private val passwords: PasswordHasher,
    private val clock: Clock,
) : RegisterHiker {
    @Synchronized
    override fun registerHiker(query: RegisterHikerQuery): String {
        val now = clock.instant()
        hikers.checkInvitation(query.invitationCode)
        if (query.password.isBlank()) throw DomainRejection("Le mot de passe est obligatoire.")
        val profile = query.profile.toDomain()
        val waiver = hikers.prepareWaiver(
            query.dateOfBirth,
            now.atZone(CLUB_ZONE).toLocalDate(),
            query.liabilityWaiver.accepted,
            query.liabilityWaiver.legalGuardianName,
            now,
        )
        val account = identity.prepareAccount(query.email) { passwords.hash(query.password) }
        val hiker = hikers.prepareHiker(account.id, account.email.value, query.dateOfBirth, profile, waiver)
        identity.save(account)
        hikers.save(hiker)
        identity.announceRegistration(account, now)
        hikers.announceRegistration(hiker, now)
        return hiker.id
    }
}
