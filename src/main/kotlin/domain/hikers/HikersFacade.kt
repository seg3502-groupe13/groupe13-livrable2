package domain.hikers

import domain.shared.DomainEventEmitter
import domain.shared.DomainRejection
import java.time.Instant
import java.time.LocalDate

class HikersFacade(
    private val hikers: HikerRepository,
    private val factory: HikerFactory,
    private val invitations: InvitationCodes,
    private val events: DomainEventEmitter,
) {
    @Synchronized
    fun find(id: String): Hiker? = hikers.find(id)

    fun checkInvitation(code: String) {
        if (code.isBlank() || !invitations.isValid(code)) {
            throw DomainRejection("Le code d'invitation est invalide.")
        }
    }

    fun prepareWaiver(
        dateOfBirth: LocalDate,
        today: LocalDate,
        accepted: Boolean,
        legalGuardianName: String?,
        now: Instant,
    ): LiabilityWaiver {
        if (dateOfBirth.isAfter(today)) {
            throw DomainRejection("La date de naissance ne peut pas être future.")
        }
        if (!accepted) throw DomainRejection("La décharge doit être acceptée.")
        val isMinor = dateOfBirth.isAfter(today.minusYears(18))
        if (isMinor && legalGuardianName.isNullOrBlank()) {
            throw DomainRejection("Le tuteur légal doit être nommé pour un mineur.")
        }
        return LiabilityWaiver(now, legalGuardianName?.trim()?.takeIf { isMinor })
    }

    fun prepareHiker(
        accountId: String,
        email: String,
        dateOfBirth: LocalDate,
        profile: PersonalProfile,
        waiver: LiabilityWaiver,
    ): Hiker = factory.create(accountId, email, dateOfBirth, profile, waiver)

    @Synchronized
    fun save(hiker: Hiker) = hikers.save(hiker)

    fun announceRegistration(hiker: Hiker, now: Instant) {
        events.emit(HikerRegistered(hiker.id, now))
    }

    @Synchronized
    fun updateProfile(id: String, profile: PersonalProfile, now: Instant) {
        val previous = existing(id)
        val updated = previous.withProfile(profile)
        if (updated !== previous) {
            hikers.save(updated)
            events.emit(HikerProfileUpdated(id, now))
        }
    }

    @Synchronized
    fun updateMembership(id: String, status: MembershipStatus, administratorId: String, now: Instant) {
        val previous = existing(id)
        val updated = previous.withMembership(status)
        if (updated !== previous) {
            hikers.save(updated)
            events.emit(HikerMembershipUpdated(id, previous.membershipStatus, status, administratorId, now))
        }
    }

    @Synchronized
    fun approveOrganizer(id: String, certification: OrganizerCertification, administratorId: String, now: Instant) {
        val previous = existing(id)
        val updated = previous.withCertification(certification)
        if (updated !== previous) {
            hikers.save(updated)
            events.emit(OrganizerApproved(id, administratorId, now))
        }
    }

    private fun existing(id: String): Hiker = find(id) ?: throw DomainRejection("Le randonneur est inconnu.")
}
