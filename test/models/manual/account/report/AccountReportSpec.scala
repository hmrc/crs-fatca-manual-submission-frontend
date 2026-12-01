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

import base.SpecBase
import models.manual.accountHolders.IndividualOrOrganisation.Organisation
import models.manual.cpso.IndividualName
import models.viewModels.manual.cpso.{CPSOId, ControllingOrSubstantialOwner, ControllingOrSubstantialOwners}
import models.viewModels.{Account, AccountHolder, AccountHolderId, AccountHolders, AccountId, Accounts}
import models.UserAnswers
import pages.manual.account.AccountsPage
import pages.manual.accountHolders.{AccountHoldersPage, AccountPage}
import pages.manual.cpso.{ControllingOrSubstantialOwnersPage, CpsoAccountHolderIdsPage}

import java.time.Instant

class AccountReportSpec extends SpecBase {

  private val oldestCreated = Instant.parse("2026-11-27T22:24:56Z")
  private val middleCreated = Instant.parse("2026-11-27T22:26:40Z")
  private val newestCreated = Instant.parse("2026-11-27T22:28:30Z")

  private def account(id: String, creationDateTime: Option[Instant] = None): Account =
    Account(
      whatIsAccountNumber = Some(s"ACC-$id"),
      accountId = AccountId(id),
      creationDateTime = creationDateTime
    )

  private def accountHolder(name: String, creationDateTime: Option[Instant] = None): AccountHolder =
    AccountHolder(
      individualOrOrganisation = Some(Organisation),
      organisationName = Some(name),
      creationDateTime = creationDateTime
    )

  private def cpso(name: String, creationDateTime: Option[Instant] = None): ControllingOrSubstantialOwner =
    ControllingOrSubstantialOwner(
      individualName = Some(IndividualName(name, "Holder")),
      creationDateTime = creationDateTime
    )

  private def answersWith(
    accounts: Seq[Account] = Seq.empty,
    accountHolders: Seq[(AccountHolderId, AccountHolder)] = Seq.empty,
    accountsByAccountHolder: Map[AccountHolderId, Set[AccountId]] = Map.empty,
    cpsos: Seq[(CPSOId, ControllingOrSubstantialOwner)] = Seq.empty,
    accountHoldersByCpso: Map[CPSOId, Set[AccountHolderId]] = Map.empty
  ): UserAnswers = {
    val withCollections = emptyUserAnswers
      .withPage(
        AccountsPage(reportId),
        Accounts(
          currentAccountId = accounts.headOption.map(_.accountId),
          accounts = accounts
            .map(
              account => account.accountId.value -> account
            )
            .toMap
        )
      )
      .withPage(AccountHoldersPage(),
                AccountHolders(None,
                               accountHolders
                                 .map(
                                   (id, holder) => id.value -> holder
                                 )
                                 .toMap
                )
      )
      .withPage(
        ControllingOrSubstantialOwnersPage(),
        ControllingOrSubstantialOwners(None,
                                       cpsos
                                         .map(
                                           (id, cpso) => id.value -> cpso
                                         )
                                         .toMap
        )
      )

    val withAccountLinks = accountsByAccountHolder.foldLeft(withCollections) {
      case (updated, (accountHolderId, accountIds)) => updated.withPage(AccountPage(reportId, accountHolderId), accountIds)
    }

    accountHoldersByCpso.foldLeft(withAccountLinks) {
      case (updated, (cpsoId, accountHolderIds)) => updated.withPage(CpsoAccountHolderIdsPage(cpsoId, reportId), accountHolderIds)
    }
  }

  "AccountReport.accountReports" - {

    "must populate an account with its account holder and CP-SO details" in {
      val theAccount = account("49")
      val theHolder  = accountHolder("Alpha Holdings")
      val theCpso    = cpso("Constance")

      val answers = answersWith(
        accounts = Seq(theAccount),
        accountHolders = Seq(AccountHolderId("98") -> theHolder),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49"))),
        cpsos = Seq(CPSOId("29") -> theCpso),
        accountHoldersByCpso = Map(CPSOId("29") -> Set(AccountHolderId("98")))
      )

      val result = AccountReport.accountReports(answers, reportId)

      result.map(_.account) mustBe Seq(theAccount)
      result.flatMap(_.accountHolders.map(_.getName())) mustBe Seq("Alpha Holdings")
      result.flatMap(_.cpsos.map(_.name)) mustBe Seq("Constance Holder")
    }

    "must repeat the account holder and CP-SO details under every account it is linked to" in {
      val firstAccount  = account("49")
      val secondAccount = account("76")
      val theHolder     = accountHolder("Alpha Holdings")
      val theCpso       = cpso("Constance")

      val answers = answersWith(
        accounts = Seq(firstAccount, secondAccount),
        accountHolders = Seq(AccountHolderId("98") -> theHolder),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49"), AccountId("76"))),
        cpsos = Seq(CPSOId("29") -> theCpso),
        accountHoldersByCpso = Map(CPSOId("29") -> Set(AccountHolderId("98")))
      )

      val result = AccountReport.accountReports(answers, reportId)

      result.map(_.account) must contain theSameElementsAs Seq(firstAccount, secondAccount)
      result.foreach {
        report =>
          report.accountHolders.map(_.getName()) mustBe Seq("Alpha Holdings")
          report.cpsos.map(_.name) mustBe Seq("Constance Holder")
      }
    }

    "must only include the CP-SOs of the account holders linked to that account" in {
      val individualHolder   = accountHolder("Test User 1")
      val organisationHolder = accountHolder("Test Holdings")
      val organisationCpso   = cpso("Test Holdings 2")
      val individualCpso     = cpso("Test User 2")

      val answers = answersWith(
        accounts = Seq(account("49"), account("76")),
        accountHolders = Seq(
          AccountHolderId("75") -> individualHolder,
          AccountHolderId("98") -> organisationHolder
        ),
        accountsByAccountHolder = Map(
          AccountHolderId("75") -> Set(AccountId("76")),
          AccountHolderId("98") -> Set(AccountId("49"))
        ),
        cpsos = Seq(CPSOId("29") -> organisationCpso, CPSOId("34") -> individualCpso),
        accountHoldersByCpso = Map(
          CPSOId("29") -> Set(AccountHolderId("98")),
          CPSOId("34") -> Set(AccountHolderId("75"))
        )
      )

      val result = AccountReport.accountReports(answers, reportId)

      result.find(_.account.accountId == AccountId("49")).map(_.accountHolders.map(_.getName())) mustBe
        Some(Seq("Test Holdings"))
      result.find(_.account.accountId == AccountId("49")).map(_.cpsos.map(_.name)) mustBe
        Some(Seq("Test Holdings 2 Holder"))
      result.find(_.account.accountId == AccountId("76")).map(_.accountHolders.map(_.getName())) mustBe
        Some(Seq("Test User 1"))
      result.find(_.account.accountId == AccountId("76")).map(_.cpsos.map(_.name)) mustBe
        Some(Seq("Test User 2 Holder"))
    }

    "must return an account that has no account holder with empty details" in {
      val theAccount = account("49")

      val answers = answersWith(
        accounts = Seq(theAccount),
        accountHolders = Seq(AccountHolderId("98") -> accountHolder("Alpha Holdings"))
      )

      AccountReport.accountReports(answers, reportId) mustBe Seq(
        AccountReport(account = theAccount, accountHolders = Seq.empty, cpsos = Seq.empty)
      )
    }

    "must not include account holders that are not linked to any account" in {
      val answers = answersWith(
        accounts = Seq(account("49")),
        accountHolders = Seq(
          AccountHolderId("75") -> accountHolder("Unlinked Holder"),
          AccountHolderId("98") -> accountHolder("Alpha Holdings")
        ),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49")))
      )

      AccountReport.accountReports(answers, reportId).flatMap(_.accountHolders.map(_.getName())) mustBe Seq("Alpha Holdings")
    }

    "must not include CP-SOs that are not linked to an account holder" in {
      val answers = answersWith(
        accounts = Seq(account("49")),
        accountHolders = Seq(AccountHolderId("98") -> accountHolder("Alpha Holdings")),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49"))),
        cpsos = Seq(CPSOId("29") -> cpso("Constance"))
      )

      AccountReport.accountReports(answers, reportId).flatMap(_.cpsos) mustBe Seq.empty
    }

    "must order accounts, account holders and CP-SOs by creation date" in {
      val answers = answersWith(
        accounts = Seq(
          account("49", creationDateTime = Some(newestCreated)),
          account("76", creationDateTime = Some(oldestCreated)),
          account("99")
        ),
        accountHolders = Seq(
          AccountHolderId("98") -> accountHolder("Newest Holder", creationDateTime = Some(newestCreated)),
          AccountHolderId("75") -> accountHolder("Oldest Holder", creationDateTime = Some(oldestCreated))
        ),
        accountsByAccountHolder = Map(
          AccountHolderId("75") -> Set(AccountId("49")),
          AccountHolderId("98") -> Set(AccountId("49"))
        ),
        cpsos = Seq(
          CPSOId("29") -> cpso("Newest CP-SO", creationDateTime = Some(newestCreated)),
          CPSOId("34") -> cpso("Oldest CP-SO", creationDateTime = Some(middleCreated))
        ),
        accountHoldersByCpso = Map(
          CPSOId("29") -> Set(AccountHolderId("75")),
          CPSOId("34") -> Set(AccountHolderId("75"))
        )
      )

      val result = AccountReport.accountReports(answers, reportId)

      result.map(_.account.accountId.value) mustBe Seq("99", "76", "49")
      result.find(_.account.accountId == AccountId("49")).map(_.accountHolders.map(_.getName())) mustBe
        Some(Seq("Oldest Holder", "Newest Holder"))
      result.find(_.account.accountId == AccountId("49")).map(_.cpsos.map(_.name)) mustBe
        Some(Seq("Oldest CP-SO Holder", "Newest CP-SO Holder"))
    }

    "must return no account reports when the report has no accounts" in {
      AccountReport.accountReports(emptyUserAnswers, reportId) mustBe Seq.empty
    }
  }
}
