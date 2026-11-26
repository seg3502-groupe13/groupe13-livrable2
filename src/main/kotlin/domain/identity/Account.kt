package domain.identity

import domain.shared.DomainEvent
import domain.shared.DomainRejection
import java.time.Instant
import java.util.Locale

@ConsistentCopyVisibility
data class EmailAddress private constructor(val value: String) {
    companion object {
        fun from(input: String): EmailAddress {
            val normalized = input.trim().lowercase(Locale.ROOT)
            if (!normalized.matches(Regex("[^@\\s]+@[^@\\s]+\\.[^@\\s]+"))) {
                throw DomainRejection("Le courriel est invalide.")
            }
            return EmailAddress(normalized)
        }
    }
}

data class PasswordCredential(val encoded: String) {
    override fun toString(): String = "PasswordCredential([masqué])"
}

class Account(val id: String, val email: EmailAddress, val credential: PasswordCredential)

data class SessionAccount(val accountId: String, val isAdministrator: Boolean = false)

fun interface AccountFactory {
    fun create(email: EmailAddress, credential: PasswordCredential): Account
}

interface AccountRepository {
    fun findByEmail(email: EmailAddress): Account?
    fun save(account: Account)
}

data class AccountRegistered(val accountId: String, override val occurredAt: Instant) : DomainEvent
