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

package controllers.manual.cpso

import controllers.actions.*
import forms.manual.cpso.SelectAddressFormProvider
import models.{Mode, ReportId}
import navigation.ManualSubmissionNavigator
import pages.manual.cpso.{AddressLookupPage, SelectAddressPage, UkPostCodePage}
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import services.AddressPickerService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.manual.cpso.SelectAddressView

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
    actions.withReportIdRequiredAndCPSOIdRequiredAndCPSONameRequired().async {
      implicit request =>
        implicit val reportId: ReportId = request.reportId
        val selected                    = SelectAddressPage(request.cpsoId, reportId)

        addressPickerService.show(
          request.userAnswers,
          UkPostCodePage(request.cpsoId, reportId),
          AddressLookupPage(request.cpsoId, reportId),
          selected,
          formProvider(reportId.regime)
        )(
          (boundForm, options) => view(boundForm, mode, options, request.cpsoName, reportId.regime.value.toLowerCase())
        )
    }

  def onSubmit(mode: Mode): Action[AnyContent] =
    actions.withReportIdRequiredAndCPSOIdRequiredAndCPSONameRequired().async {
      implicit request =>
        implicit val reportId: ReportId = request.reportId
        val selected                    = SelectAddressPage(request.cpsoId, reportId)

        addressPickerService.submit(
          request.userAnswers,
          UkPostCodePage(request.cpsoId, reportId),
          AddressLookupPage(request.cpsoId, reportId),
          selected,
          formProvider(reportId.regime).bindFromRequest()
        )(
          (boundForm, options) => view(boundForm, mode, options, request.cpsoName, reportId.regime.value.toLowerCase()),
          answers => navigator.nextPage(selected, mode, answers)
        )
    }
}
