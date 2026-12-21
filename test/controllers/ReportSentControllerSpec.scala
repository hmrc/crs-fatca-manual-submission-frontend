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
import connectors.FileDetailsConnector
import models.ReportId
import models.SubmissionsConstants.CRS
import models.manual.ConversationId
import org.mockito.ArgumentMatchersSugar.any
import org.mockito.Mockito.reset
import org.mockito.MockitoSugar.{verify, when}
import pages.ReportIdPage
import pages.manual.ConversationIdPage
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import services.{ConfirmationEmailRecipientsService, ElectionsService, ViewFIService}
import utils.DateTimeFormats.formatReportSentSubmitted
import viewmodels.manual.ReportSentViewModel
import views.html.ReportSentView

import java.time.{LocalDate, ZoneId}
import scala.concurrent.Future

class ReportSentControllerSpec extends SpecBase {

  private val mockFDC: FileDetailsConnector                = mock[FileDetailsConnector]
  private val mockCERS: ConfirmationEmailRecipientsService = mock[ConfirmationEmailRecipientsService]
  private val mockVFIS: ViewFIService                      = mock[ViewFIService]
  private val mockES: ElectionsService                     = mock[ElectionsService]
  private val repId                                        = ReportId(CRS, 2025, None, "testFiID")
  private val convId                                       = ConversationId("someConvId")

  private val emailRecipients: Seq[String] = Seq("some@user.com")

  override def beforeEach(): Unit = {
    super.beforeEach()
    reset(mockFDC, mockCERS, mockVFIS, mockES)
  }

  private def stubServices(): Unit = {
    when(mockFDC.getFileDetails(any())(any(), any()))
      .thenReturn(Future.successful(testFileDetails))

    when(mockVFIS.getFIDetail(any(), any())(using any()))
      .thenReturn(Future.successful(fiDetail))

    when(mockCERS.getEmailRecipients(any(), any())(any()))
      .thenReturn(Future.successful(emailRecipients))

    when(mockES.hasElections(any(), any())(any(), any()))
      .thenReturn(Future.successful(true))
  }

  "ReportSent Controller" - {

    "must return OK and the correct view for a GET" in {
      stubServices()
      val ua = emptyUserAnswers
        .withPage(ReportIdPage, repId)
        .withPage(ConversationIdPage(repId), convId)

      when(mockSessionRepository.get(any()))
        .thenReturn(Future.successful(Some(ua)))

      val application = applicationBuilder(maybeUserAnswers = Some(ua))
        .overrides(
          bind[FileDetailsConnector].toInstance(mockFDC),
          bind[ConfirmationEmailRecipientsService].toInstance(mockCERS),
          bind[ViewFIService].toInstance(mockVFIS),
          bind[ElectionsService].toInstance(mockES)
        )
        .build()

      running(application) {
        val request     = FakeRequest(GET, routes.ReportSentController.onPageLoad().url)
        val result      = route(application, request).value
        val view        = application.injector.instanceOf[ReportSentView]
        val appMessages = messages(application)

        val reportingYear = testFileDetails.reportingPeriod.getYear
        val showElectionsContent =
          !testFileDetails.electionSubmitted.contains(true) &&
            reportingYear >= (LocalDate.now(ZoneId.of("Europe/London")).getYear - 12)

        val summaryList = ReportSentViewModel.getSummaryRows(fiDetail, testFileDetails, false)(appMessages)
        val emailContent = ReportSentViewModel.getEmailConfirmationMessage(
          isFiUser = fiDetail.IsFIUser,
          emailRecipients = emailRecipients
        )
        val viewModel = ReportSentViewModel(
          summaryList,
          emailContent,
          showElectionsContent = showElectionsContent,
          reportingYear = reportingYear,
          fiId = testFileDetails.sendingCompanyIn,
          fiName = fiDetail.FIName,
          regime = "CRS",
          submitted = formatReportSentSubmitted(testFileDetails.submitted)
        )
        status(result) mustEqual OK
        contentAsString(result) mustEqual view(viewModel)(request, appMessages).toString
      }
    }

    "must redirect to the error page when the conversation ID is missing" in {
      val ua = emptyUserAnswers.withPage(ReportIdPage, repId)
      when(mockSessionRepository.get(any()))
        .thenReturn(Future.successful(Some(ua)))
      val application = applicationBuilder(maybeUserAnswers = Some(ua))
        .overrides(
          bind[FileDetailsConnector].toInstance(mockFDC),
          bind[ConfirmationEmailRecipientsService].toInstance(mockCERS),
          bind[ViewFIService].toInstance(mockVFIS)
        )
        .build()

      running(application) {
        val request = FakeRequest(GET, routes.ReportSentController.onPageLoad().url)
        val result  = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
        verify(mockFDC, org.mockito.Mockito.never()).getFileDetails(any())(any(), any())
      }
    }
  }
}
