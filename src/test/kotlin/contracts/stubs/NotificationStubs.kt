package contracts.stubs

import application.services.EmailService
import domain.notifications.DeliveryStatus
import domain.notifications.Notification
import domain.notifications.NotificationFactory
import domain.notifications.NotificationKey
import domain.notifications.NotificationRepository
import domain.notifications.NotificationsFacade
import domain.shared.DomainEventEmitter

class NotificationStubs(events: DomainEventEmitter) {
    private val repository = NotificationStore()
    private var nextId = 1
    private val accepted = mutableListOf<String>()
    var unavailable = false
    val messages: List<Notification> get() = repository.all()
    val delivered: List<String> get() = accepted.toList()

    val facade = NotificationsFacade(
        repository,
        NotificationFactory { key, content -> Notification("notification-${nextId++}", key, content) },
        EmailService { notification ->
            if (unavailable) {
                false
            } else {
                accepted.add(notification.content.recipientEmail)
                true
            }
        },
        events,
    )

    private class NotificationStore : NotificationRepository {
        private val records = linkedMapOf<NotificationKey, Notification>()
        override fun find(key: NotificationKey): Notification? = records[key]
        override fun pending(): List<Notification> = records.values.filter { it.status == DeliveryStatus.PENDING }
        override fun save(notification: Notification) { records[notification.key] = notification }
        fun all(): List<Notification> = records.values.toList()
    }
}
