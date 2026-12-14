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

package controllers.manual.sponsor

import controllers.actions.*
import forms.manual.sponsor.UKPostcodeFormProvider
import models.{Mode, ReportId}
import navigation.ManualSubmissionNavigator
import pages.manual.sponsor.{AddressLookupPage, UKPostcodePage}
import play.api.data.{Form, FormError}
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import services.AddressPickerService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.manual.sponsor.UKPostcodeView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class UKPostcodeController @Inject() (
  override val messagesApi: MessagesApi,
  addressPickerService: AddressPickerService,
  navigator: ManualSubmissionNavigator,
  actions: Actions,
  formProvider: UKPostcodeFormProvider,
  val controllerComponents: MessagesControllerComponents,
  view: UKPostcodeView
)(implicit ec: ExecutionContext)
    extends FrontendBaseController
    with I18nSupport {

  val form: Form[String] = formProvider()

  def onPageLoad(mode: Mode): Action[AnyContent] = actions.withReportIdRequiredAndSponsorNameRequired() {
    implicit request =>
      implicit val reportId: ReportId = request.reportId

      val preparedForm = request.userAnswers.get(UKPostcodePage()) match {
        case None        => form
        case Some(value) => form.fill(value)
      }

      Ok(view(preparedForm, mode, request.sponsorName))
  }

  def onSubmit(mode: Mode): Action[AnyContent] = actions.withReportIdRequiredAndSponsorNameRequired().async {
    implicit request =>
      implicit val reportId: ReportId = request.reportId
      val formReturned                = form.bindFromRequest()

      formReturned.fold(
        formWithErrors => Future.successful(BadRequest(view(formWithErrors, mode, request.sponsorName))),
        postcode =>
          val page = UKPostcodePage()
          addressPickerService.savePostcode(request.userAnswers, page, AddressLookupPage(), postcode).map {
            case Some(answers) => Redirect(navigator.nextPage(page, mode, answers))
            case None =>
              val formError = formReturned.withError(FormError("value", List("uKPostcode.error.notfound")))
              BadRequest(view(formError, mode, request.sponsorName))
          }
      )
  }
}
