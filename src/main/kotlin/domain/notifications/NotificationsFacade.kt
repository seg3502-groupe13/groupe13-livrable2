package domain.notifications

import domain.hikers.Hiker
import domain.hikes.CLUB_ZONE
import domain.hikes.Hike
import domain.shared.DomainEventEmitter
import java.time.Instant
import java.time.format.DateTimeFormatter

enum class Precipitation { NONE, RAIN, SNOW }

fun interface NotificationDelivery {
    fun send(notification: Notification): Boolean
}

class NotificationsFacade(
    private val repository: NotificationRepository,
    private val factory: NotificationFactory,
    private val delivery: NotificationDelivery,
    private val events: DomainEventEmitter,
) {
    fun signUp(hike: Hike, hiker: Hiker, registrationId: String, waitingListPosition: Int?, now: Instant) {
        if (waitingListPosition == null) {
            notify(NotificationKind.CONFIRMATION, hike, hiker, registrationId, "Inscription confirmée",
                "Votre inscription à ${hike.title} est confirmée.", now)
        } else {
            notify(NotificationKind.WAITLIST, hike, hiker, registrationId, "Liste d'attente",
                "Vous êtes en position $waitingListPosition sur la liste d'attente de ${hike.title}.", now)
        }
    }

    fun promotion(hike: Hike, hiker: Hiker, registrationId: String, now: Instant) {
        notify(NotificationKind.PROMOTION, hike, hiker, registrationId, "Place confirmée",
            "Une place s'est libérée pour ${hike.title}. Votre inscription est confirmée.", now)
    }

    fun cancellation(hike: Hike, hiker: Hiker, registrationId: String, reason: String, now: Instant) {
        notify(NotificationKind.HIKE_CANCELLATION, hike, hiker, registrationId, "Randonnée annulée",
            "La randonnée ${hike.title} est annulée. Motif : $reason", now)
    }

    fun reminder(hike: Hike, hiker: Hiker, precipitation: Precipitation?, now: Instant) {
        val start = hike.startAt.atZone(CLUB_ZONE)
        val warning = when (precipitation) {
            Precipitation.RAIN -> "\nAvertissement météo : pluie prévue."
            Precipitation.SNOW -> "\nAvertissement météo : neige prévue."
            else -> ""
        }
        val body = "${hike.title} débute le ${start.toLocalDate()} à ${start.format(DateTimeFormatter.ofPattern("HH:mm"))} " +
            "(heure d'Ottawa-Gatineau). Sentier : ${hike.trailName}. Point de départ : ${hike.meetingPoint}.$warning"
        notify(NotificationKind.REMINDER, hike, hiker, null, "Rappel de randonnée", body, now)
    }

    @Synchronized
    fun retryPendingNotices(now: Instant) {
        repository.pending()
            .filter { it.key.kind != NotificationKind.REMINDER }
            .forEach { deliver(it, now) }
    }

    @Synchronized
    private fun notify(
        kind: NotificationKind,
        hike: Hike,
        hiker: Hiker,
        registrationId: String?,
        subject: String,
        body: String,
        now: Instant,
    ) {
        val key = NotificationKey(kind, hike.id, hiker.id, registrationId)
        val notification = repository.find(key) ?: factory.create(key, MessageContent(hiker.email, subject, body))
            .also {
                repository.save(it)
                events.emit(NotificationQueued(it.id, now))
            }
        deliver(notification, now)
    }

    private fun deliver(notification: Notification, now: Instant) {
        if (notification.status == DeliveryStatus.PENDING && delivery.send(notification)) {
            repository.save(notification.copy(status = DeliveryStatus.SENT))
            events.emit(NotificationSent(notification.id, now))
        }
    }
}
