package domain.notifications

import domain.shared.DomainEvent
import java.time.Instant

enum class NotificationKind { CONFIRMATION, WAITLIST, PROMOTION, HIKE_CANCELLATION, REMINDER }

enum class DeliveryStatus { PENDING, SENT }

data class NotificationKey(
    val kind: NotificationKind,
    val hikeId: String,
    val hikerId: String,
    val registrationId: String?,
)

data class MessageContent(val recipientEmail: String, val subject: String, val body: String)

data class Notification(
    val id: String,
    val key: NotificationKey,
    val content: MessageContent,
    val status: DeliveryStatus = DeliveryStatus.PENDING,
) {
    val recipientEmail: String get() = content.recipientEmail
    val subject: String get() = content.subject
    val body: String get() = content.body
}

fun interface NotificationFactory {
    fun create(key: NotificationKey, content: MessageContent): Notification
}

interface NotificationRepository {
    fun find(key: NotificationKey): Notification?
    fun pending(): List<Notification>
    fun save(notification: Notification)
}

data class NotificationQueued(val notificationId: String, override val occurredAt: Instant) : DomainEvent

data class NotificationSent(val notificationId: String, override val occurredAt: Instant) : DomainEvent
