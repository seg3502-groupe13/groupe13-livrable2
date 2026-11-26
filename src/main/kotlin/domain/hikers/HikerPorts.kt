package domain.hikers

import domain.shared.DomainEvent
import java.time.Instant
import java.time.LocalDate

fun interface HikerFactory {
    fun create(
        accountId: String,
        email: String,
        dateOfBirth: LocalDate,
        profile: PersonalProfile,
        waiver: LiabilityWaiver,
    ): Hiker
}

interface HikerRepository {
    fun find(id: String): Hiker?
    fun save(hiker: Hiker)
}

fun interface InvitationCodes {
    fun isValid(code: String): Boolean
}

data class HikerRegistered(val hikerId: String, override val occurredAt: Instant) : DomainEvent

data class HikerProfileUpdated(val hikerId: String, override val occurredAt: Instant) : DomainEvent

data class HikerMembershipUpdated(
    val hikerId: String,
    val previousStatus: MembershipStatus,
    val newStatus: MembershipStatus,
    val administratorId: String,
    override val occurredAt: Instant,
) : DomainEvent

data class OrganizerApproved(
    val hikerId: String,
    val administratorId: String,
    override val occurredAt: Instant,
) : DomainEvent
