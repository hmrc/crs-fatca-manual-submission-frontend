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

package services

import base.SpecBase
import connectors.DatabaseConnector
import models.SubmissionsConstants.{
  CRS,
  CRS701,
  CRS703,
  FAILED,
  FATCA,
  FATCA1,
  FATCA2,
  MANUAL,
  PASSED,
  PENDING,
  RegimeType,
  SubmissionFileType,
  SubmissionStatus
}
import models.TypeOfReport.{Information, NilReport}
import models.manual.CheckDraftExistRequest
import models.{NormalMode, ReadSubmissionResponseDetails, SubmittedReport, TypeOfReport}
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{reset, verify, when}
import pages.manual.FINamePage
import play.api.mvc.Results.Redirect
import uk.gov.hmrc.http.HeaderCarrier

import java.time.LocalDateTime
import scala.concurrent.Future

class CheckDraftExistServiceSpec extends SpecBase {

  private val mockSubmissionHistoryService = mock[SubmissionHistoryService]
  private val mockDatabaseConnector        = mock[DatabaseConnector]

  private val service = new CheckDraftExistService(mockSubmissionHistoryService, mockDatabaseConnector)

  override def afterEach(): Unit =
    reset(mockSubmissionHistoryService, mockDatabaseConnector)

  private def submittedReportWith(
    isNilReport: Boolean = true,
    fiId: String = "TestfiID",
    submissionStatus: SubmissionStatus = PASSED,
    regime: RegimeType = CRS,
    reportingYear: String = "2025",
    fileType: SubmissionFileType = CRS703
  ): SubmittedReport =
    SubmittedReport(
      fiId = fiId,
      fiName = "Some Fi Name",
      fileName = "some.xml",
      submissionStatus = submissionStatus,
      uploadDateTime = LocalDateTime.of(2025, 1, 1, 9, 0),
      regime = regime,
      reportingYear = reportingYear,
      submissionCaseId = "submissionCaseId",
      submissionType = MANUAL,
      submissionFileType = fileType,
      messageRefId = "messageRefId",
      submissionDeleteStatus = false,
      originalMessageRefId = None,
      isNilReport = isNilReport
    )

  private def historyOf(reports: SubmittedReport*): ReadSubmissionResponseDetails =
    ReadSubmissionResponseDetails(reports.toList)

  private def request(
    reportType: TypeOfReport,
    regime: RegimeType = CRS,
    reportingYear: Int = 2025,
    fiId: String = "TestfiID"
  ): CheckDraftExistRequest =
    CheckDraftExistRequest(fiId, regime, reportingYear, reportType)

  private def withHistory(history: ReadSubmissionResponseDetails): Unit =
    when(mockSubmissionHistoryService.getSubmissionHistory(any())(any())).thenReturn(Future.successful(history))

  "CheckDraftExistService.draftExistRedirect" - {

    "must look the submission history up with the FI id" in {
      withHistory(historyOf())

      service.draftExistRedirect(request(NilReport)).futureValue

      verify(mockSubmissionHistoryService).getSubmissionHistory(eqTo("TestfiID"))(any())
    }

    "for a nil report" - {

      Seq(PASSED, PENDING).foreach {
        status =>
          s"must redirect to the nil report already sent page when a $status nil report exists for the FI, year and regime" in {
            withHistory(historyOf(submittedReportWith(submissionStatus = status)))

            service.draftExistRedirect(request(NilReport)).futureValue mustBe
              Some(Redirect(controllers.manual.routes.NilReportAlreadySentController.onPageLoad()))
          }
      }

      val notRedirectingScenarios: Seq[(String, SubmittedReport)] = Seq(
        "the matching submission is a new information report" -> submittedReportWith(isNilReport = false, fileType = CRS701),
        "the nil report is for a different reporting year"    -> submittedReportWith(reportingYear = "2024"),
        "the nil report is for a different regime"            -> submittedReportWith(regime = FATCA),
        "the nil report belongs to a different FI"            -> submittedReportWith(fiId = "other-fi"),
        "the nil report failed"                               -> submittedReportWith(submissionStatus = FAILED)
      )

      notRedirectingScenarios.foreach {
        case (reason, report) =>
          s"must return None when $reason" in {
            withHistory(historyOf(report))

            service.draftExistRedirect(request(NilReport)).futureValue mustBe None
          }
      }

      "must return None when there is no submission history" in {
        withHistory(historyOf())

        service.draftExistRedirect(request(NilReport)).futureValue mustBe None
      }
    }

    "for an information report" - {

      Seq(PASSED, PENDING).foreach {
        status =>
          // todo add page for already existing report
          s"CRS: must redirect to the under construction page when a $status information report exists for the FI, year and regime" in {
            withHistory(historyOf(submittedReportWith(isNilReport = false, fileType = CRS701, submissionStatus = status)))

            service.draftExistRedirect(request(Information)).futureValue mustBe
              Some(Redirect(controllers.routes.UnderConstructionController.onPageLoad()))
          }
      }

      Seq(PASSED, PENDING).foreach {
        status =>
          // todo add page for already existing report
          s"FATCA: must redirect to the under construction page when a $status information report exists for the FI, year and regime" in {
            withHistory(historyOf(submittedReportWith(regime = FATCA, isNilReport = false, fileType = FATCA1, submissionStatus = status)))

            service.draftExistRedirect(request(Information, regime = FATCA)).futureValue mustBe
              Some(Redirect(controllers.routes.UnderConstructionController.onPageLoad()))
          }
      }

      val notRedirectingScenarios: Seq[(String, SubmittedReport)] = Seq(
        "the matching submission is a nil report"          -> submittedReportWith(isNilReport = true),
        "the information report is for a different year"   -> submittedReportWith(isNilReport = false, fileType = CRS701, reportingYear = "2024"),
        "the information report is for a different regime" -> submittedReportWith(isNilReport = false, fileType = CRS701, regime = FATCA),
        "the information report belongs to a different FI" -> submittedReportWith(isNilReport = false, fileType = CRS701, fiId = "other-fi"),
        "the information report failed"                    -> submittedReportWith(isNilReport = false, fileType = CRS701, submissionStatus = FAILED)
      )

      notRedirectingScenarios.foreach {
        case (reason, report) =>
          s"must return None when $reason" in {
            Seq(None, Some(emptyUserAnswers)).foreach {
              useranswer =>
                withHistory(historyOf(report))
                when(mockDatabaseConnector.get()(any[HeaderCarrier]())).thenReturn(Future.successful(useranswer))

                service.draftExistRedirect(request(Information)).futureValue mustBe None
            }
          }
      }

      "must redirect to draft exist page for a new information that does not exist in submission history and has a draft" in {
        val report                 = submittedReportWith(isNilReport = false, fileType = CRS701, reportingYear = "2024")
        val checkDraftExistRequest = request(Information)
        val reportId               = checkDraftExistRequest.toReportId
        val ua = emptyUserAnswers
          .withPage(FINamePage()(reportId), "Some -fi name")
          .withPage(FINamePage()(reportId.copy(regime = FATCA)), "Fatca -fi name")
        withHistory(historyOf(report))
        when(mockDatabaseConnector.get()(any[HeaderCarrier]())).thenReturn(Future.successful(Some(ua)))

        service.draftExistRedirect(checkDraftExistRequest).futureValue mustBe
          Some(Redirect(controllers.manual.routes.DraftAlreadySavedController.onPageLoad(NormalMode)))

      }

    }

    "when the submission history cannot be loaded" - {

      Seq(NilReport, Information).foreach {
        reportType =>
          s"must redirect to journey recovery for a $reportType report" in {
            when(mockSubmissionHistoryService.getSubmissionHistory(any())(any()))
              .thenReturn(Future.failed(new RuntimeException("submission history unavailable")))

            service.draftExistRedirect(request(reportType)).futureValue mustBe
              Some(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
          }
      }
    }
  }
}
