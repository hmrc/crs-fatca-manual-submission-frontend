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

package models

import models.SubmissionsConstants.{FATCA, RegimeType}
import play.api.libs.json.{Json, OFormat}

import java.time.{LocalDateTime, ZoneOffset}

case class ReportId(regime: RegimeType,
                    reportingYear: Int,
                    uploadedTime: Option[LocalDateTime] = None,
                    fiId: String,
                    reportType: TypeOfReport = TypeOfReport.Information
) {

  private def mayBeUploadedTimeStampInKey: Option[String] =
    uploadedTime.map {
      t =>
        t.toInstant(ZoneOffset.UTC).toEpochMilli.toString
    }

  val mongoKey: String =
    mayBeUploadedTimeStampInKey match {
      case Some(ts) =>
        s"${regime.value}-$reportingYear-$ts-$fiId"
      case None =>
        s"${regime.value}-$reportingYear-NONE-$fiId"
    }

  def getChildPrefix(isCrsPrefix: Boolean): String = if regime == FATCA then "sfa" else if isCrsPrefix then "crs" else "cfc"
  val tinLabel: String                             = if regime == FATCA then "TIN" else "IN"
  val parentPrefix: String                         = if regime == FATCA then "ftc" else "crs"

}

object ReportId {
  implicit val format: OFormat[ReportId] = Json.format[ReportId]
}
