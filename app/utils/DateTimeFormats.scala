/*
 * Copyright 2026 HM Revenue & Customs
 *
 * Licensed under the Apache License, Version 2.0 (the "License");
 * you may not use this file except in compliance with the License.
 * You may obtain a copy of the License at
 *
 *     http://www.apache.org/licenses/LICENSE-2.0
 *
 * Unless required by applicable law or agreed to in writing, software
 * distributed under the License is distributed on an "AS IS" BASIS,
 * WITHOUT WARRANTIES OR CONDITIONS OF ANY KIND, either express or implied.
 * See the License for the specific language governing permissions and
 * limitations under the License.
 */

package utils

import play.api.i18n.Lang

import java.time.format.DateTimeFormatter
import java.time.{LocalDateTime, ZoneId, ZoneOffset, ZonedDateTime}

object DateTimeFormats {

  private val dateTimeFormatter                = DateTimeFormatter.ofPattern("d MMMM yyyy")
  private val timeFormatter: DateTimeFormatter = DateTimeFormatter.ofPattern("h:mma")

  private val localisedDateTimeFormatters = Map(
    "en" -> dateTimeFormatter
  )

  def dateTimeFormat()(implicit lang: Lang): DateTimeFormatter =
    localisedDateTimeFormatters.getOrElse(lang.code, dateTimeFormatter)

  private val cardSummaryTimeSentFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("'Sent' d MMMM yyyy 'at' h:mma")

  private val voidTimeSubmittedFormat: DateTimeFormatter =
    DateTimeFormatter.ofPattern("'on' d MMMM yyyy 'at' h:mma")

  extension (t: LocalDateTime)

    private def utcToBritshTime(ldt: LocalDateTime): ZonedDateTime =
      val zone = ZoneId.of("Europe/London")
      t.atZone(ZoneOffset.UTC).withZoneSameInstant(zone)

    def formatTimeSent: String =
      cardSummaryTimeSentFormat
        .format(utcToBritshTime(t))
        .replace("AM", "am")
        .replace("PM", "pm")

    def formatTimeVoidSubmitted: String =
      voidTimeSubmittedFormat
        .format(utcToBritshTime(t))
        .replace("AM", "am")
        .replace("PM", "pm")

  private val reportSentSubmittedFormat = DateTimeFormatter.ofPattern("'on' d MMMM yyyy 'at' h:mma")

  def formatReportSentSubmitted(localDateTime: LocalDateTime): String = {
    val formatted = reportSentSubmittedFormat.format(localDateTime)
    val timeStart = formatted.lastIndexOf(" at ") + " at ".length
    formatted.substring(0, timeStart) + formatMidnightAndMidday(localDateTime)
  }

  private def formatMidnightAndMidday(localDateTime: LocalDateTime): String = {
    val result = localDateTime.format(timeFormatter).toLowerCase()
    if (result.equalsIgnoreCase("12:00am")) {
      "midnight"
    } else if (result.equalsIgnoreCase("12:00pm")) {
      "midday"
    } else {
      result
    }
  }
}
