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
import models.ServiceErrors.NoFiDetailFound
import models.manual.ConversationId
import models.manual.xml.{FiDetailsNotFound, XmlProcessingError}
import models.{ReportId, UserAnswers}
import play.api.Logging
import uk.gov.hmrc.http.HeaderCarrier
import utils.manual.MessageRefIdGenerator

import java.util.UUID
import scala.concurrent.{ExecutionContext, Future}

class SubmissionService @Inject() (createXmlReportPayloadService: CreateXmlReportPayloadService, xmlService: XmlService, viewFIService: ViewFIService)
    extends Logging {

  def submit(userAnswers: UserAnswers, reportId: ReportId, subscriptionId: String)(using ec: ExecutionContext, hc: HeaderCarrier): Future[ConversationId] = {
    val fiId         = reportId.fiId
    val messageRefId = MessageRefIdGenerator.generate(reportId.reportingYear, reportId.fiId)
    viewFIService.getFIDetail(subscriptionId, fiId).flatMap {
      fiDetail =>
        (for {
          payload    <- createXmlReportPayloadService.createXmlReportPayload(messageRefId.value, userAnswers, fiDetail, reportId)
          xmlPayLoad <- xmlService.createXml(payload, reportId)
        } yield xmlPayLoad) match {
          case Left(error) =>
            logger.error(error.message)
            Future.failed(XmlProcessingError(error.message))
          case Right(xmlElems) =>
            Future.successful(ConversationId(UUID.randomUUID().toString))
        }
    }
  }
}
