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

import models.viewModels.manual.cpso.ControllingOrSubstantialOwner
import models.viewModels.{Account, AccountHolder}
import models.{ReportId, UserAnswers}

case class AccountReport(account: Account, accountHolder: AccountHolder, cpsos: Seq[ControllingOrSubstantialOwner])

object AccountReport {

  def accountReports(userAnswers: UserAnswers, reportId: ReportId): Seq[AccountReport] = {
    implicit val repId: ReportId = reportId
    AccountReportGrouping
      .groupedAccounts(userAnswers)
      .flatMap(
        grouped =>
          grouped.accountHolders.map(
            (accountHolderId, accHolder) =>
              AccountReport(
                account = grouped.account,
                accountHolder = accHolder,
                cpsos = grouped.cpsosByAccountHolder.getOrElse(accountHolderId, Seq.empty).map(_._2)
              )
          )
      )
  }
}
