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

import models.viewModels.manual.cpso.{CPSOId, ControllingOrSubstantialOwner, ControllingOrSubstantialOwners}
import models.viewModels.*
import models.{ReportId, UserAnswers}
import pages.manual.account.AccountsPage
import pages.manual.accountHolders.AccountPage
import pages.manual.cpso.CpsoAccountHolderIdsPage

private[manual] case class GroupedAccount(
  account: Account,
  accountHolders: Seq[(AccountHolderId, AccountHolder)],
  cpsosByAccountHolder: Map[AccountHolderId, Seq[(CPSOId, ControllingOrSubstantialOwner)]]
)

private[manual] object AccountReportGrouping {

  def groupedAccounts(userAnswers: UserAnswers)(implicit reportId: ReportId): Seq[GroupedAccount] = {
    val accountHoldersByAccount = accountHoldersForEachAccount(userAnswers)

    accountsInCreationOrder(userAnswers).map {
      account =>
        val accountHolders = accountHoldersByAccount.getOrElse(account.accountId, Seq.empty)

        GroupedAccount(
          account = account,
          accountHolders = accountHolders,
          cpsosByAccountHolder = cpsosGroupedByAccountHolder(userAnswers, accountHolders.map(_._1))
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

  private def cpsosGroupedByAccountHolder(
    userAnswers: UserAnswers,
    accountHolderIds: Seq[AccountHolderId]
  )(implicit reportId: ReportId): Map[AccountHolderId, Seq[(CPSOId, ControllingOrSubstantialOwner)]] = {
    val accountHolderIdSet = accountHolderIds.toSet

    ControllingOrSubstantialOwners
      .existingCpsos(userAnswers)
      .sortBy(
        (cpsoId, cpso) => (cpso.creationDateTime, cpsoId.value)
      )
      .flatMap {
        (cpsoId, cpso) =>
          linkedAccountHolderIds(userAnswers, cpsoId)
            .filter(accountHolderIdSet.contains)
            .toSeq
            .map(
              accountHolderId => accountHolderId -> (cpsoId -> cpso)
            )
      }
      .groupBy(_._1)
      .view
      .mapValues(
        _.map(_._2)
      )
      .toMap
  }

  private def linkedAccountHolderIds(userAnswers: UserAnswers, cpsoId: CPSOId)(implicit reportId: ReportId): Set[AccountHolderId] =
    userAnswers
      .get(CpsoAccountHolderIdsPage(cpsoId, reportId))
      .getOrElse(Set.empty[AccountHolderId])
}
