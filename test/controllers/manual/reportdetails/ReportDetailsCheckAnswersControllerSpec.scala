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

package controllers.manual.reportdetails

import base.SpecBase
import connectors.DatabaseConnector
import controllers.manual.reportdetails.routes.ReportDetailsCheckAnswersController
import controllers.manual.routes.SendAReportController
import controllers.routes.JourneyRecoveryController
import models.CrsOrFatca.Crs
import models.SubmissionsConstants.{PASSED, PENDING, SubmissionStatus}
import models.{FiIdentifiers, NormalMode, ReadSubmissionResponseDetails, SubmittedReport}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.{never, reset, verify, when}
import pages.FiDetailsPage
import pages.manual.reportdetails.{CrsOrFatcaPage, ReportingYearPage}
import play.api.inject.bind
import play.api.mvc.Results.Redirect
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import services.CheckDraftExistService
import uk.gov.hmrc.http.InternalServerException
import viewmodels.checkAnswers.manual.CheckAnswersViewModel
import viewmodels.govuk.all.SummaryListViewModel
import views.html.ReportDetailsCheckAnswersView

import scala.concurrent.Future

class ReportDetailsCheckAnswersControllerSpec extends SpecBase {
  val mockCheckDraftExistService: CheckDraftExistService = mock[CheckDraftExistService]

  def readSubmissionResponseDetails(submittedReports: SubmittedReport*): ReadSubmissionResponseDetails =
    ReadSubmissionResponseDetails(submittedReports.toList)

  override def afterEach(): Unit =
    reset(mockCheckDraftExistService, mockSessionRepository)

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
        val request = FakeRequest(GET, ReportDetailsCheckAnswersController.onPageLoad().url)
        val result  = route(application, request).value
        val view    = application.injector.instanceOf[ReportDetailsCheckAnswersView]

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
        when(mockCheckDraftExistService.draftExistRedirect(any())(any(), any())).thenReturn(Future.successful(None))

        val application = applicationBuilder(maybeUserAnswers = Some(ua))
          .overrides(
            bind[DatabaseConnector].toInstance(mockDatabaseConnector),
            bind[CheckDraftExistService].toInstance(mockCheckDraftExistService)
          )
          .build()

        running(application) {
          val request = FakeRequest(POST, ReportDetailsCheckAnswersController.onSaveAndContinue().url)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual SendAReportController.onPageLoad().url

          verify(mockDatabaseConnector).set(any())(any())
        }
      }

      "must redirect to /manual/problem/nil-report-already-sent  when nil report already exist for FiiD, reporting year and regime" in {
        val useranswers = emptyUserAnswers
          .withPage(FiDetailsPage, FiIdentifiers(fiId, fiName))
          .withPage(ReportingYearPage, 2025)
          .withPage(CrsOrFatcaPage, Crs)
          .withPage(pages.manual.reportdetails.TypeOfReportPage, models.TypeOfReport.NilReport)

        val mockDatabaseConnector = mock[DatabaseConnector]

        Seq(PASSED, PENDING).foreach {
          submissionStatus =>
            when(mockDatabaseConnector.get()(any())).thenReturn(Future(None))
            when(mockDatabaseConnector.set(any())(any())).thenReturn(Future.successful(()))
            when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))
            when(mockCheckDraftExistService.draftExistRedirect(any())(any(), any()))
              .thenReturn(Future.successful(Some(Redirect(controllers.manual.routes.NilReportAlreadySentController.onPageLoad()))))

            val application = applicationBuilder(maybeUserAnswers = Some(useranswers))
              .overrides(
                bind[DatabaseConnector].toInstance(mockDatabaseConnector),
                bind[CheckDraftExistService].toInstance(mockCheckDraftExistService)
              )
              .build()

            running(application) {
              val request = FakeRequest(POST, ReportDetailsCheckAnswersController.onSaveAndContinue().url)
              val result  = route(application, request).value

              status(result) mustEqual SEE_OTHER
              redirectLocation(result).value mustEqual controllers.manual.routes.NilReportAlreadySentController
                .onPageLoad()
                .url

              verify(mockDatabaseConnector, never()).set(any())(any())
            }
        }
      }

      "must redirect to /manual/problem/draft-already-saved  when draft report already exist for FiiD, reporting year and regime" in {
        val useranswers = emptyUserAnswers
          .withPage(FiDetailsPage, FiIdentifiers(fiId, fiName))
          .withPage(ReportingYearPage, 2025)
          .withPage(CrsOrFatcaPage, Crs)
          .withPage(pages.manual.reportdetails.TypeOfReportPage, models.TypeOfReport.NilReport)

        val mockDatabaseConnector = mock[DatabaseConnector]

        Seq(PASSED, PENDING).foreach {
          submissionStatus =>
            when(mockDatabaseConnector.get()(any())).thenReturn(Future(None))
            when(mockDatabaseConnector.set(any())(any())).thenReturn(Future.successful(()))
            when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))
            when(mockCheckDraftExistService.draftExistRedirect(any())(any(), any()))
              .thenReturn(Future.successful(Some(Redirect(controllers.manual.routes.DraftAlreadySavedController.onPageLoad(NormalMode)))))

            val application = applicationBuilder(maybeUserAnswers = Some(useranswers))
              .overrides(
                bind[DatabaseConnector].toInstance(mockDatabaseConnector),
                bind[CheckDraftExistService].toInstance(mockCheckDraftExistService)
              )
              .build()

            running(application) {
              val request = FakeRequest(POST, ReportDetailsCheckAnswersController.onSaveAndContinue().url)
              val result  = route(application, request).value

              status(result) mustEqual SEE_OTHER
              redirectLocation(result).value mustEqual controllers.manual.routes.DraftAlreadySavedController
                .onPageLoad(NormalMode)
                .url

              verify(mockDatabaseConnector, never()).set(any())(any())
            }
        }
      }

      "must redirect to journey recovery when submission history service fails" in {
        val useranswers = emptyUserAnswers
          .withPage(FiDetailsPage, FiIdentifiers(fiId, fiName))
          .withPage(ReportingYearPage, 2025)
          .withPage(CrsOrFatcaPage, Crs)
          .withPage(pages.manual.reportdetails.TypeOfReportPage, models.TypeOfReport.NilReport)

        val mockDatabaseConnector = mock[DatabaseConnector]

        when(mockDatabaseConnector.get()(any())).thenReturn(Future(None))
        when(mockDatabaseConnector.set(any())(any())).thenReturn(Future.successful(()))
        when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))
        when(mockCheckDraftExistService.draftExistRedirect(any())(any(), any()))
          .thenReturn(Future.successful(Some(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))))

        val application = applicationBuilder(maybeUserAnswers = Some(useranswers))
          .overrides(
            bind[DatabaseConnector].toInstance(mockDatabaseConnector),
            bind[CheckDraftExistService].toInstance(mockCheckDraftExistService)
          )
          .build()

        running(application) {
          val request = FakeRequest(POST, ReportDetailsCheckAnswersController.onSaveAndContinue().url)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual controllers.routes.JourneyRecoveryController.onPageLoad().url

          verify(mockDatabaseConnector, never()).set(any())(any())
        }
      }

      "must recover without saving when the report type is missing" in {
        val connector = mock[DatabaseConnector]
        val answers   = ua.remove(pages.manual.reportdetails.TypeOfReportPage).success.value

        val application = applicationBuilder(Some(answers))
          .overrides(bind[DatabaseConnector].toInstance(connector))
          .build()

        running(application) {
          val result = route(
            application,
            FakeRequest(POST, ReportDetailsCheckAnswersController.onSaveAndContinue().url)
          ).value

          status(result) mustBe SEE_OTHER
          redirectLocation(result).value mustBe JourneyRecoveryController.onPageLoad().url
          verify(connector, org.mockito.Mockito.never()).set(any())(any())
        }
      }

      models.TypeOfReport.values.foreach {
        reportType =>
          s"must persist $reportType against the selected report and preserve other drafts" in {
            val report = models.ReportId(models.SubmissionsConstants.CRS, year, None, fiId)
            val other  = report.copy(fiId = "other-fi")

            val existing = emptyUserAnswers.withPage(
              pages.manual.reportdetails.DraftReportTypePage(other),
              models.TypeOfReport.NilReport
            )

            val connector = mock[DatabaseConnector]

            when(connector.get()(any())).thenReturn(Future.successful(Some(existing)))
            when(connector.set(any())(any())).thenReturn(Future.successful(()))
            when(mockSessionRepository.set(any())).thenReturn(Future.successful(true))
            when(mockCheckDraftExistService.draftExistRedirect(any())(any(), any())).thenReturn(Future.successful(None))

            val answers = ua.withPage(pages.manual.reportdetails.TypeOfReportPage, reportType)

            val application = applicationBuilder(Some(answers))
              .overrides(
                bind[DatabaseConnector].toInstance(connector),
                bind[CheckDraftExistService].toInstance(mockCheckDraftExistService)
              )
              .build()

            running(application) {
              val result = route(
                application,
                FakeRequest(POST, ReportDetailsCheckAnswersController.onSaveAndContinue().url)
              ).value

              status(result) mustBe SEE_OTHER
              redirectLocation(result).value mustBe SendAReportController.onPageLoad().url

              val saved = org.mockito.ArgumentCaptor.forClass(classOf[models.UserAnswers])
              verify(connector).set(saved.capture())(any())

              saved.getValue.get(pages.manual.reportdetails.DraftReportTypePage(report)) mustBe Some(reportType)

              saved.getValue.get(pages.manual.reportdetails.DraftReportTypePage(other)) mustBe
                Some(models.TypeOfReport.NilReport)

              saved.getValue.get(pages.manual.FINamePage()(report)) mustBe Some(fiName)
            }
          }
      }

      "must redirect to JourneyRecoveryController when saving data fails" in {
        val mockDatabaseConnector = mock[DatabaseConnector]

        when(mockDatabaseConnector.get()(any())).thenReturn(Future(None))
        when(mockDatabaseConnector.set(any())(any()))
          .thenReturn(Future.failed(new InternalServerException("Unable to save UserAnswer")))

        val application = applicationBuilder(maybeUserAnswers = Some(ua))
          .overrides(bind[DatabaseConnector].toInstance(mockDatabaseConnector))
          .build()

        running(application) {
          val request = FakeRequest(POST, ReportDetailsCheckAnswersController.onSaveAndContinue().url)
          val result  = route(application, request).value

          status(result) mustEqual SEE_OTHER
          redirectLocation(result).value mustEqual JourneyRecoveryController.onPageLoad().url
        }
      }
    }
  }
}
