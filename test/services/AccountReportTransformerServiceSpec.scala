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
import models.SubmissionsConstants.FATCA
import models.manual.AccountType.{CrsAccount, FatcaAccount}
import models.manual.accountHolders.AccountHolderTypes.{OwnerDocumentedForeignFinancialInstitution, PassiveNonFinancialWithOneOrMoreControllingPerson}
import models.manual.accountHolders.IndividualOrOrganisation.{Individual as HolderIndividual, Organisation as HolderOrganisation}
import models.manual.accountHolders.*
import models.manual.account.{AccountPayment, AccountPaymentsAmount, PaymentType, WasAccountOpen, WhatAccountType}
import models.manual.cpso.IndividualOrOrganisation.Individual as CpsoIndividual
import models.manual.cpso.{ControllingPersonType, ControllingPersonTypes, CpsoSelfCertification, IndividualName as CpsoIndividualName}
import models.manual.TaxResidentInformation
import models.response.Country
import models.viewModels.manual.cpso.{CPSOId, ControllingOrSubstantialOwner, ControllingOrSubstantialOwners}
import models.viewModels.{Account, AccountHolder, AccountHolderId, AccountHolders, AccountId, Accounts}
import models.{AccountBalance, AddressNonUk, Currency, NumberType, ReportId, UserAnswers}
import pages.manual.account.AccountsPage
import pages.manual.accountHolders.{AccountHoldersPage, AccountPage}
import pages.manual.cpso.{ControllingOrSubstantialOwnersPage, CpsoAccountHolderIdsPage}
import utils.manual.MissingField

class AccountReportTransformerServiceSpec extends SpecBase {

  private val service = new AccountReportTransformerService()

  private val fatcaReportId = reportId.copy(regime = FATCA)

  private val residency = TaxResidentInformation(
    Country("GB", "United Kingdom"),
    hasTaxIdentificationNumber = Some(true),
    taxIdentifierNumber = Some("12345")
  )

  private val nonUkAddress = AddressNonUk(addressLine1 = "1 Street", None, "", None, None, "ZW")

  private def account(id: String = "49"): Account =
    Account(
      haveNumber = Some(true),
      numberType = Some(NumberType.Iban),
      whatIsAccountNumber = Some("GB33BUKB20201555555555"),
      whatAccountType = Some(WhatAccountType.Depository),
      accountId = AccountId(id),
      isUndocumentedAccount = Some(false),
      isDormantAccount = Some(false),
      accountClosed = Some(false),
      havePayments = Some(true),
      wasAccountOpen = Some(WasAccountOpen.No),
      accountPayments = Some(
        Seq(AccountPayment(PaymentType.CRSInterest, Some(AccountPaymentsAmount(Currency("GBP", "Pound"), "10"))))
      ),
      whatWasTheAccountBalance = Some(AccountBalance(Currency("GBP", "Pound"), "100"))
    )

  private def individualHolder(): AccountHolder =
    AccountHolder(
      individualOrOrganisation = Some(HolderIndividual),
      individualName = Some(IndividualName("Thando", "Mafela")),
      areTheyBasedInTheUk = Some(false),
      addressNonUk = Some(nonUkAddress),
      selfCertification = Some(SelfCertification.Yes),
      taxResidentCountries = Some(Seq(residency))
    )

  private def organisationHolder(
    accountHolderType: AccountHolderTypes = PassiveNonFinancialWithOneOrMoreControllingPerson,
    selfCertification: Option[SelfCertification] = Some(SelfCertification.Yes)
  ): AccountHolder =
    AccountHolder(
      individualOrOrganisation = Some(HolderOrganisation),
      organisationName = Some("Alpha Holdings"),
      accountHolderType = Some(accountHolderType),
      areTheyBasedInTheUk = Some(false),
      addressNonUk = Some(nonUkAddress),
      selfCertification = selfCertification,
      taxResidentCountries = Some(Seq(residency))
    )

  private def cpso(): ControllingOrSubstantialOwner =
    ControllingOrSubstantialOwner(
      individualOrOrganisation = Some(CpsoIndividual),
      individualName = Some(CpsoIndividualName("Constance", "Mlagami")),
      areTheyBasedInTheUk = Some(false),
      addressNonUk = Some(nonUkAddress),
      selfCertification = Some(CpsoSelfCertification.Yes),
      controllingPersonType = Some(ControllingPersonTypes(Seq(ControllingPersonType.OwnershipOfLegalPerson))),
      taxResidentCountries = Some(Seq(residency))
    )

  private def answersWith(
    accounts: Seq[Account] = Seq.empty,
    accountHolders: Seq[(AccountHolderId, AccountHolder)] = Seq.empty,
    accountsByAccountHolder: Map[AccountHolderId, Set[AccountId]] = Map.empty,
    cpsos: Seq[(CPSOId, ControllingOrSubstantialOwner)] = Seq.empty,
    accountHoldersByCpso: Map[CPSOId, Set[AccountHolderId]] = Map.empty,
    report: ReportId = reportId
  ): UserAnswers = {
    val withCollections = emptyUserAnswers
      .withPage(
        AccountsPage(report),
        Accounts(
          currentAccountId = accounts.headOption.map(_.accountId),
          accounts = accounts
            .map(
              account => account.accountId.value -> account
            )
            .toMap
        )
      )
      .withPage(AccountHoldersPage()(using report),
                AccountHolders(None,
                               accountHolders
                                 .map(
                                   (id, holder) => id.value -> holder
                                 )
                                 .toMap
                )
      )
      .withPage(
        ControllingOrSubstantialOwnersPage()(using report),
        ControllingOrSubstantialOwners(None,
                                       cpsos
                                         .map(
                                           (id, cpso) => id.value -> cpso
                                         )
                                         .toMap
        )
      )

    val withAccountLinks = accountsByAccountHolder.foldLeft(withCollections) {
      case (updated, (accountHolderId, accountIds)) => updated.withPage(AccountPage(report, accountHolderId), accountIds)
    }

    accountHoldersByCpso.foldLeft(withAccountLinks) {
      case (updated, (cpsoId, accountHolderIds)) => updated.withPage(CpsoAccountHolderIdsPage(cpsoId, report), accountHolderIds)
    }
  }

  "AccountReportTransformerService.getTransformedAccountReports" - {

    "must transform a CRS account with its holder and CP-SOs" in {
      val answers = answersWith(
        accounts = Seq(account("49")),
        accountHolders = Seq(AccountHolderId("98") -> organisationHolder()),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49"))),
        cpsos = Seq(CPSOId("29") -> cpso()),
        accountHoldersByCpso = Map(CPSOId("29") -> Set(AccountHolderId("98")))
      )

      val result = service.getTransformedAccountReports(answers, reportId).getOrElse(fail("expected the reports to be transformed"))

      result must have size 1
      result.head.account mustBe a[CrsAccount]
      result.head.orgAccountHolders.map(_.name) mustBe Seq("Alpha Holdings")
      result.head.individualAccountHolders mustBe empty
      result.head.individualCpsos.map(_.firstName) mustBe Seq("Constance")
      result.head.orgCpsos mustBe empty
    }

    "must produce one transformed report per account holder of a joint account" in {
      val answers = answersWith(
        accounts = Seq(account("49")),
        accountHolders = Seq(
          AccountHolderId("75") -> individualHolder(),
          AccountHolderId("98") -> organisationHolder()
        ),
        accountsByAccountHolder = Map(
          AccountHolderId("75") -> Set(AccountId("49")),
          AccountHolderId("98") -> Set(AccountId("49"))
        ),
        cpsos = Seq(CPSOId("29") -> cpso()),
        accountHoldersByCpso = Map(CPSOId("29") -> Set(AccountHolderId("98")))
      )

      val result = service.getTransformedAccountReports(answers, reportId).getOrElse(fail("expected the reports to be transformed"))

      result must have size 2
      result.flatMap(_.individualAccountHolders.map(_.firstName)) mustBe Seq("Thando")
      result.flatMap(_.orgAccountHolders.map(_.name)) mustBe Seq("Alpha Holdings")
      result.flatMap(_.individualCpsos.map(_.firstName)) mustBe Seq("Constance")
    }

    "must map an organisation FATCA account holder to a FatcaAccountHolder" in {
      val answers = answersWith(
        accounts = Seq(account("49")),
        accountHolders = Seq(
          AccountHolderId("98") -> organisationHolder(
            accountHolderType = OwnerDocumentedForeignFinancialInstitution,
            selfCertification = None
          )
        ),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49"))),
        report = fatcaReportId
      )

      val result = service.getTransformedAccountReports(answers, fatcaReportId).getOrElse(fail("expected the reports to be transformed"))

      result.head.account mustBe a[FatcaAccount]
      result.head.orgAccountHolders.map(_.name) mustBe Seq("Alpha Holdings")
    }

    "must fail with the first mapping error" in {
      val answers = answersWith(
        accounts = Seq(account("49")),
        accountHolders = Seq(AccountHolderId("98") -> organisationHolder().copy(addressNonUk = None)),
        accountsByAccountHolder = Map(AccountHolderId("98") -> Set(AccountId("49")))
      )

      service.getTransformedAccountReports(answers, reportId) mustBe Left(MissingField("AccountHolder missing address"))
    }

    "must return no reports when the report has no accounts" in {
      service.getTransformedAccountReports(emptyUserAnswers, reportId) mustBe Right(Seq.empty)
    }

    "must return no reports when no account holder is linked to an account" in {
      val answers = answersWith(
        accounts = Seq(account("49")),
        accountHolders = Seq(AccountHolderId("98") -> organisationHolder())
      )

      service.getTransformedAccountReports(answers, reportId) mustBe Right(Seq.empty)
    }
  }
}
