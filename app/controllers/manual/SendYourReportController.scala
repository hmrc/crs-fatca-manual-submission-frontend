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

package controllers.manual

import connectors.{DatabaseConnector, FileDetailsConnector}
import controllers.Execution.trampoline
import controllers.actions.*
import controllers.routes
import models.fileDetails.{Accepted as FileStatusAccepted, Pending, Rejected, RejectedSDES}
import models.manual.ConversationId
import models.{ReportId, TypeOfReport}
import pages.manual.ConversationIdPage
import play.api.Logging
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.libs.json.Json
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import services.SubmissionService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.manual.SendYourReportView

import javax.inject.Inject
import scala.concurrent.Future

class SendYourReportController @Inject() (
  override val messagesApi: MessagesApi,
  actions: Actions,
  repository: DatabaseConnector,
  service: SubmissionService,
  fileDetailsConnector: FileDetailsConnector,
  val controllerComponents: MessagesControllerComponents,
  view: SendYourReportView
) extends FrontendBaseController
    with I18nSupport
    with Logging {

  def onPageLoad: Action[AnyContent] = actions.withReportIdRequired() {
    implicit request =>
      val isNilReport = request.reportId.reportType.contains(TypeOfReport.NilReport)
      Ok(view(isNilReport))
  }

  def onSubmit(): Action[AnyContent] = actions.withReportIdRequired().async {
    implicit request =>
      implicit val reportId: ReportId = request.reportId
      val userAnswers                 = request.userAnswers

      service
        .submit(userAnswers, reportId, request.fatcaId)
        .flatMap {
          id =>
            for {
              removedUA <- Future.fromTry(userAnswers.removeReport(reportId))
              updatedUA <- Future.fromTry(removedUA.setWithReportId(ConversationIdPage(reportId), id))
              _         <- repository.set(updatedUA)
            } yield Redirect(controllers.routes.ReportSentController.onPageLoad())
        }
        .recover {
          case _ =>
            logger.error(s"Submission failed for Report $reportId")
            InternalServerError
        }
  }

  def getStatus: Action[AnyContent] = actions.withReportIdRequired().async {
    implicit request =>
      request.userAnswers.get(ConversationIdPage(request.reportId)) match {
        case Some(conversationId) =>
          fileDetailsConnector.getStatus(conversationId) flatMap {
            case Some(FileStatusAccepted) =>
              Future.successful(Ok(Json.obj("url" -> routes.ReportSentController.onPageLoad().url)))
            case Some(Pending) =>
              Future.successful(NoContent)
            case Some(Rejected) =>
              logger.error(s"Rejected with business errors for conversation id $conversationId")
              Future.successful(Ok(Json.obj("url" -> routes.JourneyRecoveryController.onPageLoad().url)))
            case Some(RejectedSDES) =>
              logger.error(s"SDES rejected submission for conversation id $conversationId")
              Future.successful(Ok(Json.obj("url" -> routes.JourneyRecoveryController.onPageLoad().url)))
            case _ =>
              logger.error(s"unexpected status returned for conversationId $conversationId")
              Future.successful(Ok(Json.obj("url" -> routes.JourneyRecoveryController.onPageLoad().url)))
          }

        case None =>
          logger.error("ConversationId is empty")
          Future.successful(InternalServerError)
      }
  }
}
