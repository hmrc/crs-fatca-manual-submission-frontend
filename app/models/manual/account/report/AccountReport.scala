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

package models.manual.account.report

import models.manual.account.report.{AccountReport, AccountReportGrouping}
import models.viewModels.manual.cpso.ControllingOrSubstantialOwner
import models.viewModels.{Account, AccountHolder}
import models.{ReportId, UserAnswers}

case class AccountReport(account: Account, accountHolders: Seq[AccountHolder], cpsos: Seq[ControllingOrSubstantialOwner])

object AccountReport {

  // Every account of the report with its full details, the full details of the account holders linked
  // to it and the full details of their CP-SOs, so building the XML needs no further lookups.
  //
  def accountReports(userAnswers: UserAnswers)(implicit reportId: ReportId): Seq[AccountReport] =
    AccountReportGrouping
      .groupedAccounts(userAnswers)
      .map(
        grouped =>
          AccountReport(
            account = grouped.account,
            accountHolders = grouped.accountHolders.map(_._2),
            cpsos = grouped.cpsos.map(_._2)
          )
      )
}
