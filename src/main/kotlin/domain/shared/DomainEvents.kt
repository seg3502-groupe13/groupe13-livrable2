package domain.shared

import java.time.Instant

interface DomainEvent {
    val occurredAt: Instant
}

fun interface DomainEventEmitter {
    fun emit(event: DomainEvent)
}

class DomainRejection(message: String) : RuntimeException(message)
