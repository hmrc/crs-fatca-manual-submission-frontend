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
  CRS702,
  CRS703,
  FAILED,
  FATCA,
  FATCA1,
  MANUAL,
  PASSED,
  PENDING,
  RegimeType,
  SubmissionFileType,
  SubmissionStatus
}
import models.TypeOfReport.{Information, NilReport}
import models.manual.CheckDraftExistRequest
import models.{NormalMode, ReadSubmissionResponseDetails, ReportId, SubmittedReport, TypeOfReport, UserAnswers}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, reset, verify, when}
import pages.manual.{DraftAlreadySavedPage, FINamePage}
import pages.manual.reportdetails.DraftReportTypePage
import play.api.mvc.Results.Redirect
import uk.gov.hmrc.http.InternalServerException

import java.time.LocalDateTime
import scala.concurrent.Future

class CheckDraftExistServiceSpec extends SpecBase {

  private val mockSubmissionHistoryService = mock[SubmissionHistoryService]
  private val mockDatabaseConnector        = mock[DatabaseConnector]

  private val service = new CheckDraftExistService(mockSubmissionHistoryService, mockDatabaseConnector)

  private val fiId   = "TestfiID"
  private val year   = 2025
  private val fiName = "Some Fi Name"

  override def afterEach(): Unit = {
    reset(mockSubmissionHistoryService, mockDatabaseConnector)
  }

  private def submittedReportWith(
                                   isNilReport: Boolean = true,
                                   forFiId: String = fiId,
                                   submissionStatus: SubmissionStatus = PASSED,
                                   regime: RegimeType = CRS,
                                   reportingYear: String = year.toString,
                                   fileType: SubmissionFileType = CRS703
                                 ): SubmittedReport =
    SubmittedReport(
      fiId = forFiId,
      fiName = fiName,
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
                       reportingYear: Int = year,
                       forFiId: String = fiId
                     ): CheckDraftExistRequest =
    CheckDraftExistRequest(forFiId, regime, reportingYear, reportType)

  private def withHistory(history: ReadSubmissionResponseDetails): Unit =
    when(mockSubmissionHistoryService.getSubmissionHistory(any())(any())).thenReturn(Future.successful(history))

  private def withSavedAnswers(answers: UserAnswers): Unit =
    when(mockDatabaseConnector.get()(any())).thenReturn(Future.successful(Some(answers)))

  private def withNoSavedAnswers(): Unit =
    when(mockDatabaseConnector.get()(any())).thenReturn(Future.successful(None))

  private def withDraftFor(reportId: ReportId): UserAnswers =
    emptyUserAnswers.withPage(DraftReportTypePage(reportId), NilReport)

  "CheckDraftExistService.draftExistRedirect" - {

    "must look the submission history up with the FI id" in {
      withNoSavedAnswers()
      withHistory(historyOf())

      service.draftExistRedirect(request(NilReport)).futureValue

      verify(mockSubmissionHistoryService).getSubmissionHistory(eqTo(fiId))(any())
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

      val notMatching: Seq[(String, SubmittedReport)] = Seq(
        "the matching submission is a new information report" -> submittedReportWith(isNilReport = false, fileType = CRS701),
        "the nil report is for a different reporting year"    -> submittedReportWith(reportingYear = (year - 1).toString),
        "the nil report is for a different regime"            -> submittedReportWith(regime = FATCA),
        "the nil report belongs to a different FI"            -> submittedReportWith(forFiId = "other-fi"),
        "the nil report failed"                               -> submittedReportWith(submissionStatus = FAILED)
      )

      notMatching.foreach {
        case (reason, report) =>
          s"must return None when $reason" in {
            withHistory(historyOf(report))

            service.draftExistRedirect(request(NilReport)).futureValue mustBe None
          }
      }

      "must return None without looking for a saved draft when there is no submission history" in {
        withHistory(historyOf())

        service.draftExistRedirect(request(NilReport)).futureValue mustBe None

        verify(mockDatabaseConnector, never()).get()(any())
      }
    }

    "for an information report" - {

      Seq(PASSED, PENDING).foreach {
        status =>
          s"must redirect to the under construction page when a $status new information report exists for the FI, year and regime" in {
            withHistory(historyOf(submittedReportWith(isNilReport = false, fileType = CRS701, submissionStatus = status)))

            service.draftExistRedirect(request(Information)).futureValue mustBe
              Some(Redirect(controllers.routes.UnderConstructionController.onPageLoad()))
          }
      }

      "must redirect to the under construction page when a FATCA new information report exists for the FI, year and regime" in {
        withHistory(historyOf(submittedReportWith(isNilReport = false, fileType = FATCA1, regime = FATCA)))

        service.draftExistRedirect(request(Information, regime = FATCA)).futureValue mustBe
          Some(Redirect(controllers.routes.UnderConstructionController.onPageLoad()))
      }

      "must not look for a saved draft when a new information report already exists" in {
        withHistory(historyOf(submittedReportWith(isNilReport = false, fileType = CRS701)))

        service.draftExistRedirect(request(Information)).futureValue

        verify(mockDatabaseConnector, never()).get()(any())
      }

      "must redirect to the draft already saved page when a draft exists for the report" in {
        withHistory(historyOf())
        withSavedAnswers(withDraftFor(request(Information).toReportId))

        service.draftExistRedirect(request(Information)).futureValue mustBe
          Some(Redirect(controllers.manual.routes.DraftAlreadySavedController.onPageLoad(NormalMode)))
      }

      "must return None when a draft exists only for a different report" in {
        withHistory(historyOf())
        withSavedAnswers(withDraftFor(request(Information).toReportId.copy(fiId = "other-fi")))

        service.draftExistRedirect(request(Information)).futureValue mustBe None
      }

      "must return None when there is no saved draft" in {
        withHistory(historyOf())
        withNoSavedAnswers()

        service.draftExistRedirect(request(Information)).futureValue mustBe None
      }

      val notMatching: Seq[(String, SubmittedReport)] = Seq(
        "the matching submission is a nil report"        -> submittedReportWith(isNilReport = true),
        "the matching submission is not new information" -> submittedReportWith(isNilReport = false, fileType = CRS702),
        "the new information report is for a different reporting year" -> submittedReportWith(isNilReport = false,
          fileType = CRS701,
          reportingYear = (year - 1).toString
        ),
        "the new information report is for a different regime" -> submittedReportWith(isNilReport = false, fileType = CRS701, regime = FATCA),
        "the new information report belongs to a different FI" -> submittedReportWith(isNilReport = false, fileType = CRS701, forFiId = "other-fi"),
        "the new information report failed"                    -> submittedReportWith(isNilReport = false, fileType = CRS701, submissionStatus = FAILED)
      )

      notMatching.foreach {
        case (reason, report) =>
          s"must return None when $reason and there is no saved draft" in {
            withHistory(historyOf(report))
            withNoSavedAnswers()

            service.draftExistRedirect(request(Information)).futureValue mustBe None
          }
      }
    }

    "when the submission history cannot be loaded" - {

      Seq(NilReport, Information).foreach {
        reportType =>
          s"must redirect to journey recovery for a $reportType report" in {
            when(mockSubmissionHistoryService.getSubmissionHistory(any())(any()))
              .thenReturn(Future.failed(new InternalServerException("submission history unavailable")))

            service.draftExistRedirect(request(reportType)).futureValue mustBe
              Some(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
          }
      }
    }

    "when the saved answers cannot be read" - {

      "must redirect to journey recovery for an information report" in {
        withHistory(historyOf())
        when(mockDatabaseConnector.get()(any()))
          .thenReturn(Future.failed(new InternalServerException("unable to read saved answers")))

        service.draftExistRedirect(request(Information)).futureValue mustBe
          Some(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
      }
    }
  }

  "CheckDraftExistService.createAndRemoveDraft" - {

    "must remove the existing draft and record the FI name and draft report type" in {
      val report      = request(Information).toReportId
      val otherReport = report.copy(fiId = "other-fi")

      val existing = emptyUserAnswers
        .withPage(DraftReportTypePage(report), NilReport)
        .withPage(DraftAlreadySavedPage()(report), true)
        .withPage(DraftReportTypePage(otherReport), NilReport)

      withSavedAnswers(existing)
      when(mockDatabaseConnector.set(any())(any())).thenReturn(Future.successful(()))

      service.createAndRemoveDraft("FATCAID", report, fiName, Information).futureValue

      val saved = ArgumentCaptor.forClass(classOf[UserAnswers])
      verify(mockDatabaseConnector).set(saved.capture())(any())

      saved.getValue.get(DraftAlreadySavedPage()(report)) mustBe None
      saved.getValue.get(FINamePage()(report)) mustBe Some(fiName)
      saved.getValue.get(DraftReportTypePage(report)) mustBe Some(Information)

      saved.getValue.get(DraftReportTypePage(otherReport)) mustBe Some(NilReport)
    }

    "must start from empty answers when no draft has been saved" in {
      val report = request(Information).toReportId

      withNoSavedAnswers()
      when(mockDatabaseConnector.set(any())(any())).thenReturn(Future.successful(()))

      service.createAndRemoveDraft("FATCAID", report, fiName, Information).futureValue

      val saved = ArgumentCaptor.forClass(classOf[UserAnswers])
      verify(mockDatabaseConnector).set(saved.capture())(any())

      saved.getValue.get(FINamePage()(report)) mustBe Some(fiName)
      saved.getValue.get(DraftReportTypePage(report)) mustBe Some(Information)
      saved.getValue.get(DraftAlreadySavedPage()(report)) mustBe None
    }

    "must fail when the saved answers cannot be read" in {
      val report = request(Information).toReportId

      when(mockDatabaseConnector.get()(any()))
        .thenReturn(Future.failed(new InternalServerException("unable to read saved answers")))

      service.createAndRemoveDraft("FATCAID", report, fiName, Information).failed.futureValue mustBe
        a[InternalServerException]

      verify(mockDatabaseConnector, never()).set(any())(any())
    }

    "must fail when the updated answers cannot be saved" in {
      val report = request(Information).toReportId

      withNoSavedAnswers()
      when(mockDatabaseConnector.set(any())(any()))
        .thenReturn(Future.failed(new InternalServerException("unable to save answers")))

      service.createAndRemoveDraft("FATCAID", report, fiName, Information).failed.futureValue mustBe
        a[InternalServerException]
    }
  }
}
