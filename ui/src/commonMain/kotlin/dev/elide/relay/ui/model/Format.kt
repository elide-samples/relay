package dev.elide.relay.ui.model

import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes

/** Compact age such as "now", "4 min", "2 h" or "3 d". Negative ages count as "now". */
fun timeAgo(age: Duration): String =
  when {
    age < 1.minutes -> "now"
    age < 1.hours -> "${age.inWholeMinutes} min"
    age < 1.days -> "${age.inWholeHours} h"
    else -> "${age.inWholeDays} d"
  }
