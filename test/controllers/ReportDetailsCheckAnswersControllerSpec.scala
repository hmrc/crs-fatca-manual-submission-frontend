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
import connectors.DatabaseConnector
import models.CrsOrFatca.Crs
import models.{FiIdentifiers, ReadSubmissionResponseDetails}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito
import org.mockito.Mockito.{reset, verify, when}
import pages.FiDetailsPage
import pages.manual.reportdetails.{CrsOrFatcaPage, ReportingYearPage}
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import services.SubmissionHistoryService
import uk.gov.hmrc.http.InternalServerException
import viewmodels.checkAnswers.manual.CheckAnswersViewModel
import viewmodels.govuk.all.SummaryListViewModel
import views.html.ReportDetailsCheckAnswersView

import scala.concurrent.Future

class ReportDetailsCheckAnswersControllerSpec extends SpecBase {

  val mockSubmissionHistoryService = mock[SubmissionHistoryService]

  override def afterEach(): Unit =
    reset(mockSubmissionHistoryService, mockSessionRepository)

  "ReportDetailsCheckAnswers Controller" - {
    val year   = 2026
    val fiName = "name"
    val fiId   = "TestfiID"
    val list   = SummaryListViewModel(Seq.empty)

    val ua = emptyUserAnswers
      .withPage(FiDetailsPage, FiIdentifiers(fiId, fiName))
      .withPage(ReportingYearPage, year)
      .withPage(CrsOrFatcaPage, Crs)
      .withPage(pages.manual.reportdetails.TypeOfReportPage, models.TypeOfReport.Information)

    "must return OK and the correct view for a GET" in {
      val mockUtil = mock[CheckAnswersViewModel]
      when(mockUtil.getReportDetailsRows(any())(any())).thenReturn(SummaryListViewModel(Seq.empty))

      val application = applicationBuilder(maybeUserAnswers = Some(ua))
        .overrides(bind[CheckAnswersViewModel].toInstance(mockUtil))
        .build()

      running(application) {
        val request = FakeRequest(
          GET,
          controllers.manual.reportdetails.routes.ReportDetailsCheckAnswersController.onPageLoad().url
        )

        val result = route(application, request).value
        val view   = application.injector.instanceOf[ReportDetailsCheckAnswersView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(list, fiName)(request, messages(application)).toString
      }
    }

    "onSaveAndContinue" - {

      "must redirect to /send-a-report when saving data succeeds" in {
        val mockDatabaseConnector = mock[DatabaseConnector]

        when(mockDatabaseConnector.get()(any())).thenReturn(Future(None))
        when(mockDatabaseConnector.set(any())(any())).thenReturn(Future.successful(()))
        when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))
        when(mockSubmissionHistoryService.getSubmissionHistory(any())(any())).thenReturn(Future.successful(ReadSubmissionResponseDetails(List())))

        val application = applicationBuilder(maybeUserAnswers = Some(ua))
          .overrides(
            bind[DatabaseConnector].toInstance(mockDatabaseConnector),
            bind[SubmissionHistoryService].toInstance(mockSubmissionHistoryService)
          )
          .build()

        running(application) {
          val request = FakeRequest(
            POST,
            controllers.manual.reportdetails.routes.ReportDetailsCheckAnswersController.onSaveAndContinue().url
          )

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.manual.routes.SendAReportController.onPageLoad().url

          verify(mockDatabaseConnector).set(any())(any())
        }
      }

      "must redirect to JourneyRecoveryController when saving data fails" in {
        val mockDatabaseConnector = mock[DatabaseConnector]

        when(mockSubmissionHistoryService.getSubmissionHistory(any())(any())).thenReturn(Future.successful(ReadSubmissionResponseDetails(List())))
        when(mockDatabaseConnector.get()(any())).thenReturn(Future(None))
        when(mockDatabaseConnector.set(any())(any()))
          .thenReturn(Future.failed(new InternalServerException("Unable to save UserAnswer")))

        val application = applicationBuilder(maybeUserAnswers = Some(ua))
          .overrides(
            bind[DatabaseConnector].toInstance(mockDatabaseConnector),
            bind[SubmissionHistoryService].toInstance(mockSubmissionHistoryService)
          )
          .build()

        running(application) {
          val request = FakeRequest(
            POST,
            controllers.manual.reportdetails.routes.ReportDetailsCheckAnswersController.onSaveAndContinue().url
          )

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.JourneyRecoveryController.onPageLoad().url
        }
      }
    }
  }
}
