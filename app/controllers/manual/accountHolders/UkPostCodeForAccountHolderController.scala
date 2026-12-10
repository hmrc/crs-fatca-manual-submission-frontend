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

package controllers.manual.accountHolders

import controllers.actions.Actions
import forms.manual.accountHolders.UkPostCodeForAccountHolderFormProvider
import models.{Mode, ReportId}
import navigation.ManualSubmissionNavigator
import pages.manual.accountHolders.*
import play.api.data.FormError
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import services.AddressPickerService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.manual.accountHolders.UkPostCodeForAccountHolderView

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class UkPostCodeForAccountHolderController @Inject() (
  override val messagesApi: MessagesApi,
  addressPickerService: AddressPickerService,
  navigator: ManualSubmissionNavigator,
  actions: Actions,
  formProvider: UkPostCodeForAccountHolderFormProvider,
  val controllerComponents: MessagesControllerComponents,
  view: UkPostCodeForAccountHolderView
)(implicit ec: ExecutionContext)
    extends FrontendBaseController
    with I18nSupport {

  val form = formProvider()

  def onPageLoad(mode: Mode): Action[AnyContent] =
    actions.withReportIdRequiredAndAccountHolderIdRequiredAndAccountHolderNameRequired() {
      implicit request =>
        implicit val reportId: ReportId = request.reportId

        val preparedForm =
          request.userAnswers
            .get(UkPostCodeForAccountHolderPage(request.accountHolderId, reportId))
            .fold(form)(form.fill)

        Ok(view(preparedForm, mode, request.accountHolderName))
    }

  def onSubmit(mode: Mode): Action[AnyContent] =
    actions.withReportIdRequiredAndAccountHolderIdRequiredAndAccountHolderNameRequired().async {
      implicit request =>
        implicit val reportId: ReportId = request.reportId
        val formReturned                = form.bindFromRequest()

        formReturned.fold(
          formWithErrors => Future.successful(BadRequest(view(formWithErrors, mode, request.accountHolderName))),
          postcode =>
            val page = UkPostCodeForAccountHolderPage(request.accountHolderId, reportId)
            addressPickerService.savePostcode(request.userAnswers, page, AddressLookupForAccountHolderPage(request.accountHolderId, reportId), postcode).map {
              case Some(answers) => Redirect(navigator.nextPage(page, mode, answers))
              case None =>
                val formError = formReturned.withError(FormError("value", List("uKPostcode.error.notfound")))
                BadRequest(view(formError, mode, request.accountHolderName))
            }
        )
    }
}
