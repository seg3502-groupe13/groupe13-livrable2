package application.services

import domain.notifications.Precipitation
import java.time.Instant

fun interface WeatherService {
    /** A null forecast means the service is unavailable or has no forecast for the supplied time and place. */
    fun forecast(meetingPoint: String, startAt: Instant): Precipitation?
}
