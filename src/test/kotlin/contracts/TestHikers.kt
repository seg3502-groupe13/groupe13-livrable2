package contracts

import domain.hikers.Address
import domain.hikers.EmergencyContact
import domain.hikers.Hiker
import domain.hikers.HikerFactory
import domain.hikers.HikerRepository
import domain.hikers.HikersFacade
import domain.hikers.InvitationCodes
import domain.hikers.LiabilityWaiver
import domain.hikers.MembershipStatus
import domain.hikers.OrganizerCertification
import domain.hikers.PersonalProfile
import domain.hikers.SkillLevel
import domain.shared.DomainEventEmitter
import java.time.Instant
import java.time.LocalDate

class TestHikerRepository(initial: List<Hiker>) : HikerRepository {
    private val hikers = initial.associateBy { it.id }.toMutableMap()

    override fun find(id: String): Hiker? = hikers[id]
    override fun save(hiker: Hiker) {
        hikers[hiker.id] = hiker
    }

    fun all(): List<Hiker> = hikers.values.toList()
}

class TestHikers(
    initial: List<Hiker> = emptyList(),
    events: DomainEventEmitter = DomainEventEmitter { },
) {
    val repository = TestHikerRepository(initial)
    val facade = HikersFacade(
        repository,
        HikerFactory { id, email, birth, profile, waiver -> Hiker(id, email, birth, profile, waiver) },
        InvitationCodes { it == "CAIRN-INVITATION" },
        events,
    )
}

fun testHiker(
    id: String,
    skillLevel: SkillLevel = SkillLevel.INTERMEDIATE,
    membershipStatus: MembershipStatus = MembershipStatus.ACTIVE,
    organizerCertification: OrganizerCertification? = null,
    email: String = "$id@example.test",
    name: String = id,
): Hiker {
    val nameParts = name.split(" ", limit = 2)
    return Hiker(
        id,
        email,
        LocalDate.parse("1992-06-01"),
        PersonalProfile(
            nameParts.first(),
            nameParts.getOrElse(1) { "Cairn" },
            "6135550101",
            Address("1 rue du Club", "Ottawa", "ON", "K1A 0B1", "Canada"),
            EmergencyContact("Camille Roy", "6135550102"),
            skillLevel,
        ),
        LiabilityWaiver(Instant.parse("2026-10-01T12:00:00Z"), null),
        membershipStatus,
        organizerCertification,
    )
}
