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
import models.SubmissionsConstants.{CRS, FATCA}
import models.manual.TaxResidentInformation
import models.manual.accountHolders.{AccountHolderTypes, IndividualName, IndividualOrOrganisation, SelfCertification}
import models.manual.accountHolders.IndividualOrOrganisation.{Individual, Organisation}
import models.manual.filercategory.WhatTypeOfFiler.Foreign
import models.manual.filercategory.WhatTypeOfFilerIsSponsor.ForeignFI
import models.response.{Address, Country}
import models.viewModels.{AccountHolder, AccountHolders, AccountId}
import models.viewModels.TaskStatus.{CannotStartYet, Completed, Incomplete, NotRequired, NotStarted}
import models.{AccountBalance, AddressNonUk, Currency, ReportId, UkAddress}
import org.mockito.Mockito.when
import pages.ReportIdPage
import pages.manual.FINamePage
import pages.manual.account.*
import pages.manual.accountHolders.{AccountHoldersPage, IsAccountHoldersSectionCompletePage}
import pages.manual.cpso.IsCpsoSectionCompletePage
import pages.manual.filercategory.{WhatTypeOfFilerIsSponsorPage, WhatTypeOfFilerPage}
import pages.manual.reportingFI.HaveYouFinishedCheckingFIDetailsPage
import pages.manual.sponsor.*
import services.manual.account.AccountsService

class SendAReportServiceSpec extends SpecBase {

  private val service = new SendAReportService(
    new AccountsService(),
    new CpsoService(),
    new AccountHolderService()
  )

  private val completeOrgAccountHolder = AccountHolder(
    individualOrOrganisation = Some(Organisation),
    organisationName = Some("someOrg"),
    accountHolderType = Some(AccountHolderTypes.PassiveNonFinancialWithOneOrMoreControllingPerson),
    areTheyBasedInTheUk = Some(true),
    addressNonUk = None,
    selfCertification = Some(SelfCertification.Yes),
    taxResidentCountries = Some(
      Seq(TaxResidentInformation(Country.GB, Some(true), Some("someTin")))
    ),
    ukAddressManual = Some(UkAddress("test", None, "test", None, "ABC 123", "GB")),
    account = Some(Seq("accountId")),
    checkEquityInterestTypeRequired = Some(false)
  )

  private val completeIndividualAccountHolder = AccountHolder(
    individualOrOrganisation = Some(Individual),
    individualName = Some(IndividualName("First", "Last")),
    individualHavePlaceOfBirth = Some(false),
    individualHaveDateOfBirth = Some(false),
    areTheyBasedInTheUk = Some(true),
    selfCertification = Some(SelfCertification.Yes),
    taxResidentCountries = Some(
      Seq(TaxResidentInformation(Country.GB, Some(true), Some("someTin")))
    ),
    ukAddressManual = Some(UkAddress("test", None, "test", None, "ABC 123", "GB")),
    account = Some(Seq("accountId")),
    checkEquityInterestTypeRequired = Some(false)
  )

  private def userAnswersWithAccountHolder(accountHolder: AccountHolder) =
    emptyUserAnswers.withPage(
      AccountHoldersPage()(reportId),
      AccountHolders(None, Map("holder-id" -> accountHolder))
    )

  "SendAReportService" - {

    "reportingFIStatus" - {

      "should return incomplete when page is not answered" in {
        service.reportingFIStatus(emptyUserAnswers, reportId) mustBe Incomplete
      }

      "should return incomplete when page is answered as false" in {
        service.reportingFIStatus(
          emptyUserAnswers.withPage(HaveYouFinishedCheckingFIDetailsPage(reportId), false),
          reportId
        ) mustBe Incomplete
      }

      "should return completed when page is answered as true" in {
        service.reportingFIStatus(
          emptyUserAnswers.withPage(HaveYouFinishedCheckingFIDetailsPage(reportId), true),
          reportId
        ) mustBe Completed
      }
    }

    "reporting CPSO Complete Status" - {

      "should return incomplete when page is not answered" in {
        service.reportingCPSOCompleteStatus(emptyUserAnswers, reportId) mustBe Incomplete
      }

      "should return incomplete when page is answered as false even if all CP/SOs are complete" in {
        val answers     = emptyUserAnswers.withPage(IsCpsoSectionCompletePage(reportId), false)
        val cpsoService = mock[CpsoService]

        when(cpsoService.areAllCpsosComplete(answers, reportId)).thenReturn(true)

        val service = new SendAReportService(
          new AccountsService(),
          cpsoService,
          new AccountHolderService()
        )

        service.reportingCPSOCompleteStatus(answers, reportId) mustBe Incomplete
      }

      "should return completed when page is answered as true and all CP/SOs are complete" in {
        val answers     = emptyUserAnswers.withPage(IsCpsoSectionCompletePage(reportId), true)
        val cpsoService = mock[CpsoService]

        when(cpsoService.areAllCpsosComplete(answers, reportId)).thenReturn(true)

        val service = new SendAReportService(
          new AccountsService(),
          cpsoService,
          new AccountHolderService()
        )

        service.reportingCPSOCompleteStatus(answers, reportId) mustBe Completed
      }

      "should return incomplete when page is answered as true but CP/SOs are incomplete" in {
        val answers     = emptyUserAnswers.withPage(IsCpsoSectionCompletePage(reportId), true)
        val cpsoService = mock[CpsoService]

        when(cpsoService.areAllCpsosComplete(answers, reportId)).thenReturn(false)

        val service = new SendAReportService(
          new AccountsService(),
          cpsoService,
          new AccountHolderService()
        )

        service.reportingCPSOCompleteStatus(answers, reportId) mustBe Incomplete
      }
    }

    "accountHoldersCompleteStatus" - {

      "should return not started when there are no account holders" in {
        service.accountHoldersCompleteStatus(emptyUserAnswers, reportId) mustBe NotStarted
      }

      "should return incomplete when account holders exist but the completion page is not answered" in {
        val answers = userAnswersWithAccountHolder(completeOrgAccountHolder)

        service.accountHoldersCompleteStatus(answers, reportId) mustBe Incomplete
      }

      "should return incomplete when page is answered as false" in {
        service.accountHoldersCompleteStatus(
          userAnswersWithAccountHolder(completeOrgAccountHolder)
            .withPage(IsAccountHoldersSectionCompletePage(reportId), false),
          reportId
        ) mustBe Incomplete
      }

      "should return not started when the completion page is true but no holders exist" in {
        service.accountHoldersCompleteStatus(
          emptyUserAnswers.withPage(IsAccountHoldersSectionCompletePage(reportId), true),
          reportId
        ) mustBe NotStarted
      }

      "should return incomplete when the completion page is true but an account holder is incomplete" in {
        val incompleteAccountHolder = completeOrgAccountHolder.copy(individualOrOrganisation = None)

        service.accountHoldersCompleteStatus(
          userAnswersWithAccountHolder(incompleteAccountHolder)
            .withPage(IsAccountHoldersSectionCompletePage(reportId), true),
          reportId
        ) mustBe Incomplete
      }

      "should return completed when the completion page is true and all account holders are complete" in {
        val answers = userAnswersWithAccountHolder(completeOrgAccountHolder)
          .withPage(IsAccountHoldersSectionCompletePage(reportId), true)

        new AccountHolderService().accountHolders(answers)(reportId).map(_._2.getName()) mustBe Seq("someOrg")
        service.accountHoldersCompleteStatus(answers, reportId) mustBe Completed
      }

      "should return completed when the completion page is true and an individual account holder is complete" in {
        service.accountHoldersCompleteStatus(
          userAnswersWithAccountHolder(completeIndividualAccountHolder)
            .withPage(IsAccountHoldersSectionCompletePage(reportId), true),
          reportId
        ) mustBe Completed
      }
    }

    "fillerStatus" - {

      "should return CannotStartYet when haveSponsor page is not answered" in {
        service.fillerStatus(emptyUserAnswers, reportId) mustBe CannotStartYet
      }

      "should return incomplete when WhatTypeOfFilerIsSponsorPage page is not answered" in {
        val answers = emptyUserAnswers.withPage(HaveSponsorPage()(reportId), true)

        service.fillerStatus(answers, reportId) mustBe Incomplete
      }

      "should return incomplete when WhatTypeOfFilerPage page is not answered" in {
        val answers = emptyUserAnswers.withPage(HaveSponsorPage()(reportId), false)

        service.fillerStatus(answers, reportId) mustBe Incomplete
      }

      "should return completed when WhatTypeOfFilerIsSponsorPage page is answered" in {
        val answers = emptyUserAnswers
          .withPage(HaveSponsorPage()(reportId), true)
          .withPage(WhatTypeOfFilerIsSponsorPage()(reportId), ForeignFI)

        service.fillerStatus(answers, reportId) mustBe Completed
      }

      "should return completed when WhatTypeOfFilerPage page is answered" in {
        val answers = emptyUserAnswers
          .withPage(HaveSponsorPage()(reportId), false)
          .withPage(WhatTypeOfFilerPage()(reportId), Foreign)

        service.fillerStatus(answers, reportId) mustBe Completed
      }
    }

    "sponsorStatus" - {

      "should return Incomplete when haveSponsor page is not answered" in {
        service.sponsorStatus(emptyUserAnswers, reportId) mustBe Incomplete
      }

      "should return Completed when haveSponsor page is answered as no" in {
        service.sponsorStatus(
          emptyUserAnswers.withPage(HaveSponsorPage()(reportId), false),
          reportId
        ) mustBe Completed
      }

      "should return Incomplete when haveSponsor page is yes and SponsorName is missing" in {
        val userAnswers = emptyUserAnswers
          .withPage(HaveSponsorPage()(reportId), true)
          .withPage(WhatIsGIINForSponsorPage(), "alphvA.zDSJH.HV.255")
          .withPage(UkAddressPage(), UkAddress("address line 1", None, "city", None, "postcode", "GB"))
          .withPage(TaxResidentCountriesListPage(), Seq(Country("XX", "Test Country")))
          .withPage(FINamePage(), "TestFI")

        service.sponsorStatus(userAnswers, reportId) mustBe Incomplete
      }

      "should return Incomplete when haveSponsor page is yes and GIIN is missing" in {
        val userAnswers = emptyUserAnswers
          .withPage(HaveSponsorPage()(reportId), true)
          .withPage(SponsorNamePage(), "Test Sponsor")
          .withPage(UkAddressPage(), UkAddress("address line 1", None, "city", None, "postcode", "GB"))
          .withPage(TaxResidentCountriesListPage(), Seq(Country("XX", "Test Country")))
          .withPage(FINamePage(), "TestFI")

        service.sponsorStatus(userAnswers, reportId) mustBe Incomplete
      }

      "should return Incomplete when haveSponsor page is yes and Address is missing" in {
        val userAnswers = emptyUserAnswers
          .withPage(HaveSponsorPage()(reportId), true)
          .withPage(SponsorNamePage(), "Test Sponsor")
          .withPage(WhatIsGIINForSponsorPage(), "alphvA.zDSJH.HV.255")
          .withPage(TaxResidentCountriesListPage(), Seq(Country("XX", "Test Country")))
          .withPage(FINamePage(), "TestFI")

        service.sponsorStatus(userAnswers, reportId) mustBe Incomplete
      }

      "should return Incomplete when haveSponsor page is yes and TaxResidentCountriesListPage is missing" in {
        val userAnswers = emptyUserAnswers
          .withPage(HaveSponsorPage()(reportId), true)
          .withPage(SponsorNamePage(), "Test Sponsor")
          .withPage(WhatIsGIINForSponsorPage(), "alphvA.zDSJH.HV.255")
          .withPage(UkAddressPage(), UkAddress("address line 1", None, "city", None, "postcode", "GB"))
          .withPage(FINamePage(), "TestFI")

        service.sponsorStatus(userAnswers, reportId) mustBe Incomplete
      }

      "should return Completed when haveSponsor page is yes and all pages are answered - UKAddress" in {
        val userAnswers = emptyUserAnswers
          .withPage(HaveSponsorPage(), true)
          .withPage(SponsorNamePage(), "Test Sponsor")
          .withPage(WhatIsGIINForSponsorPage(), "alphvA.zDSJH.HV.255")
          .withPage(UkAddressPage(), UkAddress("address line 1", None, "city", None, "postcode", "GB"))
          .withPage(TaxResidentCountriesListPage(), Seq(Country("XX", "Test Country")))

        service.sponsorStatus(userAnswers, reportId) mustBe Completed
      }

      "should return Completed when haveSponsor page is yes and all pages are answered - NonUKAddress" in {
        val addressNonUk = AddressNonUk(addressLine1 = "some address", None, "", None, None, "GB")

        val userAnswers = emptyUserAnswers
          .withPage(HaveSponsorPage(), true)
          .withPage(SponsorNamePage(), "Test Sponsor")
          .withPage(WhatIsGIINForSponsorPage(), "alphvA.zDSJH.HV.255")
          .withPage(AddressNonUkPage(), addressNonUk)
          .withPage(TaxResidentCountriesListPage(), Seq(Country("XX", "Test Country")))

        service.sponsorStatus(userAnswers, reportId) mustBe Completed
      }

      "should return Completed when haveSponsor page is yes and all pages are answered - AddressSelect" in {
        val ukAddressSelect = Address(None, "addressLine1", None, None, None, "town", None, Country.GB)

        val userAnswers = emptyUserAnswers
          .withPage(HaveSponsorPage(), true)
          .withPage(SponsorNamePage(), "Test Sponsor")
          .withPage(WhatIsGIINForSponsorPage(), "alphvA.zDSJH.HV.255")
          .withPage(WhatIsAddressForSponsorPage(), ukAddressSelect)
          .withPage(TaxResidentCountriesListPage(), Seq(Country("XX", "Test Country")))

        service.sponsorStatus(userAnswers, reportId) mustBe Completed
      }
    }

    "accountStatus" - {
      val report   = ReportId(FATCA, 2025, None, "testFiID")
      val firstId  = AccountId("80")
      val secondId = AccountId("12")

      val finishedPage = IsAccountsSectionCompletedPage(report)
      val noAccounts   = emptyUserAnswers.withPage(ReportIdPage, report)

      val oneCompleteAccount = noAccounts
        .withPage(AccountIdPage(firstId)(report), firstId)
        .withPage(HaveNumberPage(firstId)(report), false)
        .withPage(IdentifierPage(firstId)(report), "FIRST-ACCOUNT")
        .withPage(AccountClosedPage(firstId)(report), false)
        .withPage(WhatWasTheAccountBalancePage(firstId)(report), AccountBalance(Currency.GBP, "100"))
        .withPage(HavePaymentsPage(firstId)(report), false)

      val twoCompleteAccounts = oneCompleteAccount
        .withPage(AccountIdPage(secondId)(report), secondId)
        .withPage(HaveNumberPage(secondId)(report), false)
        .withPage(IdentifierPage(secondId)(report), "SECOND-ACCOUNT")
        .withPage(AccountClosedPage(secondId)(report), false)
        .withPage(WhatWasTheAccountBalancePage(secondId)(report), AccountBalance(Currency.GBP, "200"))
        .withPage(HavePaymentsPage(secondId)(report), false)

      "should return Incomplete when there are no accounts" in {
        service.accountStatus(noAccounts, report) mustBe Incomplete
      }

      "should return Incomplete when there are no accounts even with a saved Yes" in {
        service.accountStatus(noAccounts.withPage(finishedPage, true), report) mustBe Incomplete
      }

      "should return Incomplete when all accounts are complete but confirmation is unanswered" in {
        service.accountStatus(oneCompleteAccount, report) mustBe Incomplete
      }

      "should return Incomplete when all accounts are complete but confirmation is No" in {
        service.accountStatus(oneCompleteAccount.withPage(finishedPage, false), report) mustBe Incomplete
      }

      "should return Completed when the account is complete and confirmation is Yes" in {
        service.accountStatus(oneCompleteAccount.withPage(finishedPage, true), report) mustBe Completed
      }

      "should return Completed when multiple accounts are complete and confirmation is Yes" in {
        service.accountStatus(twoCompleteAccounts.withPage(finishedPage, true), report) mustBe Completed
      }

      "should return Incomplete when a previously completed account requires a payment after a saved Yes" in {
        val confirmedAnswers = oneCompleteAccount.withPage(finishedPage, true)

        service.accountStatus(confirmedAnswers, report) mustBe Completed

        val updatedAnswers = confirmedAnswers
          .withPage(HavePaymentsPage(firstId)(report), true)

        service.accountStatus(updatedAnswers, report) mustBe Incomplete
      }

      "should return Incomplete when an unlabelled account is added after a saved Yes" in {
        val confirmedAnswers = oneCompleteAccount.withPage(finishedPage, true)

        val updatedAnswers = confirmedAnswers
          .withPage(AccountIdPage(secondId)(report), secondId)
          .withPage(HaveNumberPage(secondId)(report), false)

        service.accountStatus(updatedAnswers, report) mustBe Incomplete
      }

      "should return Incomplete when one of multiple accounts is incomplete despite a saved Yes" in {
        val answers = twoCompleteAccounts
          .withPage(finishedPage, true)
          .withPage(HavePaymentsPage(secondId)(report), true)

        service.accountStatus(answers, report) mustBe Incomplete
      }

      "should reuse the saved Yes after an incomplete account is completed again" in {
        val confirmed  = oneCompleteAccount.withPage(finishedPage, true)
        val incomplete = confirmed.withPage(HavePaymentsPage(firstId)(report), true)

        service.accountStatus(incomplete, report) mustBe Incomplete
        service.accountStatus(
          incomplete.withPage(HavePaymentsPage(firstId)(report), false),
          report
        ) mustBe Completed
      }

      "should use the confirmation answer for the selected report" in {
        val otherReport = report.copy(fiId = "anotherFiID")

        val answers = oneCompleteAccount
          .withPage(IsAccountsSectionCompletedPage(otherReport), true)

        service.accountStatus(answers, report) mustBe Incomplete
      }
    }

    "accountHolderStatus" - {

      val accountId = AccountId("80")

      val accountWithoutNumberOrIdentifier = emptyUserAnswers
        .withPage(AccountIdPage(accountId)(reportId), accountId)

      val accountWithIdentifier = accountWithoutNumberOrIdentifier
        .withPage(HaveNumberPage(accountId)(reportId), false)
        .withPage(IdentifierPage(accountId)(reportId), "ACCOUNT-IDENTIFIER")

      "must remain locked when no account number, identifier or holders exist" in {
        service.accountHolderStatus(emptyUserAnswers, reportId) mustBe CannotStartYet
      }

      "must remain locked when an account exists without a number or identifier" in {
        service.accountHolderStatus(accountWithoutNumberOrIdentifier, reportId) mustBe CannotStartYet
      }

      "must remain locked when the account number and identifier are blank" in {
        val answers = accountWithoutNumberOrIdentifier
          .withPage(WhatIsAccountNumberPage(accountId, reportId), " ")
          .withPage(IdentifierPage(accountId)(reportId), " ")

        service.accountHolderStatus(answers, reportId) mustBe CannotStartYet
      }

      "must unlock when an identifier is saved even though the account is incomplete" in {
        service.accountStatus(accountWithIdentifier, reportId) mustBe Incomplete
        service.accountHolderStatus(accountWithIdentifier, reportId) mustBe Incomplete
      }

      "must unlock when an account number is saved even though the account is incomplete" in {
        val answers = accountWithoutNumberOrIdentifier
          .withPage(HaveNumberPage(accountId)(reportId), true)
          .withPage(WhatIsAccountNumberPage(accountId, reportId), "12345678")

        service.accountStatus(answers, reportId) mustBe Incomplete
        service.accountHolderStatus(answers, reportId) mustBe Incomplete
      }

      "must remain locked when only a stale holder-completion answer exists" in {
        val answers = emptyUserAnswers
          .withPage(IsAccountHoldersSectionCompletePage(reportId), true)

        service.accountHolderStatus(answers, reportId) mustBe CannotStartYet
      }

      "must show Incomplete when an identified account exists but no holders exist despite a saved Yes" in {
        val answers = accountWithIdentifier
          .withPage(IsAccountHoldersSectionCompletePage(reportId), true)

        service.accountHolderStatus(answers, reportId) mustBe Incomplete
      }

      "must keep incomplete holders accessible after all accounts are removed" in {
        val answers = accountWithIdentifier.withPage(
          AccountHoldersPage()(reportId),
          AccountHolders(
            None,
            Map("holder-id" -> completeOrgAccountHolder.copy(individualOrOrganisation = None))
          )
        )

        service.accountHolderStatus(answers, reportId) mustBe Incomplete

        val withoutAccounts = answers.remove(AccountsPage(reportId)).success.value

        withoutAccounts.get(AccountsPage(reportId)) mustBe None
        service.accountHolderStatus(withoutAccounts, reportId) mustBe Incomplete
      }

      "must keep incomplete holders accessible after the account identifier is removed" in {
        val answers = accountWithIdentifier.withPage(
          AccountHoldersPage()(reportId),
          AccountHolders(
            None,
            Map("holder-id" -> completeOrgAccountHolder.copy(individualOrOrganisation = None))
          )
        )

        val withoutIdentifier = answers
          .remove(IdentifierPage(accountId)(reportId))
          .success
          .value

        service.accountHolderStatus(withoutIdentifier, reportId) mustBe Incomplete
      }

      "must keep a holder record without a name accessible when no accounts exist" in {
        val answers = emptyUserAnswers.withPage(
          AccountHoldersPage()(reportId),
          AccountHolders(None, Map("holder-id" -> AccountHolder()))
        )

        service.accountHolderStatus(answers, reportId) mustBe Incomplete
      }

      "must show Incomplete when holders are complete but confirmation is unanswered" in {
        val answers = userAnswersWithAccountHolder(completeOrgAccountHolder)

        service.accountHolderStatus(answers, reportId) mustBe Incomplete
      }

      "must show Incomplete when holders are complete but confirmation is No" in {
        val answers = userAnswersWithAccountHolder(completeOrgAccountHolder)
          .withPage(IsAccountHoldersSectionCompletePage(reportId), false)

        service.accountHolderStatus(answers, reportId) mustBe Incomplete
      }

      "must show Completed when holders are complete and confirmation is Yes even if accounts are incomplete" in {
        val answers = accountWithIdentifier
          .withPage(
            AccountHoldersPage()(reportId),
            AccountHolders(None, Map("holder-id" -> completeOrgAccountHolder))
          )
          .withPage(IsAccountHoldersSectionCompletePage(reportId), true)

        service.accountStatus(answers, reportId) mustBe Incomplete
        service.accountHolderStatus(answers, reportId) mustBe Completed
      }

      "must return to Incomplete when a confirmed holder becomes incomplete" in {
        val confirmed = userAnswersWithAccountHolder(completeOrgAccountHolder)
          .withPage(IsAccountHoldersSectionCompletePage(reportId), true)

        service.accountHolderStatus(confirmed, reportId) mustBe Completed

        val updated = confirmed.withPage(
          AccountHoldersPage()(reportId),
          AccountHolders(
            None,
            Map("holder-id" -> completeOrgAccountHolder.copy(individualOrOrganisation = None))
          )
        )

        service.accountHolderStatus(updated, reportId) mustBe Incomplete
      }

      "must show Incomplete when one of multiple holders is incomplete despite a saved Yes" in {
        val answers = emptyUserAnswers
          .withPage(
            AccountHoldersPage()(reportId),
            AccountHolders(
              None,
              Map(
                "complete-holder"   -> completeOrgAccountHolder,
                "incomplete-holder" -> completeIndividualAccountHolder.copy(individualOrOrganisation = None)
              )
            )
          )
          .withPage(IsAccountHoldersSectionCompletePage(reportId), true)

        service.accountHolderStatus(answers, reportId) mustBe Incomplete
      }

      "must use the confirmation answer for the selected report" in {
        val otherReport = reportId.copy(fiId = "other-fi")

        val answers = userAnswersWithAccountHolder(completeOrgAccountHolder)
          .withPage(IsAccountHoldersSectionCompletePage(otherReport), true)

        service.accountHolderStatus(answers, reportId) mustBe Incomplete
      }

      "must not unlock using an account number or identifier from another report" in {
        val otherReport = reportId.copy(fiId = "other-fi")

        val answers = emptyUserAnswers
          .withPage(AccountIdPage(accountId)(otherReport), accountId)
          .withPage(WhatIsAccountNumberPage(accountId, otherReport), "12345678")
          .withPage(IdentifierPage(accountId)(otherReport), "OTHER-ACCOUNT")

        service.accountHolderStatus(answers, reportId) mustBe CannotStartYet
      }

      "must not unlock using account holders from another report" in {
        val otherReport = reportId.copy(fiId = "other-fi")

        val answers = emptyUserAnswers.withPage(
          AccountHoldersPage()(otherReport),
          AccountHolders(None, Map("holder-id" -> completeOrgAccountHolder))
        )

        service.accountHolderStatus(answers, reportId) mustBe CannotStartYet
      }
    }

    "cpsoStatus" - {

      "must show CannotStartYet without holders, even with a stale confirmation" in {
        service.cpsoStatus(
          emptyUserAnswers.withPage(IsCpsoSectionCompletePage(reportId), true),
          reportId
        ) mustBe CannotStartYet
      }

      "must show CannotStartYet when the holder type is unknown" in {
        val answers = emptyUserAnswers.withPage(
          AccountHoldersPage()(reportId),
          AccountHolders(None, Map("1" -> AccountHolder()))
        )

        service.cpsoStatus(answers, reportId) mustBe CannotStartYet
      }

      "must use the confirmation and completeness checks for an eligible holder" in {
        val holder = AccountHolder(
          individualOrOrganisation = Some(Organisation),
          accountHolderType = Some(
            AccountHolderTypes.PassiveNonFinancialWithOneOrMoreControllingPerson
          )
        )

        val report = reportId.copy(regime = CRS)

        val answers = emptyUserAnswers.withPage(
          AccountHoldersPage()(report),
          AccountHolders(None, Map("1" -> holder))
        )

        val confirmed   = answers.withPage(IsCpsoSectionCompletePage(report), true)
        val declined    = answers.withPage(IsCpsoSectionCompletePage(report), false)
        val cpsoService = mock[CpsoService]

        when(cpsoService.areAllCpsosComplete(confirmed, report)).thenReturn(true)

        val service = new SendAReportService(
          new AccountsService(),
          cpsoService,
          new AccountHolderService()
        )

        service.cpsoStatus(confirmed, report) mustBe Completed
        service.cpsoStatus(declined, report) mustBe Incomplete

        when(cpsoService.areAllCpsosComplete(confirmed, report)).thenReturn(false)

        service.cpsoStatus(confirmed, report) mustBe Incomplete
      }

      "must remain Incomplete for an eligible CRS organisation with no controlling persons despite a saved Yes" in {
        val report = reportId.copy(regime = CRS)

        val answers = emptyUserAnswers
          .withPage(
            AccountHoldersPage()(report),
            AccountHolders(None, Map("holder-id" -> completeOrgAccountHolder))
          )
          .withPage(IsCpsoSectionCompletePage(report), true)

        service.cpsoStatus(answers, report) mustBe Incomplete
      }

      Seq(
        (
          CRS,
          AccountHolder(individualOrOrganisation = Some(IndividualOrOrganisation.Individual)),
          CannotStartYet
        ),
        (
          CRS,
          AccountHolder(
            individualOrOrganisation = Some(IndividualOrOrganisation.Organisation),
            accountHolderType = Some(AccountHolderTypes.CrsReportablePerson)
          ),
          CannotStartYet
        ),
        (
          CRS,
          AccountHolder(
            individualOrOrganisation = Some(IndividualOrOrganisation.Organisation),
            accountHolderType = Some(AccountHolderTypes.PassiveNonFinancialEntityThatIsCRSReportable)
          ),
          CannotStartYet
        ),
        (
          FATCA,
          AccountHolder(
            individualOrOrganisation = Some(IndividualOrOrganisation.Organisation),
            accountHolderType = Some(AccountHolderTypes.NonParticipatingForeignFI)
          ),
          CannotStartYet
        ),
        (
          FATCA,
          AccountHolder(
            individualOrOrganisation = Some(IndividualOrOrganisation.Organisation),
            accountHolderType = Some(AccountHolderTypes.SpecifiedUSPerson)
          ),
          CannotStartYet
        ),
        (
          CRS,
          AccountHolder(
            individualOrOrganisation = Some(IndividualOrOrganisation.Organisation),
            accountHolderType = Some(AccountHolderTypes.PassiveNonFinancialWithOneOrMoreControllingPerson)
          ),
          Incomplete
        ),
        (
          FATCA,
          AccountHolder(
            individualOrOrganisation = Some(IndividualOrOrganisation.Organisation),
            accountHolderType = Some(AccountHolderTypes.OwnerDocumentedForeignFinancialInstitution)
          ),
          Incomplete
        ),
        (
          FATCA,
          AccountHolder(
            individualOrOrganisation = Some(IndividualOrOrganisation.Organisation),
            accountHolderType = Some(AccountHolderTypes.PassiveNFFEWithSubstantial)
          ),
          Incomplete
        )
      ).foreach {
        case (regime, holder, expected) =>
          s"must return $expected for $regime ${holder.individualOrOrganisation} ${holder.accountHolderType}" in {
            val report = reportId.copy(regime = regime)

            val answers = emptyUserAnswers.withPage(
              AccountHoldersPage()(report),
              AccountHolders(None, Map("1" -> holder))
            )

            service.cpsoStatus(answers, report) mustBe expected
          }
      }

      "must show NotRequired when AH is completed and no holders allow CP/SO" in {
        val report = reportId.copy(regime = CRS)
        val answers = emptyUserAnswers
          .withPage(
            AccountHoldersPage()(report),
            AccountHolders(None, Map("holder-id" -> completeIndividualAccountHolder))
          )
          .withPage(IsAccountHoldersSectionCompletePage(report), true)

        service.accountHolderStatus(answers, report) mustBe Completed
        service.cpsoStatus(answers, report) mustBe NotRequired
      }

      "must show CannotStartYet when AH is not confirmed and no holders allow CP/SO" in {
        val report = reportId.copy(regime = CRS)
        val answers = emptyUserAnswers.withPage(
          AccountHoldersPage()(report),
          AccountHolders(None, Map("holder-id" -> completeIndividualAccountHolder))
        )

        service.cpsoStatus(answers, report) mustBe CannotStartYet
      }

      "with existing controlling persons" - {
        import models.viewModels.manual.cpso.{ControllingOrSubstantialOwner, ControllingOrSubstantialOwners}
        import pages.manual.cpso.ControllingOrSubstantialOwnersPage

        val report = reportId.copy(regime = CRS)
        val completeCp = ControllingOrSubstantialOwner(
          accountHolders = Some(Seq("holder-id")),
          organisationName = Some("Controlling organisation"),
          individualOrOrganisation = Some(models.manual.cpso.IndividualOrOrganisation.Organisation),
          areTheyBasedInTheUk = Some(true),
          ukAddressManual = Some(UkAddress("test", None, "test", None, "ABC 123", "GB")),
          taxResidentCountries = Some(
            Seq(TaxResidentInformation(Country.GB, Some(true), Some("someTin")))
          )
        )

        val withRequiredHolder = emptyUserAnswers.withPage(
          AccountHoldersPage()(report),
          AccountHolders(None, Map("holder-id" -> completeOrgAccountHolder))
        )

        val withCompleteCp = withRequiredHolder.withPage(
          ControllingOrSubstantialOwnersPage()(report),
          ControllingOrSubstantialOwners(None, Map("cp-id" -> completeCp))
        )

        "must remain Incomplete when confirmation is unanswered" in {
          service.cpsoStatus(withCompleteCp, report) mustBe Incomplete
        }

        "must remain Incomplete when confirmation is No" in {
          service.cpsoStatus(
            withCompleteCp.withPage(IsCpsoSectionCompletePage(report), false),
            report
          ) mustBe Incomplete
        }

        "must show Completed when all required holders are linked and confirmation is Yes" in {
          service.cpsoStatus(
            withCompleteCp.withPage(IsCpsoSectionCompletePage(report), true),
            report
          ) mustBe Completed
        }

        "must remain Incomplete when a CP is incomplete despite a saved Yes" in {
          val answers = withRequiredHolder
            .withPage(
              ControllingOrSubstantialOwnersPage()(report),
              ControllingOrSubstantialOwners(
                None,
                Map("cp-id" -> completeCp.copy(organisationName = None))
              )
            )
            .withPage(IsCpsoSectionCompletePage(report), true)

          service.cpsoStatus(answers, report) mustBe Incomplete
        }

        "must remain Incomplete when one of two required holders has no linked CP" in {
          val answers = withCompleteCp
            .withPage(
              AccountHoldersPage()(report),
              AccountHolders(
                None,
                Map(
                  "holder-id"       -> completeOrgAccountHolder,
                  "other-holder-id" -> completeOrgAccountHolder.copy(organisationName = Some("Other organisation"))
                )
              )
            )
            .withPage(IsCpsoSectionCompletePage(report), true)

          service.cpsoStatus(answers, report) mustBe Incomplete
        }

        "must show Completed when one complete CP is linked to both required holders" in {
          val answers = withRequiredHolder
            .withPage(
              AccountHoldersPage()(report),
              AccountHolders(
                None,
                Map(
                  "holder-id"       -> completeOrgAccountHolder,
                  "other-holder-id" -> completeOrgAccountHolder.copy(organisationName = Some("Other organisation"))
                )
              )
            )
            .withPage(
              ControllingOrSubstantialOwnersPage()(report),
              ControllingOrSubstantialOwners(
                None,
                Map("cp-id" -> completeCp.copy(accountHolders = Some(Seq("holder-id", "other-holder-id"))))
              )
            )
            .withPage(IsCpsoSectionCompletePage(report), true)

          service.cpsoStatus(answers, report) mustBe Completed
        }

        "must keep incomplete CPs accessible when no holders allow CP/SO" in {
          val answers = emptyUserAnswers
            .withPage(
              AccountHoldersPage()(report),
              AccountHolders(None, Map("holder-id" -> completeIndividualAccountHolder))
            )
            .withPage(IsAccountHoldersSectionCompletePage(report), true)
            .withPage(
              ControllingOrSubstantialOwnersPage()(report),
              ControllingOrSubstantialOwners(
                None,
                Map("cp-id" -> completeCp.copy(organisationName = None))
              )
            )
            .withPage(IsCpsoSectionCompletePage(report), true)

          service.accountHolderStatus(answers, report) mustBe Completed
          service.cpsoStatus(answers, report) mustBe Incomplete
        }

        "must keep existing CPs accessible when no account holders remain" in {
          val answers = emptyUserAnswers.withPage(
            ControllingOrSubstantialOwnersPage()(report),
            ControllingOrSubstantialOwners(None, Map("cp-id" -> ControllingOrSubstantialOwner()))
          )

          service.cpsoStatus(answers, report) mustBe Incomplete
        }

        "must not use a CP from another report to satisfy a required holder" in {
          val otherReport = report.copy(fiId = "other-fi")
          val answers = withRequiredHolder
            .withPage(
              ControllingOrSubstantialOwnersPage()(otherReport),
              ControllingOrSubstantialOwners(None, Map("cp-id" -> completeCp))
            )
            .withPage(IsCpsoSectionCompletePage(report), true)

          service.cpsoStatus(answers, report) mustBe Incomplete
        }
      }

      Seq(
        AccountHolderTypes.OwnerDocumentedForeignFinancialInstitution,
        AccountHolderTypes.PassiveNFFEWithSubstantial
      ).foreach {
        holderType =>
          s"must preserve optional SO completion for $holderType" in {
            val report = reportId.copy(regime = FATCA)
            val answers = emptyUserAnswers.withPage(
              AccountHoldersPage()(report),
              AccountHolders(
                None,
                Map("holder-id" -> completeOrgAccountHolder.copy(accountHolderType = Some(holderType)))
              )
            )

            service.cpsoStatus(answers, report) mustBe Incomplete
            service.cpsoStatus(
              answers.withPage(IsCpsoSectionCompletePage(report), true),
              report
            ) mustBe Completed
          }
      }
    }
  }
}
