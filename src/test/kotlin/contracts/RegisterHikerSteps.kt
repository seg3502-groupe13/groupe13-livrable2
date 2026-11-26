package contracts

import application.dtos.queries.AddressQuery
import application.dtos.queries.EmergencyContactQuery
import application.dtos.queries.LiabilityWaiverQuery
import application.dtos.queries.PersonalProfileQuery
import application.dtos.queries.RegisterHikerQuery
import application.services.PasswordHasher
import application.usecases.implementation.RegisterHikerImplementation
import domain.hikers.HikerRegistered
import domain.hikers.MembershipStatus
import domain.hikers.SkillLevel
import domain.identity.Account
import domain.identity.AccountFactory
import domain.identity.AccountRegistered
import domain.identity.AccountRepository
import domain.identity.EmailAddress
import domain.identity.IdentityFacade
import domain.identity.PasswordCredential
import domain.shared.DomainEvent
import domain.shared.DomainEventEmitter
import domain.shared.DomainRejection
import io.cucumber.java8.En
import java.security.SecureRandom
import java.time.Clock
import java.time.Instant
import java.time.LocalDate
import java.time.ZoneId
import java.util.Base64
import javax.crypto.SecretKeyFactory
import javax.crypto.spec.PBEKeySpec
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue

class RegisterHikerSteps : En {
    private val instant = Instant.parse("2026-10-10T12:00:00Z")
    private val clock = Clock.fixed(instant, ZoneId.of("America/Toronto"))
    private val events = mutableListOf<DomainEvent>()
    private val eventEmitter = DomainEventEmitter { events.add(it) }
    private val hikers = TestHikers(events = eventEmitter)
    private val accounts = TestAccountRepository()
    private var accountNumber = 0
    private val identity = IdentityFacade(
        accounts,
        AccountFactory { email, credential -> Account("compte-${++accountNumber}", email, credential) },
        eventEmitter,
    )
    private val passwords = TestPasswordHasher()
    private val useCase = RegisterHikerImplementation(identity, hikers.facade, passwords, clock)

    private var query = registrationRequest()
    private var result: Result<String>? = null
    private var existingAccount: Account? = null

    init {
        Given("un visiteur majeur avec un code d'invitation valide fourni par le club") {
            assertTrue(query.dateOfBirth.plusYears(18) <= LocalDate.now(clock))
            assertEquals("CAIRN-INVITATION", query.invitationCode)
        }
        Given("un courriel unique, un mot de passe et toutes les informations personnelles requises") {
            assertNull(accounts.findByEmail(EmailAddress.from(query.email)))
            assertTrue(query.password.isNotBlank())
        }
        Given("sa décharge de responsabilité acceptée") {
            query = query.copy(liabilityWaiver = LiabilityWaiverQuery(true))
        }
        Given("un visiteur de moins de 18 ans avec un code valide et des informations complètes") {
            query = query.copy(dateOfBirth = LocalDate.parse("2010-06-12"))
        }
        Given("la décharge acceptée par son tuteur légal {string}") { name: String ->
            query = query.copy(liabilityWaiver = LiabilityWaiverQuery(true, name))
        }
        Given("une demande d'enregistrement avec {string}") { problem: String ->
            query = when (problem) {
                "code d'invitation invalide" -> query.copy(invitationCode = "INCONNU")
                "courriel déjà utilisé" -> {
                    val account = Account("existant", EmailAddress.from("adele@example.test"), passwords.hash("autre"))
                    accounts.save(account)
                    existingAccount = account
                    query.copy(email = " ADELE@example.test ")
                }
                "informations obligatoires manquantes" -> query.copy(profile = query.profile.copy(phone = " "))
                else -> error(problem)
            }
        }
        Given("une demande autrement valide avec {string}") { problem: String ->
            query = when (problem) {
                "décharge non acceptée" -> query.copy(liabilityWaiver = LiabilityWaiverQuery(false))
                "randonneur mineur sans nom de tuteur légal" ->
                    query.copy(dateOfBirth = LocalDate.parse("2010-06-12"))
                else -> error(problem)
            }
        }

        When("il invoque registerHiker") { invokeCommand() }
        When("le visiteur invoque registerHiker") { invokeCommand() }

        Then("un compte et un profil avec une adhésion active sont enregistrés de façon sécurisée") {
            verifyRegistration()
        }
        Then("un identifiant de randonneur est retourné") {
            val id = successfulId()
            assertTrue(id.isNotBlank())
            assertEquals(id, hikers.repository.all().single().id)
            assertEquals(id, accounts.all().single().id)
        }
        Then("son compte est créé avec une adhésion active") { verifyRegistration() }
        Then("le nom du tuteur et l'acceptation de la décharge sont conservés") {
            val waiver = assertNotNull(hikers.repository.find(successfulId())).waiver
            assertEquals("Camille Roy", waiver.legalGuardianName)
            assertEquals(instant, waiver.acceptedAt)
        }
        Then("une erreur est retournée sans création de compte") { verifyRejection() }
        Then("l'enregistrement est refusé sans création de compte") { verifyRejection() }
    }

    private fun invokeCommand() {
        result = runCatching { useCase.registerHiker(query) }
    }

    private fun successfulId(): String = checkNotNull(result).getOrThrow()

    private fun verifyRegistration() {
        val id = successfulId()
        val hiker = assertNotNull(hikers.repository.find(id))
        val account = assertNotNull(accounts.findByEmail(EmailAddress.from(query.email)))
        assertEquals(id, account.id)
        assertEquals(account.email.value, hiker.email)
        assertEquals(query.dateOfBirth, hiker.dateOfBirth)
        assertEquals(query.profile.firstName, hiker.profile.firstName)
        assertEquals(query.profile.lastName, hiker.profile.lastName)
        assertEquals(query.profile.phone, hiker.profile.phone)
        assertEquals(query.profile.address.street, hiker.profile.address.street)
        assertEquals(query.profile.emergencyContact.name, hiker.profile.emergencyContact.name)
        assertEquals(query.profile.skillLevel, hiker.skillLevel)
        assertEquals(MembershipStatus.ACTIVE, hiker.membershipStatus)
        assertFalse(account.credential.encoded.contains(query.password))
        assertTrue(passwords.verifies(query.password, account.credential))
        assertEquals(
            listOf<DomainEvent>(AccountRegistered(id, instant), HikerRegistered(id, instant)),
            events,
        )
    }

    private fun verifyRejection() {
        assertIs<DomainRejection>(checkNotNull(result).exceptionOrNull())
        assertEquals(listOfNotNull(existingAccount), accounts.all())
        assertTrue(hikers.repository.all().isEmpty())
        assertTrue(events.isEmpty())
    }
}

private class TestAccountRepository : AccountRepository {
    private val accounts = linkedMapOf<EmailAddress, Account>()

    override fun findByEmail(email: EmailAddress): Account? = accounts[email]
    override fun save(account: Account) {
        check(accounts.putIfAbsent(account.email, account) == null) { "Duplicate account in repository stub" }
    }

    fun all(): List<Account> = accounts.values.toList()
}

private class TestPasswordHasher : PasswordHasher {
    private val random = SecureRandom()
    private val encoder = Base64.getEncoder()
    private val decoder = Base64.getDecoder()

    override fun hash(password: String): PasswordCredential {
        val salt = ByteArray(16).also(random::nextBytes)
        return PasswordCredential("${encoder.encodeToString(salt)}:${derive(password, salt)}")
    }

    fun verifies(password: String, credential: PasswordCredential): Boolean {
        val (salt, hash) = credential.encoded.split(":", limit = 2)
        return derive(password, decoder.decode(salt)) == hash
    }

    private fun derive(password: String, salt: ByteArray): String {
        val specification = PBEKeySpec(password.toCharArray(), salt, 600_000, 256)
        try {
            val secret = SecretKeyFactory.getInstance("PBKDF2WithHmacSHA256").generateSecret(specification)
            return encoder.encodeToString(secret.encoded)
        } finally {
            specification.clearPassword()
        }
    }
}

private fun registrationRequest() = RegisterHikerQuery(
    "CAIRN-INVITATION",
    "adele@example.test",
    "Mot-de-passe-de-scenario",
    LocalDate.parse("1992-07-15"),
    PersonalProfileQuery(
        "Adèle",
        "Roy",
        "6135550123",
        AddressQuery("10 rue Principale", "Ottawa", "ON", "K1A 0B1", "Canada"),
        EmergencyContactQuery("Camille Roy", "6135550124"),
        SkillLevel.INTERMEDIATE,
    ),
    LiabilityWaiverQuery(true),
)
