package com.attbot.domain.model

/** How the user tracks attendance for a semester. */
enum class TrackingMode {
    /** One tap marks a whole day. Internally one day == one canonical period unit. */
    DAY_WISE,

    /** Attendance is tracked as periods; supports partial days. */
    PERIOD_WISE,
}
