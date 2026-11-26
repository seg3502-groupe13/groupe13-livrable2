package application.usecases.implementation

import application.dtos.queries.SendHikeReminderQuery
import application.services.WeatherService
import application.usecases.SendHikeReminder
import domain.hikers.HikersFacade
import domain.hikes.HikeStatus
import domain.hikes.HikesFacade
import domain.notifications.NotificationsFacade
import domain.registrations.RegistrationsFacade
import domain.shared.DomainRejection
import java.time.Clock
import java.time.Duration

class SendHikeReminderImplementation(
    private val hikes: HikesFacade,
    private val registrations: RegistrationsFacade,
    private val hikers: HikersFacade,
    private val weather: WeatherService,
    private val notifications: NotificationsFacade,
    private val clock: Clock,
) : SendHikeReminder {
    override fun sendHikeReminder(query: SendHikeReminderQuery) {
        hikes.withHike(query.hikeId) { hike ->
            val now = clock.instant()
            val dueAt = hike.startAt.minus(Duration.ofHours(24))
            if (hike.status == HikeStatus.CANCELLED || now.isBefore(dueAt) || !now.isBefore(hike.startAt)) {
                return@withHike
            }
            val recipients = registrations.confirmed(hike.id).map { registration ->
                hikers.find(registration.hikerId)
                    ?: throw DomainRejection("Randonneur introuvable pour l'inscription ${registration.id}.")
            }
            if (recipients.isEmpty()) return@withHike
            val forecast = weather.forecast(hike.meetingPoint, hike.startAt)
            recipients.forEach { hiker -> notifications.reminder(hike, hiker, forecast, now) }
        }
    }
}
