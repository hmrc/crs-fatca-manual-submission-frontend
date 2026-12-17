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

package controllers

import connectors.FileDetailsConnector
import controllers.actions.*
import models.manual.ConversationId
import models.{ReportId, UserAnswers}
import pages.manual.ConversationIdPage
import play.api.i18n.Lang.logger
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import services.{ConfirmationEmailRecipientsService, ViewFIService}
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.SummaryList
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import viewmodels.manual.ReportSentViewModel
import views.html.ReportSentView

import java.time.{LocalDate, ZoneId}
import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class ReportSentController @Inject() (
  override val messagesApi: MessagesApi,
  actions: Actions,
  val controllerComponents: MessagesControllerComponents,
  view: ReportSentView,
  connector: FileDetailsConnector,
  viewFIService: ViewFIService,
  emailRecService: ConfirmationEmailRecipientsService
)(implicit ec: ExecutionContext)
    extends FrontendBaseController
    with I18nSupport {

  def onPageLoad(): Action[AnyContent] = actions.withReportIdRequired().async {
    implicit request =>
      getConversationId(request.reportId, request.userAnswers) match {
        case None =>
          logger.error(s"No conversation ID found for report ${request.reportId}")
          Future.successful(Redirect(routes.JourneyRecoveryController.onPageLoad()))

        case Some(convId) =>
          for {
            submittedFileDetails <- connector.getFileDetails(convId)
            fiDetail             <- viewFIService.getFIDetail(request.fatcaId, submittedFileDetails.sendingCompanyIn)
            emailees             <- emailRecService.getEmailRecipients(submittedFileDetails.sendingCompanyIn, request.fatcaId)
          } yield {
            val reportingYear: Int = submittedFileDetails.reportingPeriod.getYear
            val showElectionsContent: Boolean =
              !submittedFileDetails.electionSubmitted.contains(true) && isReportingYearValid(reportingYear)
            val fileSummary: SummaryList =
              ReportSentViewModel.getSummaryRows(fiDetail, submittedFileDetails)
            val emailContent: String =
              ReportSentViewModel.getEmailConfirmationMessage(
                isFiUser = fiDetail.IsFIUser,
                emailRecipients = emailees
              )

            Ok(
              view(
                fileSummary,
                emailContent,
                showElectionsContent = showElectionsContent,
                reportingYear = reportingYear,
                fiId = submittedFileDetails.sendingCompanyIn,
                fiName = fiDetail.FIName
              )
            )
          }
      }
  }

  private def isReportingYearValid(reportingYear: Int): Boolean = {
    val currentYear = LocalDate.now(ZoneId.of("Europe/London")).getYear
    reportingYear >= (currentYear - 12) && reportingYear <= currentYear
  }

  private def getConversationId(reportId: ReportId, ua: UserAnswers): Option[ConversationId] =
    ua.get(ConversationIdPage(reportId))
}
