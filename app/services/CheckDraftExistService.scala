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

import models.SubmissionsConstants.FAILED
import models.{NormalMode, SubmittedReport, TypeOfReport}
import models.TypeOfReport.{Information, NilReport}
import models.manual.CheckDraftExistRequest
import play.api.Logging
import play.api.mvc.Result
import play.api.mvc.Results.Redirect
import uk.gov.hmrc.http.HeaderCarrier

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class CheckDraftExistService @Inject() (submissionHistoryService: SubmissionHistoryService) extends Logging {

  def draftExistRedirect(checkDraftExistRequest: CheckDraftExistRequest)(implicit
    hc: HeaderCarrier,
    ec: ExecutionContext
  ): Future[Option[Result]] =
    submissionHistoryService
      .getSubmissionHistory(checkDraftExistRequest.fiId)
      .flatMap {
        response =>
          checkDraftExistRequest.reportType match {
            case NilReport =>
              val nilList = response.submissionsList.filter {
                report =>
                  report.isNilReport && validateReportExist(report, checkDraftExistRequest)
              }
              if (nilList.nonEmpty) {
                Future.successful(Some(Redirect(controllers.manual.routes.NilReportAlreadySentController.onPageLoad())))
              } else Future.successful(None)
            case Information =>
              val newInfoList = response.submissionsList.filter {
                report =>
                  !report.isNilReport && validateReportExist(report, checkDraftExistRequest)
              }

              if (newInfoList.nonEmpty) {
                Future.successful(Some(Redirect(controllers.manual.routes.DraftAlreadySavedController.onPageLoad(NormalMode))))
              } else Future.successful(None)
          }
      }
      .recover {
        case e =>
          logger.error(s"no data found for ${checkDraftExistRequest.fiId} ${e.getMessage}")
          Some(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
      }

  private def validateReportExist(report: SubmittedReport, checkDraftExistRequest: CheckDraftExistRequest): Boolean = {
    val fiIdsEqual         = report.fiId == checkDraftExistRequest.fiId
    val reportingYearEqual = report.reportingYear.toInt == checkDraftExistRequest.reportingYear
    val regimeEqual        = report.regime == checkDraftExistRequest.regime

    fiIdsEqual && reportingYearEqual && regimeEqual && report.submissionStatus != FAILED
  }

}
