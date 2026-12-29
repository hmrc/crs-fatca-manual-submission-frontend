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

import base.SpecBase
import models.CrsOrFatca.Crs
import models.FiIdentifiers
import models.SubmissionsConstants.CRS
import pages.FiDetailsPage
import pages.manual.reportdetails.{CrsOrFatcaPage, ReportingYearPage}
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import views.html.manual.NilReportAlreadySentView

class NilReportAlreadySentControllerSpec extends SpecBase {

  val fiName     = "Fi Name"
  val fiId       = "fi id"
  val reportYear = 2016
  "NilReportAlreadySent Controller" - {

    val ua = emptyUserAnswers
      .withPage(FiDetailsPage, FiIdentifiers(fiId, fiName))
      .withPage(ReportingYearPage, reportYear)
      .withPage(CrsOrFatcaPage, Crs)

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(maybeUserAnswers = Some(ua)).build()

      running(application) {
        val request = FakeRequest(GET, manual.routes.NilReportAlreadySentController.onPageLoad().url)

        val result = route(application, request).value

        val view = application.injector.instanceOf[NilReportAlreadySentView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(fiName, reportYear, CRS, fiId)(request, messages(application)).toString
      }
    }

    "must go to journey recovery when useranswers is empty" in {
      val application = applicationBuilder(maybeUserAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, manual.routes.NilReportAlreadySentController.onPageLoad().url)

        val result = route(application, request).value

        val view = application.injector.instanceOf[NilReportAlreadySentView]

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).get mustEqual controllers.routes.JourneyRecoveryController.onPageLoad().url
      }
    }
  }
}
