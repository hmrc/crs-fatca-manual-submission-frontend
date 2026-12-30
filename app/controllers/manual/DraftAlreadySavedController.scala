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

import connectors.DatabaseConnector
import controllers.actions.*
import forms.manual.DraftAlreadySavedFormProvider
import models.{Mode, ReportId, TypeOfReport}
import navigation.ManualSubmissionNavigator
import pages.{FiDetailsPage, ReportIdPage}
import pages.manual.reportdetails.{CrsOrFatcaPage, ReportingYearPage}
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents, Result}
import repositories.SessionRepository
import services.CheckDraftExistService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.manual.DraftAlreadySavedView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class DraftAlreadySavedController @Inject() (
  override val messagesApi: MessagesApi,
  navigator: ManualSubmissionNavigator,
  identify: IdentifierAction,
  getData: FrontendDataRetrievalAction,
  requireData: DataRequiredAction,
  checkDraftExistService: CheckDraftExistService,
  sessionRepository: SessionRepository,
  formProvider: DraftAlreadySavedFormProvider,
  val controllerComponents: MessagesControllerComponents,
  view: DraftAlreadySavedView
)(implicit ec: ExecutionContext)
    extends FrontendBaseController
    with I18nSupport {

  val form = formProvider()

  def onPageLoad(mode: Mode): Action[AnyContent] = (identify andThen getData andThen requireData) {
    implicit request =>
      (for {
        fiDetail   <- request.userAnswers.get(FiDetailsPage)
        year       <- request.userAnswers.get(ReportingYearPage)
        crsOrFatca <- request.userAnswers.get(CrsOrFatcaPage)
      } yield Ok(view(form, mode, fiDetail.fiName, year, crsOrFatca.toRegime)))
        .getOrElse(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad().url))
  }

  def onSubmit(mode: Mode): Action[AnyContent] = (identify andThen getData andThen requireData).async {
    implicit request =>
      form
        .bindFromRequest()
        .fold(
          formWithErrors =>
            (for {
              fiDetail   <- request.userAnswers.get(FiDetailsPage)
              year       <- request.userAnswers.get(ReportingYearPage)
              crsOrFatca <- request.userAnswers.get(CrsOrFatcaPage)
            } yield Future.successful(BadRequest(view(formWithErrors, mode, fiDetail.fiName, year, crsOrFatca.toRegime))))
              .getOrElse(
                Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad().url))
              ),
          value =>
            val reportId: Option[ReportId] = for {
              fiDetail   <- request.userAnswers.get(FiDetailsPage)
              year       <- request.userAnswers.get(ReportingYearPage)
              crsOrFatca <- request.userAnswers.get(CrsOrFatcaPage)
            } yield ReportId(crsOrFatca.toRegime, year, None, fiDetail.fiId, Some(TypeOfReport.Information))

            reportId match {
              case None =>
                Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad().url))
              case Some(reportId) =>
                for {
                  _ <- if value then checkDraftExistService.removeDraft(reportId) else Future.successful(())
                } yield redirect(value)
            }
        )
  }

  def redirect(deleteDraft: Boolean): Result =
    if deleteDraft then Redirect(controllers.manual.routes.SendAReportController.onPageLoad())
    else Redirect(controllers.manual.routes.SendAReportController.onPageLoad())
}
