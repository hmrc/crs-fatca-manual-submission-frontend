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
import forms.manual.sponsor.WhatIsAddressForSponsorFormProvider
import models.{Mode, ReportId}
import navigation.ManualSubmissionNavigator
import pages.manual.sponsor.{AddressLookupPage, UKPostcodePage, WhatIsAddressForSponsorPage}
import play.api.i18n.{I18nSupport, MessagesApi}
import play.api.mvc.{Action, AnyContent, MessagesControllerComponents}
import services.AddressPickerService
import uk.gov.hmrc.play.bootstrap.frontend.controller.FrontendBaseController
import views.html.manual.sponsor.WhatIsAddressForSponsorView

import javax.inject.Inject

class WhatIsAddressForSponsorController @Inject() (
  override val messagesApi: MessagesApi,
  picker: AddressPickerService,
  navigator: ManualSubmissionNavigator,
  actions: Actions,
  formProvider: WhatIsAddressForSponsorFormProvider,
  val controllerComponents: MessagesControllerComponents,
  view: WhatIsAddressForSponsorView
) extends FrontendBaseController
    with I18nSupport {

  def onPageLoad(mode: Mode): Action[AnyContent] =
    actions.withReportIdRequiredAndSponsorNameRequired().async {
      implicit request =>
        implicit val reportId: ReportId = request.reportId
        val selected                    = WhatIsAddressForSponsorPage()

        picker.show(
          request.userAnswers,
          UKPostcodePage(),
          AddressLookupPage(),
          selected,
          formProvider()
        )(
          (boundForm, options) => view(boundForm, mode, request.sponsorName, options)
        )
    }

  def onSubmit(mode: Mode): Action[AnyContent] =
    actions.withReportIdRequiredAndSponsorNameRequired().async {
      implicit request =>
        implicit val reportId: ReportId = request.reportId
        val selected                    = WhatIsAddressForSponsorPage()

        picker.submit(
          request.userAnswers,
          UKPostcodePage(),
          AddressLookupPage(),
          selected,
          formProvider().bindFromRequest()
        )(
          (boundForm, options) => view(boundForm, mode, request.sponsorName, options),
          answers => navigator.nextPage(selected, mode, answers)
        )
    }
}
