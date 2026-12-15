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

package services

import com.google.inject.Inject
import connectors.SubmissionConnector
import models.ServiceErrors.Downstream_Error
import models.manual.ConversationId
import models.manual.xml.{XmlProcessingError, XmlRegime, XmlReportType}
import models.requests.*
import models.requests.MessageType.{CRS, FATCA}
import models.{ReportId, SubmissionsConstants, UserAnswers}
import play.api.Logging
import uk.gov.hmrc.http.HeaderCarrier
import utils.manual.MessageRefIdGenerator

import java.time.LocalDate
import scala.concurrent.{ExecutionContext, Future}

class SubmissionService @Inject() (submissionConnector: SubmissionConnector,
                                   createXmlReportPayloadService: CreateXmlReportPayloadService,
                                   xmlService: XmlService,
                                   viewFIService: ViewFIService
) extends Logging {

  def submit(userAnswers: UserAnswers, reportId: ReportId, subscriptionId: String)(using ec: ExecutionContext, hc: HeaderCarrier): Future[ConversationId] = {
    val fiId         = reportId.fiId
    val messageRefId = MessageRefIdGenerator.generate(reportId.reportingYear, reportId.fiId)
    viewFIService.getFIDetail(subscriptionId, fiId).flatMap {
      fiDetail =>
        (for {
          payload <- createXmlReportPayloadService.createXmlReportPayload(messageRefId.value, userAnswers, fiDetail, reportId)
          xml     <- xmlService.createXml(payload, reportId)
        } yield (payload, xml)) match {
          case Left(error) =>
            logger.error(error.message)
            Future.failed(XmlProcessingError(error.message))
          case Right((payload, xml)) =>
            val submissionRequest = SubmissionRequest(
              messageRefId = messageRefId,
              reportingEntityName = Some(fiDetail.FIName),
              reportingPeriod = LocalDate.of(reportId.reportingYear, 12, 31),
              messageType = messageTypeOf(reportId),
              reportType = reportTypeOf(payload.xmlRegime, payload.reportType),
              sendingCompanyIn = reportId.fiId,
              payload = xml.toString
            )
            submissionConnector
              .submit(submissionRequest)
              .map(_.conversationId)
              .recoverWith {
                case error =>
                  logger.error(s"Submission failed for $messageRefId: ${error.getMessage}", error)
                  Future.failed(Downstream_Error)
              }
        }
    }
  }

  private def messageTypeOf(reportId: ReportId): MessageType =
    if reportId.regime == SubmissionsConstants.CRS then CRS else FATCA

  private def reportTypeOf(regime: XmlRegime, reportType: XmlReportType): ReportType =
    (regime, reportType) match {
      case (XmlRegime.XML_CRS, XmlReportType.NewInformation)   => CRSReportType.NewInformation
      case (XmlRegime.XML_CRS, XmlReportType.NilReport)        => CRSReportType.NilReport
      case (XmlRegime.XML_FATCA, XmlReportType.NewInformation) => FATCAReportType.NewInformation
      case (XmlRegime.XML_FATCA, XmlReportType.NilReport)      => FATCAReportType.NilReport
    }
}
