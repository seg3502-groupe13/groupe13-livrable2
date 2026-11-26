package contracts

import application.dtos.queries.AddressQuery
import application.dtos.queries.ApproveOrganizerQuery
import application.dtos.queries.EmergencyContactQuery
import application.dtos.queries.OrganizerCertificationQuery
import application.dtos.queries.PersonalProfileQuery
import application.dtos.queries.UpdateHikerProfileQuery
import application.dtos.queries.UpdateMembershipStatusQuery
import application.services.CurrentSession
import application.usecases.implementation.UpdateHikerImplementation
import domain.hikers.Address
import domain.hikers.EmergencyContact
import domain.hikers.Hiker
import domain.hikers.HikerMembershipUpdated
import domain.hikers.HikerProfileUpdated
import domain.hikers.MembershipStatus
import domain.hikers.OrganizerApproved
import domain.hikers.OrganizerCertification
import domain.hikers.PersonalProfile
import domain.hikers.SkillLevel
import domain.hikes.HikeDifficulty
import domain.identity.SessionAccount
import domain.shared.DomainEvent
import domain.shared.DomainEventEmitter
import domain.shared.DomainRejection
import io.cucumber.java8.En
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import kotlin.test.assertEquals
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue

class UpdateHikerSteps : En {
    private val instant = Instant.parse("2026-10-10T12:00:00Z")
    private val clock = Clock.fixed(instant, ZoneId.of("America/Toronto"))
    private val validCertification = OrganizerCertificationQuery(
        "CERT-135", LocalDate.parse("2026-08-01"), LocalDate.parse("2027-07-31"), HikeDifficulty.HARD,
    )
    private val originalCertification = OrganizerCertification(
        "CERT-001", LocalDate.parse("2026-02-01"), LocalDate.parse("2027-01-31"), HikeDifficulty.MODERATE,
    )
    private val replacement = PersonalProfileQuery(
        "Adèle",
        "Roy",
        "6135550111",
        AddressQuery("10 rue Principale", "Gatineau", "QC", "J8X 2L7", "Canada"),
        EmergencyContactQuery("Camille Roy", "6135550112"),
        SkillLevel.ADVANCED,
    )

    private var original = testHiker("randonneur")
    private var session: SessionAccount? = null
    private var profileQuery = UpdateHikerProfileQuery(original.id, replacement)
    private var certification = validCertification
    private var result: Result<Unit>? = null
    private val events = mutableListOf<DomainEvent>()
    private val hikers = TestHikers(listOf(original), DomainEventEmitter { events.add(it) })
    private val useCase = UpdateHikerImplementation(CurrentSession { session }, hikers.facade, clock)

    init {
        Given("un randonneur authentifié devant le formulaire de son profil actuel") {
            useHiker(testHiker(original.id, membershipStatus = MembershipStatus.EXPIRED, organizerCertification = originalCertification))
            session = SessionAccount(original.id)
        }
        Given("une demande de modification avec {string}") { problem: String ->
            session = SessionAccount(original.id)
            when (problem) {
                "aucune session authentifiée" -> session = null
                "profil d'un autre randonneur" -> session = SessionAccount("autre-randonneur")
                "données obligatoires manquantes" -> profileQuery = profileQuery.copy(profile = replacement.copy(firstName = ""))
                else -> error(problem)
            }
        }
        When("il invoque updateHikerProfile avec des coordonnées, un contact d'urgence et un niveau d'habileté valides") {
            updateProfile()
        }
        When("updateHikerProfile est invoquée") { updateProfile() }

        Then("ses informations personnelles sont enregistrées") {
            verifySuccess(HikerProfileUpdated(original.id, instant))
            assertEquals(
                PersonalProfile(
                    "Adèle", "Roy", "6135550111",
                    Address("10 rue Principale", "Gatineau", "QC", "J8X 2L7", "Canada"),
                    EmergencyContact("Camille Roy", "6135550112"), SkillLevel.ADVANCED,
                ),
                current().profile,
            )
        }
        Then("son courriel, sa naissance, son adhésion et son certificat restent inchangés") {
            val updated = current()
            assertEquals(original.email, updated.email)
            assertEquals(original.dateOfBirth, updated.dateOfBirth)
            assertEquals(original.membershipStatus, updated.membershipStatus)
            assertEquals(original.organizerCertification, updated.organizerCertification)
            assertEquals(original.waiver, updated.waiver)
        }
        Then("le profil reste inchangé et une erreur est retournée") { verifyRejection() }

        Given("un administrateur authentifié et un randonneur existant") {
            session = SessionAccount("admin", isAdministrator = true)
        }
        Given("un randonneur authentifié sans droit administratif") { session = SessionAccount(original.id) }
        When("il invoque updateMembershipStatus avec le statut {string}") { label: String ->
            val status = membership(label)
            val startingStatus = if (status == MembershipStatus.ACTIVE) MembershipStatus.EXPIRED else MembershipStatus.ACTIVE
            useHiker(testHiker(original.id, membershipStatus = startingStatus))
            updateMembership(status)
        }
        When("il invoque updateMembershipStatus") { updateMembership(MembershipStatus.SUSPENDED) }
        Then("le statut d'adhésion du randonneur devient {string}") { label: String ->
            val expected = membership(label)
            verifySuccess(HikerMembershipUpdated(original.id, original.membershipStatus, expected, "admin", instant))
            assertEquals(expected, current().membershipStatus)
            assertEquals(original.profile, current().profile)
            assertEquals(original.organizerCertification, current().organizerCertification)
        }
        Then("une erreur d'autorisation est retournée et le statut reste inchangé") { verifyRejection() }

        Given("un numéro de certificat, des dates de délivrance et d'expiration cohérentes et un niveau d'organisateur") {
            certification = validCertification
        }
        Given("un administrateur authentifié et une certification avec {string}") { problem: String ->
            session = SessionAccount("admin", isAdministrator = true)
            certification = when (problem) {
                "numéro manquant" -> validCertification.copy(certificateNumber = " ")
                "délivrance après l'expiration" -> validCertification.copy(issuedOn = validCertification.expiresOn.plusDays(1))
                else -> error(problem)
            }
        }
        When("il invoque approveOrganizer") { approveOrganizer() }
        When("il invoque approveOrganizer pour un randonneur existant") { approveOrganizer() }
        When("il invoque approveOrganizer pour lui-même") { approveOrganizer() }

        Then("le certificat et le niveau sont enregistrés et le randonneur devient organisateur") {
            verifySuccess(OrganizerApproved(original.id, "admin", instant))
            val assigned = assertNotNull(current().organizerCertification)
            assertEquals(
                OrganizerCertification("CERT-135", LocalDate.parse("2026-08-01"), LocalDate.parse("2027-07-31"), HikeDifficulty.HARD),
                assigned,
            )
            assertTrue(assigned.covers(LocalDate.now(clock), HikeDifficulty.HARD))
        }
        Then("la certification est refusée et le profil reste inchangé") { verifyRejection() }
        Then("une erreur d'autorisation est retournée sans accorder le rôle d'organisateur") {
            verifyRejection()
            assertNull(current().organizerCertification)
        }
    }

    private fun useHiker(hiker: Hiker) {
        original = hiker
        hikers.repository.save(hiker)
    }

    private fun current(): Hiker = assertNotNull(hikers.repository.find(original.id))

    private fun updateProfile() {
        result = runCatching { useCase.updateHikerProfile(profileQuery) }
    }

    private fun updateMembership(status: MembershipStatus) {
        result = runCatching { useCase.updateMembershipStatus(UpdateMembershipStatusQuery(original.id, status)) }
    }

    private fun approveOrganizer() {
        result = runCatching { useCase.approveOrganizer(ApproveOrganizerQuery(original.id, certification)) }
    }

    private fun verifySuccess(event: DomainEvent) {
        checkNotNull(result).getOrThrow()
        assertEquals(listOf(event), events)
    }

    private fun verifyRejection() {
        assertIs<DomainRejection>(checkNotNull(result).exceptionOrNull())
        assertSame(original, current())
        assertTrue(events.isEmpty())
    }

    private fun membership(label: String): MembershipStatus = when (label) {
        "active" -> MembershipStatus.ACTIVE
        "expirée" -> MembershipStatus.EXPIRED
        "suspendue" -> MembershipStatus.SUSPENDED
        else -> error(label)
    }
}
