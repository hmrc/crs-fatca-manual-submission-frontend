package views.manual

import base.SpecBase
import forms.manual.DraftAlreadySavedFormProvider
import models.NormalMode
import models.SubmissionsConstants.CRS
import org.jsoup.Jsoup
import play.api.i18n.{Lang, Messages}
import play.api.mvc.{AnyContent, MessagesControllerComponents}
import play.api.test.FakeRequest
import play.twirl.api.HtmlFormat
import views.html.manual.{DraftAlreadySavedView, NilReportAlreadySentView}

class DraftAlreadySavedViewSpec extends SpecBase {

  private val application = applicationBuilder().build()

  private val view: DraftAlreadySavedView = application.injector.instanceOf[DraftAlreadySavedView]

  private val messagesControllerComponents: MessagesControllerComponents =
    application.injector.instanceOf[MessagesControllerComponents]

  implicit private val request: FakeRequest[AnyContent] = FakeRequest()

  implicit private val messages: Messages = messagesControllerComponents.messagesApi.preferred(Seq(Lang("en")))
  private val fiName                      = "Some Fi Name"
  private val reportingPeriod             = 2016
  private val regimeType                  = CRS
  private val fiId                        = "Fi Id"

  val form = new DraftAlreadySavedFormProvider()(regimeType, reportingPeriod)

  "DraftAlreadySavedView" - {
    val renderedHtml: HtmlFormat.Appendable = view(form, NormalMode, fiName, reportingPeriod, regimeType, fiId)
    lazy val doc                            = Jsoup.parse(renderedHtml.body)

    "must display title" in {
      doc.title() must include("You have already started a draft report")
    }

    "must display heading" in {
      doc.select("h1").text() must include("You have already started a draft report")
    }

    "must display first paragraph" in {
      doc.select("p").text() must include(
        "You have already started a draft CRS report for the same financial institution and reporting year. If you choose to replace the existing draft, then we’ll permanently delete the information."
      )
    }
  }
}

//view(formProvider(crsOrFatca.toRegime, year), mode, fiDetail.fiName, year, crsOrFatca.toRegime, fiDetail.fiId)
