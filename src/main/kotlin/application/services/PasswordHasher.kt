package application.services

import domain.identity.PasswordCredential

/** Produces a salted password verifier using a password hashing algorithm. */
fun interface PasswordHasher {
    fun hash(password: String): PasswordCredential
}
