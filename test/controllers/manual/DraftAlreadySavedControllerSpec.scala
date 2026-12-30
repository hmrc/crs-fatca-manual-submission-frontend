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

package controllers.manual

import base.SpecBase
import controllers.manual.routes.{DraftAlreadySavedController, SendAReportController}
import controllers.routes.JourneyRecoveryController
import forms.manual.DraftAlreadySavedFormProvider
import models.CrsOrFatca.Crs
import models.FiIdentifiers
import models.SubmissionsConstants.CRS
import models.TypeOfReport.Information
import models.{NormalMode, UserAnswers}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, reset, verify, when}
import pages.FiDetailsPage
import pages.manual.DraftAlreadySavedPage
import pages.manual.reportdetails.{CrsOrFatcaPage, ReportingYearPage, TypeOfReportPage}
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import services.CheckDraftExistService
import views.html.manual.DraftAlreadySavedView

import scala.concurrent.Future

class DraftAlreadySavedControllerSpec extends SpecBase {

  private val formProvider = new DraftAlreadySavedFormProvider()
  private val form         = formProvider()

  private val fiName = "name"
  private val fiId   = reportId.fiId
  private val year   = reportId.reportingYear

  private val ua = emptyUserAnswers
    .withPage(FiDetailsPage, FiIdentifiers(fiId, fiName))
    .withPage(ReportingYearPage, year)
    .withPage(CrsOrFatcaPage, Crs)
    .withPage(TypeOfReportPage, Information)

  private val report = reportId.copy(reportType = Some(Information))

  private val mockCheckDraftExistService = mock[CheckDraftExistService]

  override def afterEach(): Unit = {
    reset(mockCheckDraftExistService)
    super.afterEach()
  }

  private lazy val draftAlreadySavedRoute = DraftAlreadySavedController.onPageLoad(NormalMode).url

  private def applicationFor(answers: Option[UserAnswers]) =
    applicationBuilder(maybeUserAnswers = answers)
      .overrides(bind[CheckDraftExistService].toInstance(mockCheckDraftExistService))
      .build()

  "DraftAlreadySaved Controller" - {

    "must return OK and the correct view for a GET" in {
      val application = applicationFor(Some(ua))

      running(application) {
        val request = FakeRequest(GET, draftAlreadySavedRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[DraftAlreadySavedView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(form, NormalMode, fiName, year, CRS, fiId)(request, messages(application)).toString
      }
    }

    "must render an empty form even when the question has previously been answered" in {
      val userAnswers = ua.withPage(DraftAlreadySavedPage(), true)

      val application = applicationFor(Some(userAnswers))

      running(application) {
        val request = FakeRequest(GET, draftAlreadySavedRoute)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[DraftAlreadySavedView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual
          view(form, NormalMode, fiName, year, CRS, fiId)(request, messages(application)).toString
      }
    }

    "must redirect to Journey Recovery for a GET if no existing data is found" in {
      val application = applicationFor(None)

      running(application) {
        val result = route(application, FakeRequest(GET, draftAlreadySavedRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for a GET when the report details are missing" in {
      val application = applicationFor(Some(emptyUserAnswers))

      running(application) {
        val result = route(application, FakeRequest(GET, draftAlreadySavedRoute)).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
      }
    }

    "onSubmit" - {

      "must remove the draft, save the report id and redirect to send a report when the user answers true" in {
        when(mockCheckDraftExistService.createAndRemoveDraft(any(), any(), any(), any())(any(), any()))
          .thenReturn(Future.successful(()))
        when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))

        val application = applicationFor(Some(ua))

        running(application) {
          val request = FakeRequest(POST, draftAlreadySavedRoute).withFormUrlEncodedBody(("value", "true"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual SendAReportController.onPageLoad().url

          verify(mockCheckDraftExistService).createAndRemoveDraft(
            eqTo("FATCAID"),
            eqTo(report),
            eqTo(fiName),
            eqTo(Information)
          )(any(), any())

          val saved = ArgumentCaptor.forClass(classOf[UserAnswers])
          verify(mockSessionRepository).set(saved.capture())

          saved.getValue.get(pages.ReportIdPage) mustBe Some(report)
        }
      }

      "must keep the existing draft and redirect to send a report when the user answers false" in {
        when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))

        val application = applicationFor(Some(ua))

        running(application) {
          val request = FakeRequest(POST, draftAlreadySavedRoute).withFormUrlEncodedBody(("value", "false"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual SendAReportController.onPageLoad().url

          verify(mockCheckDraftExistService, never()).createAndRemoveDraft(any(), any(), any(), any())(any(), any())

          val saved = ArgumentCaptor.forClass(classOf[UserAnswers])
          verify(mockSessionRepository).set(saved.capture())

          saved.getValue.get(pages.ReportIdPage) mustBe Some(report)
        }
      }

      "must redirect to Journey Recovery when the draft cannot be removed" in {
        when(mockCheckDraftExistService.createAndRemoveDraft(any(), any(), any(), any())(any(), any()))
          .thenReturn(Future.failed(new RuntimeException("unable to save draft")))
        when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))

        val application = applicationFor(Some(ua))

        running(application) {
          val request = FakeRequest(POST, draftAlreadySavedRoute).withFormUrlEncodedBody(("value", "true"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url

          verify(mockSessionRepository, never()).set(any())
        }
      }

      "must redirect to Journey Recovery when the report type is missing" in {
        val answers = emptyUserAnswers
          .withPage(FiDetailsPage, FiIdentifiers(fiId, fiName))
          .withPage(ReportingYearPage, year)
          .withPage(CrsOrFatcaPage, Crs)

        val application = applicationFor(Some(answers))

        running(application) {
          val request = FakeRequest(POST, draftAlreadySavedRoute).withFormUrlEncodedBody(("value", "true"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url

          verify(mockCheckDraftExistService, never()).createAndRemoveDraft(any(), any(), any(), any())(any(), any())
        }
      }

      "must return a Bad Request and errors when invalid data is submitted" in {
        val application = applicationFor(Some(ua))

        running(application) {
          val request = FakeRequest(POST, draftAlreadySavedRoute).withFormUrlEncodedBody(("value", ""))
          val result  = route(application, request).value

          val boundForm = form.bind(Map("value" -> ""))
          val view      = application.injector.instanceOf[DraftAlreadySavedView]

          status(result) mustEqual BAD_REQUEST
          contentAsString(result) mustEqual
            view(boundForm, NormalMode, fiName, year, CRS, fiId)(request, messages(application)).toString

          verify(mockCheckDraftExistService, never()).createAndRemoveDraft(any(), any(), any(), any())(any(), any())
        }
      }

      "must return a Bad Request when invalid data is submitted and the report details are missing" in {
        val application = applicationFor(Some(emptyUserAnswers))

        running(application) {
          val request = FakeRequest(POST, draftAlreadySavedRoute).withFormUrlEncodedBody(("value", ""))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
        }
      }

      "must redirect to Journey Recovery for a POST if no existing data is found" in {
        val application = applicationFor(None)

        running(application) {
          val request = FakeRequest(POST, draftAlreadySavedRoute).withFormUrlEncodedBody(("value", "true"))
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
        }
      }
    }
  }
}
