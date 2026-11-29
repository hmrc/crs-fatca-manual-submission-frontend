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

import models.manual.account.report.GroupedAccount
import models.viewModels.manual.cpso.{CPSOId, ControllingOrSubstantialOwner, ControllingOrSubstantialOwners}
import models.viewModels.*
import models.{ReportId, UserAnswers}
import pages.manual.account.AccountsPage
import pages.manual.accountHolders.AccountPage
import pages.manual.cpso.CpsoAccountHolderIdsPage

/** An account with the account holders linked to it and the CP-SOs of those account holders. */
private[manual] case class GroupedAccount(
  account: Account,
  accountHolders: Seq[(AccountHolderId, AccountHolder)],
  cpsos: Seq[(CPSOId, ControllingOrSubstantialOwner)]
)

/** The grouping shared by [[AccountReport]] (full details) and [[AccountReportRef]] (ids only).
  *
  * A CP-SO is not linked to an account directly: it is linked to one or more account holders (cp-so/<id>/accountHolders), so it belongs to every account that
  * holds one of those account holders. Accounts, account holders and CP-SOs are ordered by creation date (then id), so the output is deterministic.
  */
private[manual] object AccountReportGrouping {

  def groupedAccounts(userAnswers: UserAnswers)(implicit reportId: ReportId): Seq[GroupedAccount] = {
    val accountHoldersByAccount = accountHoldersForEachAccount(userAnswers)

    accountsInCreationOrder(userAnswers).map {
      account =>
        val accountHolders = accountHoldersByAccount.getOrElse(account.accountId, Seq.empty)

        GroupedAccount(
          account = account,
          accountHolders = accountHolders,
          cpsos = cpsosForAccountHolders(userAnswers, accountHolders.map(_._1))
        )
    }
  }

  private def accountsInCreationOrder(userAnswers: UserAnswers)(implicit reportId: ReportId): Seq[Account] =
    userAnswers
      .get(AccountsPage(reportId))
      .map(_.accounts.values.toSeq)
      .getOrElse(Seq.empty)
      .sortBy(
        account => (account.creationDateTime, account.accountId.value)
      )

  /** account -> the account holders that list it, in the order the account holders were added. */
  private def accountHoldersForEachAccount(userAnswers: UserAnswers)(implicit reportId: ReportId): Map[AccountId, Seq[(AccountHolderId, AccountHolder)]] =
    AccountHolders
      .existingAccountHolders(userAnswers)
      .sortBy(
        (accountHolderId, accountHolder) => (accountHolder.creationDateTime, accountHolderId.value)
      )
      .flatMap {
        case (accountHolderId, accountHolder) =>
          linkedAccountIds(userAnswers, accountHolderId).toSeq.map(
            accountId => accountId -> (accountHolderId -> accountHolder)
          )
      }
      .groupBy(_._1)
      .view
      .mapValues(
        _.map(_._2)
      )
      .toMap

  private def linkedAccountIds(userAnswers: UserAnswers, accountHolderId: AccountHolderId)(implicit reportId: ReportId): Set[AccountId] =
    userAnswers
      .get(AccountPage(reportId, accountHolderId))
      .getOrElse(Set.empty[AccountId])

  /** The CP-SOs linked to any of the given account holders, in creation order. */
  private def cpsosForAccountHolders(
    userAnswers: UserAnswers,
    accountHolderIds: Seq[AccountHolderId]
  )(implicit reportId: ReportId): Seq[(CPSOId, ControllingOrSubstantialOwner)] = {
    val accountHolderIdSet = accountHolderIds.toSet

    ControllingOrSubstantialOwners
      .existingCpsos(userAnswers)
      .sortBy(
        (cpsoId, cpso) => (cpso.creationDateTime, cpsoId.value)
      )
      .filter(
        (cpsoId, _) => linkedAccountHolderIds(userAnswers, cpsoId).exists(accountHolderIdSet.contains)
      )
  }

  private def linkedAccountHolderIds(userAnswers: UserAnswers, cpsoId: CPSOId)(implicit reportId: ReportId): Set[AccountHolderId] =
    userAnswers
      .get(CpsoAccountHolderIdsPage(cpsoId, reportId))
      .getOrElse(Set.empty[AccountHolderId])
}
