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

import models.SubmissionsConstants.CRS
import models.manual.AccountType.{CrsAccount, FatcaAccount}
import models.manual.account.{AccountNumber, AccountPayment}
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
import models.manual.accountHolders.{AccountHolderTypes, EquityInterestType, OrganisationCrs, OrganisationFatca}
import models.manual.cpso.IndividualOrOrganisation.{Individual as CpsoIndividual, Organisation as CpsoOrganisation}
import models.manual.*
import models.response.Address
import models.viewModels.manual.cpso.ControllingOrSubstantialOwner
import models.viewModels.{Account, AccountHolder}
import models.{AddressModel, ReportId, UkAddress}

sealed trait MappingError
case class MissingField(field: String) extends MappingError

case class AccountReportForMarshaller(account: AccountType,
                                      individualAccountHolders: Seq[IndividualType] = Seq.empty,
                                      orgAccountHolders: Seq[OrgPartyType] = Seq.empty,
                                      individualCpsos: Seq[IndividualType] = Seq.empty,
                                      orgCpsos: Seq[OrgPartyType] = Seq.empty
)

object AccountReportTransformer {
  private type Party = IndividualType | OrgPartyType

  def transformAccountReports(accountReports: Seq[AccountReport], reportId: ReportId) : Either[MappingError, Seq[AccountReportForMarshaller]] =
    sequence(accountReports.map(
      accReport => transformAccountReport(accReport, reportId)
    ))

  def transformAccountReport(accountReport: AccountReport, reportId: ReportId): Either[MappingError, AccountReportForMarshaller] =
    for {
      accountType <- transformToAccountType(accountReport.account, reportId)
      holders     <- sequence(accountReport.accountHolders.map(toAccountHolder(_, reportId)))
      cpsos       <- sequence(accountReport.cpsos.map(toCpso(_, reportId)))
    } yield {
      val (individualAccountHolders, orgAccountHolders) = partition(holders)
      val (individualCpsos, orgCpsos)                   = partition(cpsos)

      AccountReportForMarshaller(
        account = accountType,
        individualAccountHolders = individualAccountHolders,
        orgAccountHolders = orgAccountHolders,
        individualCpsos = individualCpsos,
        orgCpsos = orgCpsos
      )
    }

  private def transformToAccountType(account: Account, reportId: ReportId): Either[MappingError, AccountType] =
    reportId.regime match {
      case CRS =>
        toCrsAccount(account)
      case _ =>
        toFatcaAccount(account)
    }

  private def isAccountPaymentComplete(payments: Seq[AccountPayment]): Boolean =
    payments.forall(_.accountPaymentsAmount.isDefined)

  private def toFatcaAccount(account: Account): Either[MappingError, AccountType] =
    for {
      isClosed <- account.accountClosed.toRight(MissingField("Missing isClosed"))
      haveAccNumber = account.haveNumber.contains(true)
      accountIdentifier <-
        if (haveAccNumber) account.whatIsAccountNumber.toRight(MissingField("Missing whatIsAccountNumber"))
        else account.identifier.toRight(MissingField("Missing identifier"))
      whatWasTheAccountBalance <- account.whatWasTheAccountBalance.toRight(MissingField("Missing whatWasTheAccountBalance"))
      havePayments = account.havePayments.contains(true)
      accountPayments <-
        if (havePayments) account.accountPayments.toRight(MissingField("accountPayments missing"))
        else Some(List.empty).toRight(MissingField("accountPayments missing"))
    } yield FatcaAccount(
      numberType = account.numberType,
      accountIdentifier = AccountNumber(accountIdentifier),
      balance = whatWasTheAccountBalance,
      isClosed = isClosed,
      payments = if (havePayments && isAccountPaymentComplete(accountPayments)) {
        accountPayments
          .map(
            p => Payment(p.paymentType, p.accountPaymentsAmount.get)
          )
          .toList
      } else List.empty
    )

  private def toCrsAccount(account: Account): Either[MappingError, AccountType] =
    for {
      isUndocumented           <- account.isUndocumentedAccount.toRight(MissingField("Missing isUndocumented"))
      isDormant                <- account.isDormantAccount.toRight(MissingField("Missing isDormant"))
      isClosed                 <- account.accountClosed.toRight(MissingField("Missing isClosed"))
      accountType              <- account.whatAccountType.toRight(MissingField("Missing accountType"))
      wasAccountOpen           <- account.wasAccountOpen.toRight(MissingField("Missing wasAccountOpen"))
      whatWasTheAccountBalance <- account.whatWasTheAccountBalance.toRight(MissingField("Missing whatWasTheAccountBalance"))
      haveAccNumber            <- account.haveNumber.toRight(MissingField("Missing haveNumber"))
      accountIdentifier <-
        if (haveAccNumber) account.whatIsAccountNumber.toRight(MissingField("Missing whatIsAccountNumber"))
        else account.identifier.toRight(MissingField("Missing identifier"))
      havePayments <- account.havePayments.toRight(MissingField("Missing havePayments"))
      accountPayments <-
        if (havePayments) account.accountPayments.toRight(MissingField("accountPayments missing"))
        else Some(List.empty).toRight(MissingField("accountPayments missing"))
    } yield CrsAccount(
      account.numberType,
      accountIdentifier = AccountNumber(accountIdentifier),
      isUndocumented = isUndocumented,
      isDormant = isDormant,
      isClosed = isClosed,
      wasOpenInRP = wasAccountOpen,
      accountBalance = whatWasTheAccountBalance,
      howManyJointHolders = account.howManyJointAccountHolders,
      accountType = accountType,
      payments = if (havePayments && isAccountPaymentComplete(accountPayments)) {
        accountPayments
          .map(
            p => Payment(p.paymentType, p.accountPaymentsAmount.get)
          )
          .toList
      } else List.empty
    )

  // Account Holders
  private def toAccountHolder(accountHolder: AccountHolder, reportId: ReportId): Either[MappingError, Party] =
    accountHolder.individualOrOrganisation match {
      case Some(HolderIndividual)   => toIndividualAccountHolder(accountHolder, reportId)
      case Some(HolderOrganisation) => toOrganisationAccountHolder(accountHolder, reportId)
      case None                     => Left(MissingField("Missing individualOrOrganisation"))

    }

  // cpsos
  private def toCpso(cpso: ControllingOrSubstantialOwner, reportId: ReportId): Either[MappingError, Party] =
    cpso.individualOrOrganisation match {
      case Some(CpsoIndividual)   => toIndividualCpso(cpso, reportId)
      case Some(CpsoOrganisation) => toOrganisationCpso(cpso, reportId)
      case None                   => Left(MissingField("Missing individualOrOrganisation"))
    }

  private def toIndividualCpso(cpso: ControllingOrSubstantialOwner, reportId: ReportId): Either[MappingError, Party] =
    for {
      individualName <- cpso.individualName.toRight(MissingField("Missing individualName"))
      address        <- addressOf(cpso).toRight(MissingField("Missing address"))
      residency      <- residencyOf(cpso)
      IndParty <- reportId.regime match {
        case CRS =>
          for {
            selfCert <- cpso.selfCertification.toRight(MissingField("Missing selfCertification"))
            cpTypes  <- cpso.controllingPersonType.map(_.types).filter(_.nonEmpty).toRight(MissingField("Missing controllingPersonType"))
          } yield IndividualType.ControllingPerson(
            individualName = individualName,
            dateOfBirth = cpso.individualDateOfBirth,
            placeOfBirth = cpso.individualPlaceOfBirth,
            address = address,
            residency = residency,
            reportId = reportId,
            cpTypes = cpTypes,
            selfCert = selfCert
          )

        case _ =>
          Right(
            IndividualType.SubstantialOwner(
              individualName = individualName,
              dateOfBirth = cpso.individualDateOfBirth,
              placeOfBirth = cpso.individualPlaceOfBirth,
              address = address,
              residency = residency,
              reportId = reportId
            )
          )
      }
    } yield IndParty

  private def toOrganisationCpso(cpso: ControllingOrSubstantialOwner, reportId: ReportId): Either[MappingError, Party] =
    for {
      organisationName <- cpso.organisationName.toRight(MissingField("Missing organisationName"))
      address          <- addressOf(cpso).toRight(MissingField("Missing address"))
      residency        <- residencyOf(cpso)
    } yield OrgPartyType.SubstantialOwner(
      name = organisationName,
      address = address,
      residency = residency,
      reportId = reportId
    )

  private def toOrganisationAccountHolder(accountHolder: AccountHolder, reportId: ReportId): Either[MappingError, Party] =
    for {
      organisationName  <- accountHolder.organisationName.toRight(MissingField("AccountHolder missing organisationName"))
      address           <- addressOf(accountHolder).toRight(MissingField("AccountHolder missing address"))
      residency         <- residencyOf(accountHolder)
      accountHolderType <- accountHolder.accountHolderType.toRight(MissingField("AccountHolder missing accountHolderType"))
      orgParty <- reportId.regime match {
        case CRS =>
          for {
            crsType <- toOrganisationAccountHolderTypesCrs(accountHolderType)
              .toRight(MissingField(s"Not a CRS account holder type: $accountHolderType"))
            selfCert <- accountHolder.selfCertification.toRight(MissingField("AccountHolder missing selfCertification"))

          } yield OrgPartyType.CrsAccountHolder(
            name = organisationName,
            address = address,
            residency = residency,
            reportId = reportId,
            accountHolderType = crsType,
            interestTypes = interestTypesOf(accountHolder),
            selfCert = selfCert
          )
        case _ =>
          toOrganisationAccountHolderTypesFatca(accountHolderType)
            .map(
              fatcaType =>
                OrgPartyType.FatcaAccountHolder(
                  name = organisationName,
                  address = address,
                  residency = residency,
                  reportId = reportId,
                  accountHolderType = fatcaType
                )
            )
            .toRight(MissingField(s"Not a FATCA account holder type: $accountHolderType"))
      }

    } yield orgParty

  private def toIndividualAccountHolder(accountHolder: AccountHolder, reportId: ReportId): Either[MappingError, Party] =
    for {
      individualName <- accountHolder.individualName.toRight(MissingField("Missing individualName"))
      address        <- addressOf(accountHolder).toRight(MissingField("Missing address"))
      residency      <- residencyOf(accountHolder)
      individualType <- reportId.regime match {
        case CRS =>
          accountHolder.selfCertification
            .toRight(MissingField("Missing selfCertification"))
            .map(
              selfCert =>
                IndividualType.CrsIndividualAccountHolder(
                  individualName = individualName,
                  dateOfBirth = accountHolder.individualDateOfBirth,
                  placeOfBirth = accountHolder.individualPlaceOfBirth,
                  address = address,
                  residency = residency,
                  reportId = reportId,
                  interestTypes = interestTypesOf(accountHolder),
                  selfCert = selfCert
                )
            )
        case _ =>
          Right(
            IndividualType.FatcaIndividualAccountHolder(
              individualName = individualName,
              dateOfBirth = accountHolder.individualDateOfBirth,
              placeOfBirth = accountHolder.individualPlaceOfBirth,
              address = address,
              residency = residency,
              reportId = reportId
            )
          )

      }

    } yield individualType

  // helper methods

  private def addressOf(accountHolder: AccountHolder): Option[AddressModel] =
    accountHolder.ukAddressManual
      .orElse(accountHolder.ukAddressFromSelect.map(toUkAddress))
      .orElse(accountHolder.addressNonUk)

  private def addressOf(cpso: ControllingOrSubstantialOwner): Option[AddressModel] =
    cpso.ukAddressManual
      .orElse(cpso.ukAddressFromSelect.map(toUkAddress))
      .orElse(cpso.addressNonUk)

  private def toUkAddress(address: Address): UkAddress =
    UkAddress(
      addressLine1 = address.addressLine1,
      addressLine2 = address.addressLine2,
      city = address.town,
      county = address.addressLine3,
      postcode = address.postCode.getOrElse(""),
      country = address.country.code
    )

  private def residencyOf(accountHolder: AccountHolder): Either[MappingError, Seq[TaxResidentInformation]] =
    accountHolder.taxResidentCountries.filter(_.nonEmpty).toRight(MissingField("Missing taxResidentCountries"))

  private def residencyOf(cpso: ControllingOrSubstantialOwner): Either[MappingError, Seq[TaxResidentInformation]] =
    cpso.taxResidentCountries.filter(_.nonEmpty).toRight(MissingField("Missing taxResidentCountries"))

  private def toOrganisationAccountHolderTypesCrs(accountHolderType: AccountHolderTypes): Option[OrganisationCrs] =
    accountHolderType match {
      case PassiveNonFinancialWithOneOrMoreControllingPerson => Some(OrganisationCrs.PassiveWithMultiplePersons)
      case CrsReportablePerson                               => Some(OrganisationCrs.CrsReportable)
      case PassiveNonFinancialEntityThatIsCRSReportable      => Some(OrganisationCrs.PassiveCrsPerson)
      case _                                                 => None
    }

  private def toOrganisationAccountHolderTypesFatca(accountHolderType: AccountHolderTypes): Option[OrganisationFatca] =
    accountHolderType match {
      case OwnerDocumentedForeignFinancialInstitution => Some(OrganisationFatca.OwnerDocumented)
      case PassiveNFFEWithSubstantial                 => Some(OrganisationFatca.Passive)
      case NonParticipatingForeignFI                  => Some(OrganisationFatca.NonParticipating)
      case SpecifiedUSPerson                          => Some(OrganisationFatca.SpecifiedPerson)
      case _                                          => None
    }

  private def interestTypesOf(accountHolder: AccountHolder): Seq[EquityInterestType] =
    accountHolder.equityInterestType.map(_.types).getOrElse(Seq.empty)

  private def partition(parties: Seq[Party]): (Seq[IndividualType], Seq[OrgPartyType]) =
    parties.partitionMap {
      case individual: IndividualType => Left(individual)
      case organisation: OrgPartyType => Right(organisation)
    }

  private def sequence[A](values: Seq[Either[MappingError, A]]): Either[MappingError, Seq[A]] =
    values.foldRight[Either[MappingError, Seq[A]]](Right(Seq.empty))(
      (value, acc) =>
        value.flatMap(
          v => acc.map(v +: _)
        )
    )

}
