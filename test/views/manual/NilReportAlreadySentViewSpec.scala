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

package views.manual

import base.SpecBase
import models.SubmissionsConstants.CRS
import org.jsoup.Jsoup
import play.api.i18n.{Lang, Messages}
import play.api.mvc.{AnyContent, MessagesControllerComponents}
import play.api.test.FakeRequest
import play.twirl.api.HtmlFormat
import views.html.manual.NilReportAlreadySentView

class NilReportAlreadySentViewSpec extends SpecBase {

  private val application = applicationBuilder().build()

  private val view: NilReportAlreadySentView = application.injector.instanceOf[NilReportAlreadySentView]

  private val messagesControllerComponents: MessagesControllerComponents =
    application.injector.instanceOf[MessagesControllerComponents]

  implicit private val request: FakeRequest[AnyContent] = FakeRequest()

  implicit private val messages: Messages = messagesControllerComponents.messagesApi.preferred(Seq(Lang("en")))
  private val fiName                      = "Some Fi Name"
  private val reportingPeriod             = 2016
  private val regimeType                  = CRS
  private val fiId                        = "Fi Id"

  " NilReportAlreadySentView" - {
    val renderedHtml: HtmlFormat.Appendable = view(fiName, reportingPeriod, regimeType, fiId)

    lazy val doc = Jsoup.parse(renderedHtml.body)

    "must display title" in {
      doc.title() must startWith("You have already sent a CRS nil report for the financial institution for 2016")
    }

    "must display heading" in {
      doc.select("h1").text() mustBe "You have already sent a CRS nil report for Some Fi Name for 2016"
    }

    "must display action links" in {
      val links    = doc.select("a").eachText()
      val linkHref = doc.select("a").eachAttr("href")

      links must contain("Check your report details for Some Fi Name")
      links must contain("Back to manage reports for Some Fi Name")

      linkHref must contain("/crs-fatca-manual-submission-frontend/manual/report-details/check-answers")
      linkHref must contain("/crs-fatca-manual-submission-frontend/manage-reports-for-2016?fiId=Fi+Id")
    }
  }
}
