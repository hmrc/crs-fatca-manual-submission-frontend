package controllers

import base.SpecBase
import models.SubmissionsConstants.CRS
import play.api.test.FakeRequest
import models.ReportId
import play.api.test.Helpers._
import views.html.manual.SendYourReportView
import pages.ReportIdPage

class SendYourReportControllerSpec extends SpecBase {

  "SendYourReport Controller" - {

    val ua = emptyUserAnswers.withPage(ReportIdPage, ReportId(CRS, 2025, None, "testFiID"))

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(maybeUserAnswers = Some(ua)).build()

      running(application) {
        val request = FakeRequest(GET, routes.SendYourReportController.onPageLoad().url)

        val result = route(application, request).value

        val view = application.injector.instanceOf[SendYourReportView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view()(request, messages(application)).toString
      }
    }
  }
}
