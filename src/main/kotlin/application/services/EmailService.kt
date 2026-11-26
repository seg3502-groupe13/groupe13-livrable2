package application.services

import domain.notifications.Notification
import domain.notifications.NotificationDelivery

fun interface EmailService : NotificationDelivery {
    /** Returns false when the provider cannot accept the message. The notification ID is the delivery key. */
    override fun send(notification: Notification): Boolean
}
