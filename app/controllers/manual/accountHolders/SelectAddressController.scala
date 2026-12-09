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
import forms.manual.accountHolders.SelectAddressFormProvider
import models.{Mode, ReportId}
import navigation.ManualSubmissionNavigator
import pages.manual.accountHolders.{AddressLookupForAccountHolderPage, SelectAddressPage, UkPostCodeForAccountHolderPage}
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import services.AddressPickerService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.manual.accountHolders.SelectAddressView

import javax.inject.Inject

class SelectAddressController @Inject() (
  override val messagesApi: MessagesApi,
  addressPickerService: AddressPickerService,
  navigator: ManualSubmissionNavigator,
  actions: Actions,
  formProvider: SelectAddressFormProvider,
  val controllerComponents: MessagesControllerComponents,
  view: SelectAddressView
) extends FrontendBaseController
    with I18nSupport {

  def onPageLoad(mode: Mode): Action[AnyContent] =
    actions.withReportIdRequiredAndAccountHolderIdRequiredAndAccountHolderNameRequired().async {
      implicit request =>
        implicit val reportId: ReportId = request.reportId
        val selected                    = SelectAddressPage(request.accountHolderId, reportId)

        addressPickerService.show(
          request.userAnswers,
          UkPostCodeForAccountHolderPage(request.accountHolderId, reportId),
          AddressLookupForAccountHolderPage(request.accountHolderId, reportId),
          selected,
          formProvider()
        )(
          (boundForm, options) => view(boundForm, mode, request.accountHolderName, options)
        )
    }

  def onSubmit(mode: Mode): Action[AnyContent] =
    actions.withReportIdRequiredAndAccountHolderIdRequiredAndAccountHolderNameRequired().async {
      implicit request =>
        implicit val reportId: ReportId = request.reportId
        val selected                    = SelectAddressPage(request.accountHolderId, reportId)

        addressPickerService.submit(
          request.userAnswers,
          UkPostCodeForAccountHolderPage(request.accountHolderId, reportId),
          AddressLookupForAccountHolderPage(request.accountHolderId, reportId),
          selected,
          formProvider().bindFromRequest()
        )(
          (boundForm, options) => view(boundForm, mode, request.accountHolderName, options),
          answers => navigator.nextPage(selected, mode, answers)
        )
    }
}
