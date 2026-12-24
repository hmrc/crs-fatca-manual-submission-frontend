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
import models.SubmissionsConstants.{CRS, CRS703, FATCA, MANUAL, PASSED, PENDING, RegimeType, SubmissionStatus}
import models.TypeOfReport.{Information, NilReport}
import models.manual.CheckDraftExistRequest
import models.{ReadSubmissionResponseDetails, ReportId, SubmittedReport}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito
import org.mockito.Mockito.when
import play.api.mvc.Results.Redirect

import java.time.LocalDateTime
import scala.concurrent.Future

class CheckDraftExistServiceSpec extends SpecBase {
  val mockSubmissionHistoryService: SubmissionHistoryService = mock[SubmissionHistoryService]

  val testObj = new CheckDraftExistService(mockSubmissionHistoryService)

  def submittedReport(isNilReport: Boolean = true,
                      fiId: String = "TestfiID",
                      submissionStatus: SubmissionStatus = PASSED,
                      regime: RegimeType = CRS,
                      reportingYear: String = "2026"
  ): SubmittedReport =
    SubmittedReport(
      fiId,
      "Some Fi Name",
      "some.xml",
      submissionStatus,
      LocalDateTime.now(),
      regime,
      reportingYear: String,
      "submissionCaseId",
      MANUAL,
      CRS703,
      "messageRefId",
      false,
      None,
      isNilReport
    )

  def readSubmissionResponseDetails(submittedReports: SubmittedReport*): ReadSubmissionResponseDetails =
    ReadSubmissionResponseDetails(submittedReports.toList)

  "CheckDraftExistService.draftExistRedirect" - {
    "must return a none value when there is no matching nil report" in {
      val reportId               = ReportId(regime = FATCA, reportingYear = 2016, fiId = "TestFiid", reportType = Some(Information))
      val typeOfReport           = Information
      val readSubmissionResponse = readSubmissionResponseDetails(submittedReport())

      when(mockSubmissionHistoryService.getSubmissionHistory(any())(any())).thenReturn(Future.successful(readSubmissionResponse))

      val result = testObj.draftExistRedirect(CheckDraftExistRequest(reportId, typeOfReport)).futureValue

      result mustBe None
    }

    "must redirect to /manual/problem/nil-report-already-sent  when nil report already exist for FiiD, reporting year and regime" in {

      val reportId     = ReportId(regime = CRS, reportingYear = 2025, fiId = "TestfiID", reportType = Some(NilReport))
      val typeOfReport = NilReport
      Seq(PASSED, PENDING).foreach {
        submissionStatus =>
          val readSubmissionResponse = readSubmissionResponseDetails(submittedReport(reportingYear = "2025", submissionStatus = submissionStatus))

          when(mockSubmissionHistoryService.getSubmissionHistory(any())(any())).thenReturn(Future.successful(readSubmissionResponse))

          val result = testObj.draftExistRedirect(CheckDraftExistRequest(reportId, typeOfReport)).futureValue
          result mustEqual Some(Redirect(controllers.manual.routes.NilReportAlreadySentController.onPageLoad()))
      }
    }

    "must return with a redirect to journey recovery when the submission history service fails" in {
      val reportId               = ReportId(regime = FATCA, reportingYear = 2016, fiId = "TestFiid", reportType = Some(Information))
      val typeOfReport           = Information
      val readSubmissionResponse = readSubmissionResponseDetails(submittedReport())

      when(mockSubmissionHistoryService.getSubmissionHistory(any())(any())).thenReturn(Future.failed(new RuntimeException()))

      val result = testObj.draftExistRedirect(CheckDraftExistRequest(reportId, typeOfReport)).futureValue

      result mustEqual Some(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
    }
  }
}
