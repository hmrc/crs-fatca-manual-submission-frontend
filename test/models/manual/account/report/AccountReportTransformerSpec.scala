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
import models.{AccountBalance, AddressNonUk, Currency, NumberType, ReportId, UkAddress}
import models.manual.accountHolders.IndividualOrOrganisation.{Individual as HolderIndividual, Organisation as HolderOrganisation}
import models.manual.cpso.IndividualOrOrganisation.{Individual as CpsoIndividual, Organisation as CpsoOrganisation}
import models.manual.cpso.{ControllingPersonType, ControllingPersonTypes, CpsoSelfCertification, IndividualName as CpsoIndividualName}
import models.SubmissionsConstants.{CRS, FATCA}
import models.manual.AccountType.{CrsAccount, FatcaAccount}
import models.manual.{Payment, TaxResidentInformation}
import models.manual.account.{AccountNumber, AccountPayment, AccountPaymentsAmount, PaymentType, WasAccountOpen, WhatAccountType}
import models.manual.accountHolders.AccountHolderTypes.PassiveNonFinancialWithOneOrMoreControllingPerson
import models.manual.accountHolders.{EquityInterestType, EquityInterestTypes, IndividualDateOfBirth, IndividualName, IndividualPlaceOfBirth, SelfCertification}
import models.manual.cpso.ControllingPersonType
import models.response.Country
import models.viewModels.manual.cpso.ControllingOrSubstantialOwner
import models.viewModels.{Account, AccountHolder, AccountId}

import java.time.LocalDate

class AccountReportTransformerSpec extends SpecBase {
  private val reportId      = ReportId(CRS, 2025, None, "TestfiID")
  private val fatcaReportId = ReportId(FATCA, 2025, None, "TestfiID")

  private val balance      = AccountBalance(Currency("GBP", "Pound"), "100")
  private val ukAddress    = UkAddress("1 Street", None, "Leeds", None, "LS1 1AA", "GB")
  private val nonUkAddress = AddressNonUk(addressLine1 = "1 Street", None, "", None, None, "ZW")

  private val residency = TaxResidentInformation(
    Country("GB", "United Kingdom"),
    hasTaxIdentificationNumber = Some(true),
    taxIdentifierNumber = Some("12345")
  )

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
      whatWasTheAccountBalance = Some(balance)
    )

  private def individualHolder(selfCertification: Option[SelfCertification] = Some(SelfCertification.Yes)): AccountHolder =
    AccountHolder(
      individualOrOrganisation = Some(HolderIndividual),
      individualName = Some(IndividualName("Thando", "Mafela")),
      individualDateOfBirth = Some(IndividualDateOfBirth(LocalDate.of(1998, 12, 14))),
      individualPlaceOfBirth = Some(IndividualPlaceOfBirth(Some("Leeds"), Some("Yorkshire"), "GB")),
      areTheyBasedInTheUk = Some(false),
      addressNonUk = Some(nonUkAddress),
      selfCertification = selfCertification,
      taxResidentCountries = Some(Seq(residency))
    )

  private def organisationHolder: AccountHolder =
    AccountHolder(
      individualOrOrganisation = Some(HolderOrganisation),
      organisationName = Some("Alpha Holdings"),
      accountHolderType = Some(PassiveNonFinancialWithOneOrMoreControllingPerson),
      areTheyBasedInTheUk = Some(false),
      addressNonUk = Some(nonUkAddress),
      selfCertification = Some(SelfCertification.Yes),
      taxResidentCountries = Some(Seq(residency)),
      equityInterestType = Some(EquityInterestTypes(Seq(EquityInterestType.BeneficiaryOfTrust)))
    )

  private def individualCpso(
    cpTypes: Seq[ControllingPersonType] = Seq(ControllingPersonType.OwnershipOfLegalPerson)
  ): ControllingOrSubstantialOwner =
    ControllingOrSubstantialOwner(
      individualOrOrganisation = Some(CpsoIndividual),
      individualName = Some(CpsoIndividualName("Test", "Me")),
      areTheyBasedInTheUk = Some(true),
      ukAddressManual = Some(ukAddress),
      selfCertification = Some(CpsoSelfCertification.Yes),
      controllingPersonType = Some(ControllingPersonTypes(cpTypes)),
      taxResidentCountries = Some(Seq(residency))
    )

  private def organisationCpso: ControllingOrSubstantialOwner =
    ControllingOrSubstantialOwner(
      individualOrOrganisation = Some(CpsoOrganisation),
      organisationName = Some("Test me Ltd"),
      areTheyBasedInTheUk = Some(false),
      addressNonUk = Some(nonUkAddress),
      taxResidentCountries = Some(Seq(residency))
    )

  private def transform(
    accountHolders: Seq[AccountHolder] = Seq.empty,
    cpsos: Seq[ControllingOrSubstantialOwner] = Seq.empty,
    reportId: ReportId = reportId
  ): Either[MappingError, AccountReportForMarshaller] =
    AccountReportTransformer.transformAccountReport(AccountReport(account(), accountHolders, cpsos), reportId)

  "AccountReportTransformer" - {
    "account" - {
      "must map a crs account to a CRSAccount" in {
        val result = transform()
          .getOrElse(fail("expected the account report to be mapped"))

        result.account.isInstanceOf[CrsAccount] mustBe true
        val crsAccount = result.account.asInstanceOf[CrsAccount]
        crsAccount.numberType mustBe Some(NumberType.Iban)
        crsAccount.accountIdentifier mustBe AccountNumber("GB33BUKB20201555555555")
        crsAccount.isUndocumented mustBe false
        crsAccount.isDormant mustBe false
        crsAccount.wasOpenInRP mustBe WasAccountOpen.No
        crsAccount.accountBalance mustBe balance
        crsAccount.howManyJointHolders mustBe None
        crsAccount.isClosed mustBe false
        crsAccount.accountType mustBe WhatAccountType.Depository
        crsAccount.payments mustBe List(
          Payment(PaymentType.CRSInterest, AccountPaymentsAmount(Currency("GBP", "Pound"), "10"))
        )
      }

      "must map a fatca account to a FatcaAccount" in {
        val result = transform(reportId = fatcaReportId)
          .getOrElse(fail("expected the account report to be mapped"))

        result.account.isInstanceOf[FatcaAccount] mustBe true
        val fatcaAccount = result.account.asInstanceOf[FatcaAccount]
        fatcaAccount.numberType mustBe Some(NumberType.Iban)
        fatcaAccount.accountIdentifier mustBe AccountNumber("GB33BUKB20201555555555")
        fatcaAccount.isClosed mustBe false
        fatcaAccount.balance mustBe balance
        fatcaAccount.payments mustBe List(
          Payment(PaymentType.CRSInterest, AccountPaymentsAmount(Currency("GBP", "Pound"), "10"))
        )
      }
    }
  }
}
