package services

import models.SubmissionsConstants.FAILED
import models.{ReportId, TypeOfReport}
import models.TypeOfReport.{Information, NilReport}
import play.api.{Logger, Logging}
import play.api.mvc.Result
import play.api.mvc.Results.Redirect
import uk.gov.hmrc.http.HeaderCarrier

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class CheckDraftExistService @Inject() (submissionHistoryService: SubmissionHistoryService) extends Logging {

  def draftExistRedirect(reportId: ReportId, reportType: TypeOfReport)(implicit
    hc: HeaderCarrier,
    ec: ExecutionContext
  ): Future[Option[Result]] =
    submissionHistoryService
      .getSubmissionHistory(reportId.fiId)
      .flatMap {
        response =>
          reportType match {
            case NilReport =>
              val nilList = response.submissionsList.filter {
                report =>
                  report.isNilReport && report.fiId == reportId.fiId &&
                  report.reportingYear.toInt == reportId.reportingYear && report.regime == reportId.regime &&
                  report.submissionStatus != FAILED
              }
              if (nilList.nonEmpty) {
                Future.successful(Some(Redirect(controllers.manual.routes.NilReportAlreadySentController.onPageLoad())))
              } else Future.successful(None)
            case Information =>
              Future.successful(None)
          }
      }
      .recover {
        case e =>
          logger.error(s"no data found for ${reportId.fiId} ${e.getMessage}")
          Some(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
      }

}
