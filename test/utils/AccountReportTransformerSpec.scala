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

package utils

import base.SpecBase
import models.SubmissionsConstants.{CRS, FATCA}
import models.manual.AccountType.{CrsAccount, FatcaAccount}
import models.manual.account.*
import models.manual.account.report.{AccountReport, AccountReportForMarshaller}
import models.manual.accountHolders.*
import models.manual.accountHolders.AccountHolderTypes.{
  CrsReportablePerson,
  NonParticipatingForeignFI,
  OwnerDocumentedForeignFinancialInstitution,
  PassiveNFFEWithSubstantial,
  PassiveNonFinancialEntityThatIsCRSReportable,
  PassiveNonFinancialWithOneOrMoreControllingPerson,
  SpecifiedUSPerson
}
import models.manual.accountHolders.IndividualOrOrganisation.{Individual as HolderIndividual, Organisation as HolderOrganisation}
import models.manual.cpso.IndividualOrOrganisation.{Individual as CpsoIndividual, Organisation as CpsoOrganisation}
import models.manual.cpso.{ControllingPersonType, ControllingPersonTypes, CpsoSelfCertification, IndividualName as CpsoIndividualName}
import models.manual.{IndividualType, OrgPartyType, Payment, TaxResidentInformation}
import models.response.{Address, Country}
import models.viewModels.manual.cpso.ControllingOrSubstantialOwner
import models.viewModels.{Account, AccountHolder, AccountId}
import models.{AccountBalance, AddressNonUk, Currency, NumberType, ReportId, UkAddress}
import utils.manual.AccountReportTransformer.*
import utils.manual.{AccountReportTransformer, MappingError, MissingField}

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

  private def account(id: String = "49", accountClosed: Boolean = false): Account =
    Account(
      haveNumber = Some(true),
      numberType = Some(NumberType.Iban),
      whatIsAccountNumber = Some("GB33BUKB20201555555555"),
      whatAccountType = Some(WhatAccountType.Depository),
      accountId = AccountId(id),
      isUndocumentedAccount = Some(false),
      isDormantAccount = Some(false),
      accountClosed = Some(accountClosed),
      havePayments = Some(true),
      wasAccountOpen = Some(WasAccountOpen.No),
      accountPayments = Some(
        Seq(AccountPayment(PaymentType.CRSInterest, Some(AccountPaymentsAmount(Currency("GBP", "Pound"), "10"))))
      ),
      whatWasTheAccountBalance = Some(balance),
      whatWasTheAccountCurrency = Some(Currency("GBP", "Sterling"))
    )

  private def individualHolder(selfCertification: Option[SelfCertification] = Some(SelfCertification.Yes)): AccountHolder =
    AccountHolder(
      individualOrOrganisation = Some(HolderIndividual),
      individualName = Some(IndividualName("Test", "Me")),
      individualDateOfBirth = Some(IndividualDateOfBirth(LocalDate.of(1916, 12, 10))),
      individualPlaceOfBirth = Some(IndividualPlaceOfBirth(Some("Leeds"), Some("Yorkshire"), "GB")),
      areTheyBasedInTheUk = Some(false),
      addressNonUk = Some(nonUkAddress),
      selfCertification = selfCertification,
      taxResidentCountries = Some(Seq(residency))
    )

  private def organisationHolder: AccountHolder =
    AccountHolder(
      individualOrOrganisation = Some(HolderOrganisation),
      organisationName = Some("Test Holdings"),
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
    account: Account = account(),
    accountHolders: AccountHolder = individualHolder(),
    cpsos: Seq[ControllingOrSubstantialOwner] = Seq.empty,
    reportId: ReportId = reportId
  ): Either[MappingError, AccountReportForMarshaller] =
    transformAccountReport(AccountReport(account, accountHolders, cpsos), reportId)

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

      "must map a crs closed account to a CRSAccount" in {
        val result = transform(account = account(accountClosed = true))
          .getOrElse(fail("expected the account report to be mapped"))

        result.account.isInstanceOf[CrsAccount] mustBe true
        val crsAccount = result.account.asInstanceOf[CrsAccount]
        crsAccount.numberType mustBe Some(NumberType.Iban)
        crsAccount.accountIdentifier mustBe AccountNumber("GB33BUKB20201555555555")
        crsAccount.isUndocumented mustBe false
        crsAccount.isDormant mustBe false
        crsAccount.wasOpenInRP mustBe WasAccountOpen.No
        crsAccount.balance mustBe AccountBalance(Currency("GBP", "Sterling"), "0.00")
        crsAccount.howManyJointHolders mustBe None
        crsAccount.isClosed mustBe true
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

      "must fail when an  CRS account has no isUndocumented" in {
        transform(account = account().copy(isUndocumentedAccount = None)) mustBe
          Left(MissingField("Missing isUndocumented"))
      }

      "must fail when an  CRS account has no isDormant" in {
        transform(account = account().copy(isDormantAccount = None)) mustBe
          Left(MissingField("Missing isDormant"))
      }

      "must fail when an  CRS account has no accountClosed" in {
        transform(account = account().copy(accountClosed = None)) mustBe
          Left(MissingField("Missing isClosed"))
      }

      "must fail when an  CRS account has no whatAccountType" in {
        transform(account = account().copy(whatAccountType = None)) mustBe
          Left(MissingField("Missing accountType"))
      }

      "must fail when an  CRS account has no wasAccountOpen" in {
        transform(account = account().copy(wasAccountOpen = None)) mustBe
          Left(MissingField("Missing wasAccountOpen"))
      }

      "must fail when an individual CRS account has no whatWasTheAccountBalance" in {
        transform(account = account().copy(whatWasTheAccountBalance = None)) mustBe
          Left(MissingField("Missing whatWasTheAccountBalance"))
      }

      "must fail when an  CRS account has no haveNumber" in {
        transform(account = account().copy(haveNumber = None)) mustBe
          Left(MissingField("Missing haveNumber"))
      }

      "must fail when an  Fatca account has no accountClosed" in {
        transform(account = account().copy(accountClosed = None), reportId = fatcaReportId) mustBe
          Left(MissingField("Missing isClosed"))
      }

      "must fail when an  Fatca account has no whatIsAccountNumber" in {
        transform(account = account().copy(whatIsAccountNumber = None), reportId = fatcaReportId) mustBe
          Left(MissingField("Missing whatIsAccountNumber"))
      }

      "must fail when an  Fatca account has no identifier" in {
        transform(account = account().copy(whatIsAccountNumber = None, haveNumber = Some(false)), reportId = fatcaReportId) mustBe
          Left(MissingField("Missing identifier"))
      }

      "must fail when crs account has no identifier" in {
        transform(account = account().copy(whatIsAccountNumber = None, haveNumber = Some(false))) mustBe
          Left(MissingField("Missing identifier"))
      }

      "must fail when an  Fatca account has no accountPayments" in {
        transform(account = account().copy(accountPayments = None), reportId = fatcaReportId) mustBe
          Left(MissingField("accountPayments missing"))
      }
    }

    "account-holder and cpsos" - {
      "must map an individual CRS account holder to CrsIndividualAccountHolder" in {
        val result = transform(accountHolders = individualHolder())
          .getOrElse(fail("expected the account report to be mapped"))

        result.individualAccountHolders mustBe Seq(
          IndividualType.CrsIndividualAccountHolder(
            individualName = IndividualName("Test", "Me"),
            dateOfBirth = Some(IndividualDateOfBirth(LocalDate.of(1916, 12, 10))),
            placeOfBirth = Some(IndividualPlaceOfBirth(Some("Leeds"), Some("Yorkshire"), "GB")),
            address = nonUkAddress,
            residency = Seq(residency),
            reportId = reportId,
            interestTypes = Seq.empty,
            selfCert = SelfCertification.Yes
          )
        )
        result.orgAccountHolders mustBe empty
      }

      "must map an organisation CRS account holder to CrsAccountHolder with its interest types" in {
        val accountHolderTypes =
          Seq(
            (PassiveNonFinancialWithOneOrMoreControllingPerson, OrganisationCrs.PassiveWithMultiplePersons),
            (CrsReportablePerson, OrganisationCrs.CrsReportable),
            (PassiveNonFinancialEntityThatIsCRSReportable, OrganisationCrs.PassiveCrsPerson)
          )
        accountHolderTypes.foreach {
          (input, expected) =>
            val result = transform(accountHolders = organisationHolder.copy(accountHolderType = Some(input)))
              .getOrElse(fail("expected the account report to be mapped"))

            result.orgAccountHolders mustBe Seq(
              OrgPartyType.CrsAccountHolder(
                name = "Test Holdings",
                address = nonUkAddress,
                residency = Seq(residency),
                reportId = reportId,
                accountHolderType = expected,
                interestTypes = Seq(EquityInterestType.BeneficiaryOfTrust),
                selfCert = SelfCertification.Yes
              )
            )
            result.individualAccountHolders mustBe empty
        }
      }

      "must keep every controlling person type of a CP-SO" in {
        val result = transform(
          cpsos = Seq(individualCpso(Seq(ControllingPersonType.OwnershipOfLegalPerson, ControllingPersonType.OtherMeansOfControl)))
        ).getOrElse(fail("expected the account report to be mapped"))

        val cpso = result.individualCpsos.collectFirst {
          case controllingPerson: IndividualType.ControllingPerson => controllingPerson
        }.value

        cpso.cpTypes mustBe Seq(ControllingPersonType.OwnershipOfLegalPerson, ControllingPersonType.OtherMeansOfControl)
        cpso.selfCert mustBe CpsoSelfCertification.Yes
        cpso.address mustBe ukAddress
      }

      "must map an organisation CP-SO to SubstantialOwner" in {
        val result = transform(cpsos = Seq(organisationCpso))
          .getOrElse(fail("expected the account report to be mapped"))

        result.orgCpsos mustBe Seq(
          OrgPartyType.SubstantialOwner(
            name = "Test me Ltd",
            address = nonUkAddress,
            residency = Seq(residency),
            reportId = reportId
          )
        )
        result.individualCpsos mustBe empty
      }

      "must partition a mixed set of account holders and CP-SOs" in {
        val result = transform(
          accountHolders = individualHolder(),
          cpsos = Seq(individualCpso(), organisationCpso)
        ).getOrElse(fail("expected the account report to be mapped"))

        result.individualAccountHolders.length mustBe 1
        result.orgAccountHolders.length mustBe 0
        result.individualCpsos.length mustBe 1
        result.orgCpsos.length mustBe 1
      }

      "must map an individual FATCA account holder to FatcaIndividualAccountHolder without a self certification" in {
        val result = transform(accountHolders = individualHolder(selfCertification = None), reportId = fatcaReportId)
          .getOrElse(fail("expected the account report to be mapped"))

        result.individualAccountHolders mustBe Seq(
          IndividualType.FatcaIndividualAccountHolder(
            individualName = IndividualName("Test", "Me"),
            dateOfBirth = Some(IndividualDateOfBirth(LocalDate.of(1916, 12, 10))),
            placeOfBirth = Some(IndividualPlaceOfBirth(Some("Leeds"), Some("Yorkshire"), "GB")),
            address = nonUkAddress,
            residency = Seq(residency),
            reportId = fatcaReportId
          )
        )
      }

      "must map an organisation FATCA account holder to FatcaAccountHolder" in {
        val accountHolderTypes =
          Seq(
            (OwnerDocumentedForeignFinancialInstitution, OrganisationFatca.OwnerDocumented),
            (PassiveNFFEWithSubstantial, OrganisationFatca.Passive),
            (NonParticipatingForeignFI, OrganisationFatca.NonParticipating),
            (SpecifiedUSPerson, OrganisationFatca.SpecifiedPerson)
          )

        accountHolderTypes.foreach {
          (input, expected) =>
            val result = transform(
              accountHolders = organisationHolder.copy(accountHolderType = Some(input), equityInterestType = None),
              reportId = fatcaReportId
            ).getOrElse(fail("expected the account report to be mapped"))

            result.orgAccountHolders mustBe Seq(
              OrgPartyType.FatcaAccountHolder(
                name = "Test Holdings",
                address = nonUkAddress,
                residency = Seq(residency),
                reportId = fatcaReportId,
                accountHolderType = expected
              )
            )
        }

      }

      "must map an individual FATCA CP-SO to SubstantialOwner" in {
        val result = transform(cpsos = Seq(individualCpso()), reportId = fatcaReportId)
          .getOrElse(fail("expected the account report to be mapped"))

        result.individualCpsos mustBe Seq(
          IndividualType.SubstantialOwner(
            individualName = CpsoIndividualName("Test", "Me"),
            dateOfBirth = None,
            placeOfBirth = None,
            address = ukAddress,
            residency = Seq(residency),
            reportId = fatcaReportId
          )
        )
      }

      "must convert a selected UK address to UkAddress" in {
        val selected = Address(
          uprn = None,
          addressLine1 = "1 Street",
          addressLine2 = None,
          addressLine3 = None,
          addressLine4 = None,
          town = "Leeds",
          postCode = Some("LS1 1AA"),
          country = Country("GB", "United Kingdom")
        )

        val result =
          transform(accountHolders = individualHolder().copy(areTheyBasedInTheUk = Some(true), addressNonUk = None, ukAddressFromSelect = Some(selected)))
            .getOrElse(fail("expected the account report to be mapped"))

        result.individualAccountHolders.headOption.value.address mustBe UkAddress(
          addressLine1 = "1 Street",
          addressLine2 = None,
          city = "Leeds",
          county = None,
          postcode = "LS1 1AA",
          country = "GB"
        )
      }

      "must fail when an individual CRS account holder has no self certification" in {
        transform(accountHolders = individualHolder(selfCertification = None)) mustBe
          Left(MissingField("Missing selfCertification"))
      }

      "must fail when an individual CRS account holder has no individualName" in {
        transform(accountHolders = individualHolder().copy(individualName = None)) mustBe
          Left(MissingField("Missing individualName"))
      }

      "must fail when an individual CRS account holder has no address" in {
        transform(accountHolders = individualHolder().copy(addressNonUk = None)) mustBe
          Left(MissingField("Missing address"))
      }

      "must fail when an account holder has no tax resident countries" in {
        transform(accountHolders = individualHolder().copy(taxResidentCountries = None)) mustBe
          Left(MissingField("Missing taxResidentCountries"))
      }

      "must fail when there is no individualOrOrganisation" in {
        transform(accountHolders = individualHolder().copy(individualOrOrganisation = None)) mustBe
          Left(MissingField("Missing individualOrOrganisation"))
      }

      "must fail when an organisation CRS account holder has no accountHolderType" in {
        transform(accountHolders = organisationHolder.copy(accountHolderType = None)) mustBe
          Left(MissingField("AccountHolder missing accountHolderType"))
      }

      "must fail when an organisation Fatca account holder has no accountHolderType" in {
        transform(accountHolders = organisationHolder.copy(accountHolderType = None), reportId = fatcaReportId) mustBe
          Left(MissingField("AccountHolder missing accountHolderType"))
      }
    }

    "transformList of reports" - {
      "must return an empty result when there are no account reports" in {
        transformAccountReports(Seq.empty, reportId) mustBe Right(Seq.empty)
      }

      "must transform a given list of account reports" in {
        val reports = Seq(
          AccountReport(account("49"), individualHolder(), Seq.empty),
          AccountReport(account("76"), individualHolder(), Seq.empty)
        )

        val result = transformAccountReports(reports, reportId).getOrElse(fail("expected the reports to be mapped"))

        result.length mustBe 2
        result.foreach(_.individualAccountHolders.length mustBe 1)
      }

    }

  }
}
