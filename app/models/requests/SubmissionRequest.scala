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

package models.requests

import models.manual.MessageRefId
import models.requests.MessageType.{CRS, FATCA}
import play.api.libs.json.*

import java.time.*

case class SubmissionRequest(
  messageRefId: MessageRefId,
  reportingEntityName: Option[String],
  reportingPeriod: LocalDate,
  messageType: MessageType,
  reportType: ReportType,
  sendingCompanyIn: String,
  payload: String
)

object SubmissionRequest {

  private def formatWithDates(using Format[LocalDate]): OFormat[SubmissionRequest] = {
    given reads: Reads[SubmissionRequest] = Reads {
      json =>
        for {
          messageRefId        <- (json \ "messageRefId").validate[MessageRefId]
          reportingEntityName <- (json \ "reportingEntityName").validateOpt[String]
          reportingPeriod     <- (json \ "reportingPeriod").validate[LocalDate]
          messageType         <- (json \ "messageType").validate[MessageType]
          sendingCompanyIn    <- (json \ "sendingCompanyIn").validate[String]
          payload             <- (json \ "payload").validate[String]
          reportType          <- (json \ "reportType").validate[String]
          reportTypeValue <- messageType match {
            case CRS   => summon[Reads[CRSReportType]].reads(JsString(reportType))
            case FATCA => summon[Reads[FATCAReportType]].reads(JsString(reportType))
          }
        } yield SubmissionRequest(
          messageRefId = messageRefId,
          reportingEntityName = reportingEntityName,
          reportingPeriod = reportingPeriod,
          messageType = messageType,
          reportType = reportTypeValue,
          sendingCompanyIn = sendingCompanyIn,
          payload = payload
        )
    }

    given writes: OWrites[SubmissionRequest] = OWrites {
      request =>
        Json.obj(
          "messageRefId"        -> request.messageRefId,
          "reportingEntityName" -> request.reportingEntityName,
          "reportingPeriod"     -> request.reportingPeriod,
          "messageType"         -> request.messageType,
          "reportType" -> (request.reportType match {
            case crsReportType: CRSReportType     => summon[Writes[CRSReportType]].writes(crsReportType)
            case fatcaReportType: FATCAReportType => summon[Writes[FATCAReportType]].writes(fatcaReportType)
          }),
          "sendingCompanyIn" -> request.sendingCompanyIn,
          "payload"          -> request.payload
        )
    }

    OFormat(reads, writes)
  }

  given format: OFormat[SubmissionRequest] = {

    given Format[LocalDate] = Format(
      Reads.DefaultLocalDateReads,
      Writes.DefaultLocalDateWrites
    )
    formatWithDates
  }
}
