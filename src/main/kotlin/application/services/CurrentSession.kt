package application.services

import domain.identity.SessionAccount

fun interface CurrentSession {
    fun account(): SessionAccount?
}
