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

package utils.manual

import models.SubmissionsConstants.CRS
import models.manual.AccountType.{CrsAccount, FatcaAccount}
import models.manual.IndividualType.{ControllingPerson, CrsIndividualAccountHolder}
import models.manual.OrgPartyType.{CrsAccountHolder, FatcaAccountHolder, ReportingFIWithFiler, Sponsor}
import models.manual.accountHolders.{EquityInterestType, SelfCertification}
import models.manual.cpso.{ControllingPersonType, CpsoSelfCertification}
import models.manual.*
import models.{AddressNonUk, DocSpec, ReportId, UkAddress}

import java.time.LocalDate
import scala.xml.*

object XmlMarshaller {

  extension (elem: Elem)

    private def withPrefixRecursive(newPrefix: String): Elem =
      elem.copy(
        prefix = newPrefix,
        child = elem.child.map {
          case childElem: Elem => childElem.withPrefixRecursive(newPrefix)
          case other           => other
        }
      )

  extension (value: String)

    private def escapeSpecialCharacters: Unparsed =
      val escaped = Utility
        .escape(value)
        .replaceAll("['’`]", "&apos;")
      Unparsed(escaped)

  private def resCountryCodes(residency: TaxResidentInformation, repId: ReportId): NodeSeq =
    <sfa:ResCountryCode>{residency.country.code}</sfa:ResCountryCode>.copy(prefix = repId.getChildPrefix(true))

  private def taxIdToXml(residency: TaxResidentInformation, repId: ReportId, isIndividual: Boolean = false): NodeSeq =
    residency.taxIdentifierNumber
      .map(
        taxId =>
          val tinLabel = if (isIndividual && repId.regime == CRS) "TIN" else repId.tinLabel
          <sfa:TIN issuedBy={residency.country.code}>
              {taxId.escapeSpecialCharacters}
            </sfa:TIN>
            .copy(prefix = repId.getChildPrefix(true), label = tinLabel)
      )
      .getOrElse(NodeSeq.Empty)

  private def wrapElement(elementName: String, reportId: ReportId)(children: NodeSeq): Elem =
    Elem(
      prefix = reportId.parentPrefix,
      label = elementName,
      attributes = Null,
      scope = TopScope,
      minimizeEmpty = false,
      child = children*
    )

  private def ukAddressToAddressFix(address: UkAddress, repId: ReportId): NodeSeq =
    <sfa:Address>
      <sfa:CountryCode>{address.country}</sfa:CountryCode>
      <sfa:AddressFix>
        <sfa:Street>{
      if address.addressLine1.trim.nonEmpty then { address.addressLine1.escapeSpecialCharacters }
      else NodeSeq.Empty
    }</sfa:Street>{
      address.county
        .map(
          coun =>
            if (coun.trim.nonEmpty) {
              <sfa:DistrictName>{coun.escapeSpecialCharacters}</sfa:DistrictName>
            } else NodeSeq.Empty
        )
        .getOrElse(NodeSeq.Empty)
    }<sfa:PostCode>{
      if address.postcode.trim.nonEmpty then { address.postcode }
      else NodeSeq.Empty
    }</sfa:PostCode>
        <sfa:City>{address.city.escapeSpecialCharacters}</sfa:City>
      </sfa:AddressFix>
      <sfa:AddressFree>{
      if address.addressFreeFormat.trim.nonEmpty then { address.addressFreeFormat.escapeSpecialCharacters }
      else NodeSeq.Empty
    }</sfa:AddressFree>
    </sfa:Address>.withPrefixRecursive(newPrefix = repId.getChildPrefix(false)).copy(prefix = repId.getChildPrefix(true))

  private def nonUkAddressToAddressFix(address: AddressNonUk, repId: ReportId): NodeSeq =
    <sfa:Address>
      <sfa:CountryCode>{address.country}</sfa:CountryCode>
      <sfa:AddressFix>
        <sfa:Street>
         {
      if address.addressLine1.trim.nonEmpty then { address.addressLine1.escapeSpecialCharacters }
      else NodeSeq.Empty
    }
        </sfa:Street>{
      address.addressLine4
        .map(
          reg =>
            if (reg.trim.nonEmpty) {
              <sfa:DistrictName>{reg.escapeSpecialCharacters}</sfa:DistrictName>
            } else
              NodeSeq.Empty
        )
        .getOrElse(NodeSeq.Empty)
    }{
      address.postcode
        .map(
          postCode => <sfa:PostCode>
        {postCode}
      </sfa:PostCode>
        )
        .getOrElse(NodeSeq.Empty)
    }<sfa:City>
        {address.addressLine3.escapeSpecialCharacters}
      </sfa:City>
      </sfa:AddressFix>
      <sfa:AddressFree>
        {address.addressFreeFormat.escapeSpecialCharacters}
      </sfa:AddressFree>
    </sfa:Address>.withPrefixRecursive(newPrefix = repId.getChildPrefix(false)).copy(prefix = repId.getChildPrefix(true))

  private def filerCategoryToXml(filer: String): NodeSeq =
    <ftc:FilerCategory>{filer}</ftc:FilerCategory>

  // CrsXML_v3.0.xsd AccountHolder_Type: EquityInterestType*, SelfCert, then Individual | (Organisation + AcctHolderType)
  private def crsAccountHolderToXml(selfCertification: SelfCertification, interestTypes: Seq[EquityInterestType]): NodeSeq =
    NodeSeq.fromSeq(
      interestTypes.map(
        intType => <crs:EquityInterestType>{intType.xmlValue}</crs:EquityInterestType>
      )
    ) ++ <crs:SelfCert>{selfCertification.toString}</crs:SelfCert>

  private def accountHolderToXml(accountHolderType: String, reportId: ReportId): NodeSeq =
    <ftc:AcctHolderType>{accountHolderType}</ftc:AcctHolderType>.copy(prefix = reportId.parentPrefix)

  // Schema order:
  //   CRS  AccountHolder_Type        : EquityInterestType*, SelfCert, (Individual | (Organisation, AcctHolderType))
  //   FATCA AccountHolder_Type       : (Individual | (Organisation, AcctHolderType))
  //   CRS/FATCA ReportingFI, Sponsor : ResCountryCode*, TIN*/IN*, Name, Address, FilerCategory?   (no Organisation wrapper)
  //   FATCA SubstantialOwner         : Organisation
  // DocSpec is the last child of Sponsor, ReportingFi and ReportingFiWithFiler
  def toOrganisationPartyType(organisation: OrgPartyType, docSpec: Option[DocSpec] = None): Elem = {
    val reportId = organisation.reportId

    val addressFix = organisation.address match {
      case uk: UkAddress        => ukAddressToAddressFix(uk, reportId)
      case abroad: AddressNonUk => nonUkAddressToAddressFix(abroad, reportId)
    }

    val orgName = <sfa:Name>
        {organisation.name.escapeSpecialCharacters}
      </sfa:Name>.copy(prefix = reportId.getChildPrefix(true))
    val taxIds: NodeSeq =
      NodeSeq.fromSeq(organisation.residency.flatMap(resCountryCodes(_, reportId))) ++ NodeSeq.fromSeq(organisation.residency.flatMap(taxIdToXml(_, reportId)))
    val partyContent = taxIds ++ orgName ++ addressFix

    // CRS account holders: EquityInterestType*, SelfCert come before the party content
    val beforeParty: NodeSeq = organisation match {
      case accountHolder: CrsAccountHolder => crsAccountHolderToXml(accountHolder.selfCert, accountHolder.interestTypes)
      case _                               => NodeSeq.Empty
    }

    // AcctHolderType, FilerCategory are sibling of the party content. AcctHolderType no longer inside organization tag
    val afterParty: NodeSeq = organisation match {
      case accountHolder: CrsAccountHolder   => accountHolderToXml(accountHolder.accountHolderType.toString, reportId)
      case accountHolder: FatcaAccountHolder => accountHolderToXml(accountHolder.accountHolderType.toString, reportId)
      case reportingFi: ReportingFIWithFiler => filerCategoryToXml(reportingFi.filerCategory.xmlValue)
      case sponsor: Sponsor                  => filerCategoryToXml(sponsor.filerCategory.xmlValue)
      case _                                 => NodeSeq.Empty
    }

    val childContent =
      if (wrapsOrganisation(organisation)) {
        wrapElement("Organisation", reportId)(partyContent) ++ afterParty
      } else {
        partyContent ++ afterParty
      }

    val dcSpecXml = docSpec.map(docSpecToXml(_, reportId)).getOrElse(NodeSeq.Empty)

    wrapElement(organisation.xmlElementName, reportId)(beforeParty ++ childContent ++ dcSpecXml)
  }

  // Only account holders and substantial owners carry an Organisation element. Reporting FIs and sponsors shouldnt be wrapped in organisation.
  private def wrapsOrganisation(organisation: OrgPartyType): Boolean =
    organisation.xmlElementName == "AccountHolder" || organisation.xmlElementName == "SubstantialOwner"

  private def createNameType(firstName: String, lastName: String, reportId: ReportId) =
    <sfa:Name>
      <sfa:FirstName>
        {firstName.escapeSpecialCharacters}
      </sfa:FirstName>
      <sfa:LastName>
        {lastName.escapeSpecialCharacters}
      </sfa:LastName>
    </sfa:Name>.withPrefixRecursive(newPrefix = reportId.getChildPrefix(true))

  private def createBirthInfo(reportId: ReportId,
                              birthDate: Option[LocalDate],
                              country: Option[CountryBirthInfo],
                              city: Option[CityBirthInfo],
                              region: Option[RegionBirthInfo]
  ): NodeSeq =
    if (birthDate.orElse(country).orElse(city).orElse(region).isDefined) {
      <sfa:BirthInfo>
        {
        birthDate
          .map(
            birth => <sfa:BirthDate>
              {birth.toString}
            </sfa:BirthDate>
          )
          .getOrElse(NodeSeq.Empty)
      }{
        city
          .map(
            cityOfBirth => <sfa:City>
        {cityOfBirth.city.escapeSpecialCharacters}
      </sfa:City>
          )
          .getOrElse(NodeSeq.Empty)
      }{
        region
          .map(
            citySubEntity => <sfa:CitySubentity>
        {citySubEntity.region.escapeSpecialCharacters}
      </sfa:CitySubentity>
          )
          .getOrElse(NodeSeq.Empty)
      }{
        country
          .map(
            countOfBirth => <sfa:CountryInfo>
              <sfa:CountryCode>{countOfBirth.country}</sfa:CountryCode>
            </sfa:CountryInfo>
          )
          .getOrElse(NodeSeq.Empty)
      }
      </sfa:BirthInfo>.withPrefixRecursive(newPrefix = reportId.getChildPrefix(true))
    } else NodeSeq.Empty

  private def createCPInfo(selfCert: CpsoSelfCertification, cpTypes: Seq[ControllingPersonType]): NodeSeq =
    NodeSeq.fromSeq(
      cpTypes.map(
        cpType => <crs:CtrlgPersonType>{cpType.xmlValue}</crs:CtrlgPersonType>
      )
    ) ++
      <crs:SelfCert>{selfCert.toString}</crs:SelfCert>

  // Schema order:
  //   CRS  AccountHolder_Type     : EquityInterestType*, SelfCert, Individual
  //   CRS  ControllingPerson_Type : Individual, CtrlgPersonType*, SelfCert
  //   FATCA SubstantialOwner_Type : Individual
  //   FATCA SubstantialOwner_Type > Individual sub elements : ResCountryCode+, TIN*, Name, Address+, Nationality*, BirthInfo?
  def toIndividualType(individual: IndividualType): Elem = {
    val reportId = individual.reportId

    val addressFix = individual.address match {
      case uk: UkAddress        => ukAddressToAddressFix(uk, reportId)
      case abroad: AddressNonUk => nonUkAddressToAddressFix(abroad, reportId)
    }
    val isIndividual   = true
    val individualName = createNameType(individual.firstName, individual.lastName, reportId)
    val birthInfo      = createBirthInfo(reportId, individual.birthDate, individual.country, individual.city, individual.region)
    val taxIds: NodeSeq = NodeSeq.fromSeq(individual.residency.flatMap(resCountryCodes(_, reportId))) ++ NodeSeq.fromSeq(
      individual.residency.flatMap(taxIdToXml(_, reportId, isIndividual))
    )
    val personContent = taxIds ++ individualName ++ addressFix ++ birthInfo

    val beforeIndividual: NodeSeq = individual match {
      case accountHolder: CrsIndividualAccountHolder => crsAccountHolderToXml(accountHolder.selfCert, accountHolder.interestTypes)
      case _                                         => NodeSeq.Empty
    }

    val afterIndividual: NodeSeq = individual match {
      case controllingPerson: ControllingPerson => createCPInfo(controllingPerson.selfCert, controllingPerson.cpTypes)
      case _                                    => NodeSeq.Empty
    }

    wrapElement(individual.xmlElementName, reportId)(
      beforeIndividual ++ wrapElement("Individual", reportId)(personContent) ++ afterIndividual
    )
  }

  private def createPaymentType(payment: Payment, reportId: ReportId): NodeSeq =
    <ftc:Payment>
      <ftc:Type>{payment.paymentType.toString}</ftc:Type>
      <ftc:PaymentAmnt currCode={payment.amount.currency.code}>{payment.amount.amount}</ftc:PaymentAmnt>
    </ftc:Payment>.withPrefixRecursive(reportId.parentPrefix)

  private def accountBalanceToXml(account: AccountType): NodeSeq =
    account match {
      case crsAccount: CrsAccount =>
        <crs:AccountBalance currCode={crsAccount.balance.currency.code}>{crsAccount.balance.amount}</crs:AccountBalance>

      case fatcaAccount: FatcaAccount =>
        <ftc:AccountBalance currCode={fatcaAccount.balance.currency.code}>{fatcaAccount.balance.amount}</ftc:AccountBalance>
    }

  private def getCrsAccountNumber(account: CrsAccount): NodeSeq = {
    val accountNumber = account.numberType
      .map(
        numType =>
          <crs:AccountNumber AcctNumberType={numType.xmlValue} UndocumentedAccount={account.isUndocumented.toString} ClosedAccount={
            account.isClosed.toString
          } DormantAccount={account.isDormant.toString}>{account.accountIdentifier.id.escapeSpecialCharacters}</crs:AccountNumber>
      )
      .getOrElse(<crs:AccountNumber UndocumentedAccount={account.isUndocumented.toString} ClosedAccount={account.isClosed.toString} DormantAccount={
        account.isDormant.toString
      }>{account.accountIdentifier.id}</crs:AccountNumber>)

    accountNumber
  }

  private def getFatcaAccountNumber(ac: FatcaAccount): NodeSeq =
    ac.numberType
      .map(
        numType => <ftc:AccountNumber AcctNumberType={numType.xmlValue}>{ac.accountNumber.escapeSpecialCharacters}</ftc:AccountNumber>
      )
      .getOrElse(<ftc:AccountNumber>{ac.accountNumber.escapeSpecialCharacters}</ftc:AccountNumber>) ++ <ftc:AccountClosed>{ac.isClosed}</ftc:AccountClosed>

  private def accountNumberToXml(account: AccountType): NodeSeq =
    account match {
      case crsAccount: CrsAccount     => getCrsAccountNumber(crsAccount)
      case fatcaAccount: FatcaAccount => getFatcaAccountNumber(fatcaAccount)
    }

  // Everything that follows the account holders
  private def accountTotalsToXml(account: AccountType, reportId: ReportId): NodeSeq =
    account match {
      case crsAccount: CrsAccount =>
        accountBalanceToXml(crsAccount) ++
          crsAccount.payments.flatMap(
            payment => createPaymentType(payment, reportId)
          ) ++
          <crs:DDProcedure>{crsAccount.wasOpenInRP.xmlValue}</crs:DDProcedure> ++
          <crs:AccountType>{crsAccount.accountType}</crs:AccountType> ++
          crsAccount.howManyJointHolders
            .map(
              holders => <crs:JointAccount>
                <crs:Number>{holders}</crs:Number>
              </crs:JointAccount>
            )
            .getOrElse(NodeSeq.Empty)

      case fatcaAccount: FatcaAccount =>
        accountBalanceToXml(fatcaAccount) ++ fatcaAccount.payments.flatMap(
          payment => createPaymentType(payment, reportId)
        )
    }

  // AccountReport order (CrsXML_v3.0.xsd / FatcaXML_v2.0.1.xsd):
  //   CRS  : DocSpec, AccountNumber, AccountHolder*, ControllingPerson*, AccountBalance, Payment*, DDProcedure, AccountType, JointAccount?
  //   FATCA: DocSpec, AccountNumber, AccountClosed?, AccountHolder, SubstantialOwner*, AccountBalance, Payment*, CARRef?, AdditionalData?
  //   DocSpec is the first child of AccountReport
  def toAccountReport(account: AccountType, reportId: ReportId, docSpec: Option[DocSpec] = None)(accountHolderAndMaybeSoCp: NodeSeq): Elem = {

    val accountSpecifics = wrapElement(
      "AccountReport",
      reportId
    )(
      docSpec.map(docSpecToXml(_, reportId)).getOrElse(NodeSeq.Empty) ++
        accountNumberToXml(account) ++
        accountHolderAndMaybeSoCp ++
        accountTotalsToXml(account, reportId)
    )
    accountSpecifics
  }

  def docSpecToXml(docSpec: DocSpec, reportId: ReportId): Elem = {
    val childPrefix = if (reportId.regime == CRS) "stf" else "ftc"
    def child(label: String, value: String) =
      Elem(prefix = childPrefix, label = label, attributes = Null, scope = TopScope, minimizeEmpty = false, Text(value))

    val children: Seq[Node] = Seq(
      child("DocTypeIndic", docSpec.docTypeIndic.xmlValue),
      child("DocRefId", docSpec.docRefId)
    ) ++
      docSpec.corrMessageRefId.map(child("CorrMessageRefId", _)).toSeq ++
      docSpec.corrDocRefId.map(child("CorrDocRefId", _)).toSeq

    Elem(prefix = reportId.parentPrefix, "DocSpec", attributes = Null, scope = TopScope, minimizeEmpty = false, children*)
  }

  def buildFatcaNilReportXml(docSpec: DocSpec, reportId: ReportId): Elem = {
    val prefix = "ftc"
    def child(label: String, value: String) =
      Elem(prefix = prefix, label = label, attributes = Null, scope = TopScope, minimizeEmpty = false, Text(value))

    val children = docSpecToXml(docSpec, reportId) ++
      Seq(child("NoAccountToReport", "yes"))

    Elem(prefix = prefix, "NilReport", attributes = Null, scope = TopScope, minimizeEmpty = false, children*)
  }

}
