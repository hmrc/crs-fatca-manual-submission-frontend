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
import forms.manual.DraftAlreadySavedFormProvider
import models.SubmissionsConstants.{CRS, RegimeType}
import models.{Mode, NormalMode}
import org.jsoup.Jsoup
import play.api.data.Form
import play.api.i18n.{Lang, Messages}
import play.api.mvc.{AnyContent, MessagesControllerComponents}
import play.api.test.FakeRequest
import views.html.manual.DraftAlreadySavedView

import scala.jdk.CollectionConverters.*

class DraftAlreadySavedViewSpec extends SpecBase {

  private val application = applicationBuilder().build()

  private val view: DraftAlreadySavedView = application.injector.instanceOf[DraftAlreadySavedView]

  private val messagesControllerComponents: MessagesControllerComponents =
    application.injector.instanceOf[MessagesControllerComponents]

  implicit private val request: FakeRequest[AnyContent] = FakeRequest()

  implicit private val messages: Messages = messagesControllerComponents.messagesApi.preferred(Seq(Lang("en")))

  private val fiName          = "Some Fi Name"
  private val reportingPeriod = 2016
  private val fiId            = "Fi Id"

  private val formProvider = new DraftAlreadySavedFormProvider()

  private def render(form: Form[Boolean], regimeType: RegimeType = CRS, mode: Mode = NormalMode) =
    Jsoup.parse(view(form, mode, fiName, reportingPeriod, regimeType, fiId).body)

  "DraftAlreadySavedView" - {

    "must display the title" in {
      val doc = render(formProvider(CRS, reportingPeriod))

      doc.title() must startWith(messages("draftAlreadySaved.title"))
    }

    "must display the heading" in {
      val doc = render(formProvider(CRS, reportingPeriod))

      doc.select("h1").text() mustBe "You have already started a draft report"
    }

    "must display the paragraph explaining the existing draft" in {
      val doc = render(formProvider(CRS, reportingPeriod))

      doc.select("p").eachText() must contain(
        "You have already started a draft CRS report for the same financial institution and reporting year. If you choose to replace the existing draft, then we’ll permanently delete the information."
      )
    }

    "must display the replacement question with the FH name and reporting period" in {
      val doc = render(formProvider(CRS, reportingPeriod))

      doc.select(".govuk-fieldset__legend").text() mustBe
        "Do you want to replace the existing draft CRS report for Some Fi Name for 2016?"
    }

    "must display the yes and no radio options" in {
      val doc = render(formProvider(CRS, reportingPeriod))

      doc.select(".govuk-radios__label").eachText().asScala.toSeq mustBe Seq(messages("site.yes"), messages("site.no"))
      doc.select(".govuk-radios__input").eachAttr("value").asScala.toSeq mustBe Seq("true", "false")
      doc.select(".govuk-radios__input").eachAttr("id").asScala.toSeq mustBe Seq("value", "value-no")
    }

    "must display the save and continue button" in {
      val doc = render(formProvider(CRS, reportingPeriod))

      doc.select("button").text() mustBe messages("site.saveContinue")
    }

    "must display the link back to manage reports" in {
      val doc = render(formProvider(CRS, reportingPeriod))

      doc.select("a#manage-reports-link").text() mustBe messages("nilReportAlreadySent.link2.txt", fiName)
      doc.select("a#manage-reports-link").attr("href") mustBe
        controllers.routes.ViewSubmissionsController.onPageLoad(reportingPeriod, fiId).url
    }
  }
}
