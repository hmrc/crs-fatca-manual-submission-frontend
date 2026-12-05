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
      individualName = Some(IndividualName(name, "")),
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
      val theCpso    = cpso("Heavenly")

      val answers = answersWith(
        accounts = Seq(theAccount),
        accountHolders = Seq(AccountHolderId("98") -> theHolder),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49"))),
        cpsos = Seq(CPSOId("29") -> theCpso),
        accountHoldersByCpso = Map(CPSOId("29") -> Set(AccountHolderId("98")))
      )

      val result = AccountReport.accountReports(answers, reportId)

      result.map(_.account) mustBe Seq(theAccount)
      result.map(_.accountHolder.getName()) mustBe Seq("Alpha Holdings")
      result.flatMap(_.cpsos.map(_.name)) mustBe Seq("Heavenly")
    }

    "must repeat the account holder and CP-SO details under every account it is linked to" in {
      val firstAccount  = account("49")
      val secondAccount = account("76")
      val theHolder     = accountHolder("Alpha Holdings")
      val theCpso       = cpso("Heavenly")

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
          report.accountHolder.getName() mustBe "Alpha Holdings"
          report.cpsos.map(_.name) mustBe Seq("Heavenly")
      }
    }

    "must create two entries when we have an account linked to two account holders. Each account holder should have its child cpso" in {
      val parentAccountHolder = account("49")
      val accountHolderAlpha  = accountHolder("Alpha Holdings")
      val accountHolderBeta   = accountHolder("Beta Holdings")
      val alphaCpso           = cpso("Alpha Cpso")
      val betaCpso            = cpso("Beta Cpso")

      val answers = answersWith(
        accounts = Seq(parentAccountHolder),
        accountHolders = Seq(AccountHolderId("15") -> accountHolderAlpha, AccountHolderId("20") -> accountHolderBeta),
        accountsByAccountHolder = Map(
          AccountHolderId("15") -> Set(AccountId("49")),
          AccountHolderId("20") -> Set(AccountId("49"))
        ),
        cpsos = Seq(CPSOId("15") -> alphaCpso, CPSOId("20") -> betaCpso),
        accountHoldersByCpso = Map(CPSOId("15") -> Set(AccountHolderId("15")), CPSOId("20") -> Set(AccountHolderId("20")))
      )

      val result = AccountReport.accountReports(answers, reportId)
      result.size mustBe 2
      result.forall(_.account.accountId.value == "49") mustBe true
      result.forall(_.cpsos.size == 1) mustBe true
      result.find(_.accountHolder.organisationName.contains("Alpha Holdings")).get.cpsos.map(_.name) mustBe (Seq("Alpha Cpso"))
      result.find(_.accountHolder.organisationName.contains("Beta Holdings")).get.cpsos.map(_.name) mustBe (Seq("Beta Cpso"))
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

      result.find(_.account.accountId == AccountId("49")).map(_.accountHolder.getName()) mustBe
        Some("Test Holdings")
      result.find(_.account.accountId == AccountId("49")).map(_.cpsos.map(_.name)) mustBe
        Some(Seq("Test Holdings 2"))
      result.find(_.account.accountId == AccountId("76")).map(_.accountHolder.getName()) mustBe
        Some("Test User 1")
      result.find(_.account.accountId == AccountId("76")).map(_.cpsos.map(_.name)) mustBe
        Some(Seq("Test User 2"))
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

      AccountReport.accountReports(answers, reportId).map(_.accountHolder.getName()) mustBe Seq("Alpha Holdings")
    }

    "must not include CP-SOs that are not linked to an account holder" in {
      val answers = answersWith(
        accounts = Seq(account("49")),
        accountHolders = Seq(AccountHolderId("98") -> accountHolder("Alpha Holdings")),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49"))),
        cpsos = Seq(CPSOId("29") -> cpso("Constance"))
      )

      AccountReport.accountReports(answers, reportId).flatMap(_.cpsos) mustBe Seq.empty
      AccountReport.accountReports(answers, reportId).map(_.accountHolder.getName()) mustBe Seq("Alpha Holdings")
    }

    "a report will not be created for accounts without accountHolders" in {
      val answers = answersWith(
        accounts = Seq(
          account("49"),
          account("76"),
          account("99")
        ),
        accountHolders = Seq(
          AccountHolderId("98") -> accountHolder("Account Holder")
        ),
        accountsByAccountHolder = Map(
          AccountHolderId("98") -> Set(AccountId("49"))
        ),
        cpsos = Seq(
          CPSOId("29") -> cpso("CP-SO Ltd")
        ),
        accountHoldersByCpso = Map(
          CPSOId("29") -> Set(AccountHolderId("98"))
        )
      )

      val result = AccountReport.accountReports(answers, reportId)

      result.size mustEqual 1
      result.map(_.account.accountId.value) mustBe Seq("49")
      result.find(_.account.accountId == AccountId("49")).map(_.accountHolder.getName()) mustBe
        Some("Account Holder")
      result.find(_.account.accountId == AccountId("49")).map(_.cpsos.map(_.name)) mustBe
        Some(Seq("CP-SO Ltd"))
    }

    "must return no account reports when the report has no accounts" in {
      AccountReport.accountReports(emptyUserAnswers, reportId) mustBe Seq.empty
    }
  }
}
