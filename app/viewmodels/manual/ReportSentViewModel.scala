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

package viewmodels.manual

import models.fileDetails.FileDetails
import models.requests.reportTypeInformationMessage
import models.response.FIDetail
import play.api.i18n.Messages
import uk.gov.hmrc.govukfrontend.views.Aliases.{Text, Value}
import uk.gov.hmrc.govukfrontend.views.viewmodels.summarylist.{Key, SummaryList, SummaryListRow}

case class ReportSentViewModel(summaryRows: SummaryList,
                               emailContent: String,
                               showElectionsContent: Boolean,
                               reportingYear: Int,
                               fiId: String,
                               fiName: String,
                               regime: String,
                               submitted: String
)

object ReportSentViewModel {

  def getSummaryRows(fiDetail: FIDetail, submittedFileDetails: FileDetails, isNilReport: Boolean)(implicit messages: Messages): SummaryList = {
    val msgRefKey = if (isNilReport) "reportSent.messageRefId.value.nil" else "reportSent.messageRefId.value.new"
    SummaryList(
      rows = Seq(
        SummaryListRow(
          key = Key(
            content = Text(messages("reportSent.reportInformation.key")),
            classes = "govuk-file-confirmation__key"
          ),
          value = Value(content = Text(reportTypeInformationMessage(submittedFileDetails.reportType)))
        ),
        SummaryListRow(
          key = Key(
            content = Text(messages("reportSent.messageRefId.key")),
            classes = "govuk-file-confirmation__key"
          ),
          value = Value(content = Text(messages(msgRefKey, submittedFileDetails.messageRefId)))
        ),
        SummaryListRow(
          key = Key(
            content = Text(messages("reportSent.financialInstitution.key")),
            classes = "govuk-file-confirmation__key"
          ),
          value = Value(content = Text(fiDetail.FIName))
        ),
        SummaryListRow(
          key = Key(
            content = Text(messages("reportSent.reportingPeriod.key")),
            classes = "govuk-file-confirmation__key"
          ),
          value = Value(content = Text(messages("reportSent.reportingPeriod.value", submittedFileDetails.reportingPeriod.getYear.toString)))
        )
      )
    )
  }

  def getEmailConfirmationMessage(isFiUser: Boolean, emailRecipients: Seq[String]): String = {
    val regFirstEmail: String          = emailRecipients.headOption.getOrElse("")
    val regSecondEmail: Option[String] = emailRecipients.lift(1)
    val fiFirstEmail: Option[String]   = emailRecipients.lift(2)
    val fiSecondEmail: Option[String]  = emailRecipients.lift(3)

    if (isFiUser) { getEmailsForFiIsUser(regFirstEmail, regSecondEmail) }
    else { getEmailsForFiIsNotUser(regFirstEmail, regSecondEmail, fiFirstEmail, fiSecondEmail) }
  }

  private def getEmailsForFiIsNotUser(regFirstEmail: String,
                                      regSecondEmail: Option[String],
                                      fiFirstEmail: Option[String],
                                      fiSecondEmail: Option[String]
  ): String =
    (fiFirstEmail, regSecondEmail, fiSecondEmail) match {
      case (Some(fiFirst), Some(regSec), Some(fiSec)) => s"$regFirstEmail, $regSec, $fiFirst and $fiSec"
      case (Some(fiFirst), Some(regSec), None)        => s"$regFirstEmail, $regSec and $fiFirst"
      case (Some(fiFirst), None, Some(fiSec))         => s"$regFirstEmail, $fiFirst and $fiSec"
      case (Some(fiFirst), None, None)                => s"$regFirstEmail and $fiFirst"
      case (None, Some(regSec), Some(fiSec))          => s"$regFirstEmail, $regSec and $fiSec"
      case (None, Some(regSec), None)                 => s"$regFirstEmail and $regSec"
      case (None, None, Some(fiSec))                  => s"$regFirstEmail and $fiSec"
      case (None, None, None)                         => s"$regFirstEmail"
    }

  private def getEmailsForFiIsUser(regFirstEmail: String, regSecondEmail: Option[String]): String =
    regSecondEmail match {
      case Some(regSecEmail) => s"$regFirstEmail and $regSecEmail"
      case None              => s"$regFirstEmail"
    }

}
