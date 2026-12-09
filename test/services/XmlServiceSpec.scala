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

import base.{SpecBase, XmlHelpers}
import models.NumberType.Iban
import models.SubmissionsConstants.FATCA
import models.manual.AccountType.{CrsAccount, FatcaAccount}
import models.manual.IndividualType.{ControllingPerson, CrsIndividualAccountHolder, SubstantialOwner}
import models.{AccountBalance, Currency, DocTypeIndic, ReportId, UkAddress}
import models.manual.{IndividualType, OrgPartyType, Payment, TaxResidentInformation}
import models.manual.OrgPartyType.{CrsAccountHolder, FatcaAccountHolder, ReportingFI, ReportingFIWithFiler, Sponsor}
import models.manual.account.{AccountNumber, AccountPaymentsAmount}
import models.manual.account.PaymentType.{CRSDividends, FATCADividends}
import models.manual.account.WhatAccountType.Depository
import models.manual.account.report.AccountReportForMarshaller
import models.manual.accountHolders.EquityInterestType.{BeneficiaryEquivalent, SettlorOfTrust}
import models.manual.accountHolders.OrganisationCrs.PassiveWithMultiplePersons
import models.manual.accountHolders.OrganisationFatca.OwnerDocumented
import models.manual.accountHolders.SelfCertification.{NotReported, Yes}
import models.manual.accountHolders.{IndividualDateOfBirth, IndividualName, IndividualPlaceOfBirth}
import models.manual.cpso.ControllingPersonType.OwnershipOfLegalPerson
import models.manual.filercategory.WhatTypeOfFiler.Registered
import models.manual.filercategory.WhatTypeOfFilerIsSponsor.DirectNonFinancial
import models.manual.xml.XmlRegime.{XML_CRS, XML_FATCA}
import models.manual.xml.XmlReportType.{NewInformation, NilReport}
import models.manual.xml.{AccountReportsEmpty, CreateXmlReportPayload, MissingReportingFI, XmlRegime, XmlReportType}
import models.response.{AddressDetails, Country, FIDetail}
import utils.XMLValidator

import java.time.LocalDate
import scala.xml.{Elem, XML}

class XmlServiceSpec extends SpecBase with XmlHelpers {
  val xmlService   = new XmlService
  val messageRefId = "some-message-ref-id"

  private val residency: TaxResidentInformation = TaxResidentInformation(Country("GB", "United Kingdom"), taxIdentifierNumber = Some("12345"))
  private val ukAddress                         = UkAddress("1 Street", None, "Leeds", None, "LS1 1AA", "GB")
  private val payments                          = List(Payment(CRSDividends, AccountPaymentsAmount(Currency.GBP, "400")))
  private val fatcaPayments                     = List(Payment(FATCADividends, AccountPaymentsAmount(Currency.GBP, "400")))
  val selfCert                                  = models.manual.cpso.CpsoSelfCertification.NotReported
  val accountBalance                            = AccountBalance(Currency.GBP, "200")

  val sponsorWithFilerCategory = Sponsor(
    name = "FATCA Org",
    address = ukAddress,
    residency = Seq(residency),
    reportId = reportId.copy(regime = FATCA),
    filerCategory = DirectNonFinancial
  )

  private val fiDetail = FIDetail(
    FIID = "TES683373339",
    FIName = "First FI",
    SubscriptionID = "subscription-id",
    TINDetails = None,
    GIIN = None,
    IsFIUser = true,
    AddressDetails = AddressDetails("1 Street", None, None, None, Some("GB"), None),
    PrimaryContactDetails = None,
    SecondaryContactDetails = None
  )

  val fatcAccount = FatcaAccount(
    numberType = Some(Iban),
    accountIdentifier = AccountNumber(id = "account1"),
    balance = accountBalance,
    isClosed = true,
    payments = fatcaPayments
  )

  val crsAccount = CrsAccount(
    numberType = Some(Iban),
    accountIdentifier = AccountNumber("account1"),
    isUndocumented = false,
    isDormant = false,
    isClosed = false,
    wasOpenInRP = models.manual.account.WasAccountOpen.Yes,
    accountBalance = AccountBalance(Currency.GBP, "200"),
    howManyJointHolders = None,
    accountType = Depository,
    payments = payments
  )

  val crsIndividualAccountHolder = CrsIndividualAccountHolder(
    individualName = IndividualName("James", "Bond"),
    dateOfBirth = Some(IndividualDateOfBirth(LocalDate.of(1999, 12, 12))),
    placeOfBirth = Some(IndividualPlaceOfBirth(Some("London"), Some("Greater London"), "GB")),
    address = ukAddress,
    residency = Seq(residency),
    reportId = reportId,
    interestTypes = Seq(SettlorOfTrust),
    selfCert = NotReported
  )

  val fatcaAccountHolder = FatcaAccountHolder(
    name = "FATCA Org",
    address = ukAddress,
    residency = Seq(residency),
    reportId = reportId.copy(regime = FATCA),
    accountHolderType = OwnerDocumented
  )

  val crsOrganisationAccountHolder = CrsAccountHolder(
    name = "CRS Org Ltd",
    address = ukAddress,
    residency = Seq(residency),
    reportId = reportId,
    accountHolderType = PassiveWithMultiplePersons,
    interestTypes = Seq(BeneficiaryEquivalent),
    selfCert = Yes
  )

  val controllingPerson = ControllingPerson(
    individualName = models.manual.cpso.IndividualName("James", "Bond"),
    dateOfBirth = Some(IndividualDateOfBirth(LocalDate.of(1999, 12, 12))),
    placeOfBirth = Some(models.manual.cpso.IndividualPlaceOfBirth(Some("London"), Some("Greater London"), "GB")),
    address = ukAddress,
    residency = Seq(residency),
    reportId = reportId,
    cpTypes = Seq(OwnershipOfLegalPerson),
    selfCert = selfCert
  )

  val substantialOwner = IndividualType.SubstantialOwner(
    individualName = models.manual.cpso.IndividualName("James", "Bond"),
    dateOfBirth = Some(IndividualDateOfBirth(LocalDate.of(1999, 12, 12))),
    placeOfBirth = Some(models.manual.cpso.IndividualPlaceOfBirth(Some("London"), Some("Greater London"), "GB")),
    address = ukAddress,
    residency = Seq(residency),
    reportId = reportId.copy(regime = FATCA)
  )

  val orgSubstantialOwner = OrgPartyType.SubstantialOwner(
    name = "Fatca Org",
    address = ukAddress,
    residency = Seq(residency),
    reportId = reportId.copy(regime = FATCA)
  )

  val reportingFIWithFiler = ReportingFIWithFiler(
    name = "FATCA Org",
    address = ukAddress,
    residency = Seq(residency),
    reportId = reportId.copy(regime = FATCA),
    filerCategory = Registered
  )

  private def reportingFi(report: ReportId = reportId): OrgPartyType.ReportingFI =
    OrgPartyType.ReportingFI("First FI", ukAddress, Seq(residency), report)

  private def sponsor(report: ReportId = reportId): OrgPartyType.Sponsor =
    OrgPartyType.Sponsor("Sponsor Ltd", ukAddress, Seq(residency), report, DirectNonFinancial)

  def createPayLoad(messageRefId: String = messageRefId,
                    xmlRegime: XmlRegime,
                    reportId: ReportId,
                    xmlReportType: XmlReportType,
                    accountReports: Seq[AccountReportForMarshaller] = Seq.empty,
                    reportFi: Option[ReportingFI | ReportingFIWithFiler] = None,
                    sponsor: Option[OrgPartyType.Sponsor] = None,
                    messageTypeIndic: Option[String] = None,
                    docTypeIndic: Option[String] = None
  ): CreateXmlReportPayload =
    CreateXmlReportPayload(
      messageRefId,
      xmlRegime,
      xmlReportType,
      reportId,
      reportFi = reportFi,
      sponsor = sponsor,
      docTypeIndic = docTypeIndic,
      accountReports = accountReports
    )
  "AeoiXmlService.createXml" - {

    "crs" - {
      val crsXsdPath = "/xsd/crs/CrsXML_v3.0.xsd"
      "must create a nil report with messagespac without a body" in {
        val payload = createPayLoad(reportId = reportId, xmlReportType = NilReport, xmlRegime = XML_CRS)
        val xml = xmlService.createXml(payload, reportId) match {
          case Right(value) => value
          case Left(error)  => fail(s"XML creation failed: $error")
        }
        val parsed = XML.loadString(xml.toString)

        parsed.prefix mustBe "crs"
        parsed.attributes.asAttrMap("version") mustBe "3.0"
        parsed.label mustBe "CRS_OECD"

        parsed.namespace mustBe "urn:oecd:ties:crs:v3"
        (parsed \ "MessageSpec" \ "SendingCompanyIN").text mustBe "TestfiID"
        (parsed \ "MessageSpec" \ "TransmittingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "TransmittingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "ReceivingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "MessageType").text mustBe "CRS"
        (parsed \ "MessageSpec" \ "MessageRefId").text mustBe messageRefId
        (parsed \ "MessageSpec" \ "MessageTypeIndic").text mustBe "CRS703"
        (parsed \ "MessageSpec" \ "ReportingPeriod").text mustBe "2025-12-31"
        (parsed \ "MessageSpec" \ "Timestamp").text.matches("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{6}Z$""") mustBe true

        (parsed \ "MessageSpec").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "SendingCompanyIN",
              "TransmittingCountry",
              "ReceivingCountry",
              "MessageType",
              "MessageRefId",
              "MessageTypeIndic",
              "ReportingPeriod",
              "Timestamp"
            )
          case _ => fail("MessageSpec not found")
        }

        (parsed \ "CrsBody").headOption.isEmpty mustBe true

        val result = XMLValidator.validate(parsed, crsXsdPath)

        result.isLeft mustBe false

      }

      "must create a new information report with messageSpec reporting FI and account reports grouped in correct sections for Organisation account holder and individual cpso" in {
        val accountReports = Seq(
          AccountReportForMarshaller(
            crsAccount,
            individualAccountHolders = Seq(crsIndividualAccountHolder),
            individualCpsos = Seq(controllingPerson)
          )
        )
        val payload = createPayLoad(reportId = reportId,
                                    xmlReportType = NewInformation,
                                    xmlRegime = XML_CRS,
                                    reportFi = Some(reportingFi()),
                                    accountReports = accountReports
        )

        val xml = xmlService.createXml(payload, reportId) match {
          case Right(value) => value
          case Left(error)  => fail(s"XML creation failed: $error")
        }
        val parsed = XML.loadString(xml.toString)
        parsed.prefix mustBe "crs"
        parsed.attributes.asAttrMap("version") mustBe "3.0"
        parsed.label mustBe "CRS_OECD"

        parsed.namespace mustBe "urn:oecd:ties:crs:v3"
        (parsed \ "MessageSpec" \ "SendingCompanyIN").text mustBe "TestfiID"
        (parsed \ "MessageSpec" \ "TransmittingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "ReceivingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "MessageType").text mustBe "CRS"
        (parsed \ "MessageSpec" \ "MessageRefId").text mustBe messageRefId
        (parsed \ "MessageSpec" \ "MessageTypeIndic").text mustBe "CRS701"
        (parsed \ "MessageSpec" \ "ReportingPeriod").text mustBe "2025-12-31"
        (parsed \ "MessageSpec" \ "Timestamp").text.matches("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{6}Z$""") mustBe true

        (parsed \ "CrsBody").headOption.isDefined mustBe true
        val crsBodyRoot = parsed \ "CrsBody"

        (crsBodyRoot \ "ReportingFI").headOption.isDefined mustBe true
        (crsBodyRoot \ "ReportingGroup").headOption.isDefined mustBe true

        (crsBodyRoot \ "ReportingFI" \ "DocSpec" \ "DocTypeIndic").text mustBe "OECD1"
        (crsBodyRoot \ "ReportingGroup" \ "AccountReport" \ "DocSpec" \ "DocTypeIndic").text mustBe "OECD1"

        (parsed \ "CrsBody").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "ReportingFI",
              "ReportingGroup"
            )
        }

        (parsed \ "CrsBody" \ "ReportingFI").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "ResCountryCode",
              "IN",
              "Name",
              "Address",
              "DocSpec"
            )
        }

        (parsed \ "CrsBody" \ "ReportingFI").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "ResCountryCode",
              "IN",
              "Name",
              "Address",
              "DocSpec"
            )
        }

        (parsed \ "CrsBody" \ "ReportingGroup" \ "AccountReport").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "DocSpec",
              "AccountNumber",
              "AccountHolder",
              "ControllingPerson",
              "AccountBalance",
              "Payment",
              "DDProcedure",
              "AccountType"
            )
        }

        val result = XMLValidator.validate(parsed, crsXsdPath)

        result.isLeft mustBe false
      }

      "must create a new information report with messageSpec reporting FI and account reports grouped in correct sections for Individual ah and cpso" in {
        val accountReports = Seq(
          AccountReportForMarshaller(
            crsAccount,
            orgAccountHolders = Seq(crsOrganisationAccountHolder),
            individualCpsos = Seq(controllingPerson)
          )
        )
        val payload = createPayLoad(reportId = reportId,
                                    xmlReportType = NewInformation,
                                    xmlRegime = XML_CRS,
                                    reportFi = Some(reportingFi()),
                                    accountReports = accountReports
        )

        val xml = xmlService.createXml(payload, reportId) match {
          case Right(value) => value
          case Left(error)  => fail(s"XML creation failed: $error")
        }
        val parsed = XML.loadString(xml.toString)

        parsed.prefix mustBe "crs"
        parsed.attributes.asAttrMap("version") mustBe "3.0"
        parsed.label mustBe "CRS_OECD"

        parsed.namespace mustBe "urn:oecd:ties:crs:v3"
        (parsed \ "MessageSpec" \ "SendingCompanyIN").text mustBe "TestfiID"
        (parsed \ "MessageSpec" \ "TransmittingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "ReceivingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "MessageType").text mustBe "CRS"
        (parsed \ "MessageSpec" \ "MessageRefId").text mustBe messageRefId
        (parsed \ "MessageSpec" \ "MessageTypeIndic").text mustBe "CRS701"
        (parsed \ "MessageSpec" \ "ReportingPeriod").text mustBe "2025-12-31"
        (parsed \ "MessageSpec" \ "Timestamp").text.matches("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{6}Z$""") mustBe true

        (parsed \ "CrsBody").headOption.isDefined mustBe true
        val crsBodyRoot = parsed \ "CrsBody"

        (crsBodyRoot \ "ReportingFI").headOption.isDefined mustBe true
        (crsBodyRoot \ "ReportingGroup").headOption.isDefined mustBe true

        (parsed \ "CrsBody").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "ReportingFI",
              "ReportingGroup"
            )
          case _ => fail("Missing CrsBody elements")
        }

        (parsed \ "CrsBody" \ "ReportingFI").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "ResCountryCode",
              "IN",
              "Name",
              "Address",
              "DocSpec"
            )
          case _ => fail("Missing ReportingFI elements")
        }

        (parsed \ "CrsBody" \ "ReportingFI").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "ResCountryCode",
              "IN",
              "Name",
              "Address",
              "DocSpec"
            )
          case _ => fail("Missing ReportingFI elements")
        }

        (parsed \ "CrsBody" \ "ReportingGroup" \ "AccountReport").headOption match {
          case Some(elem: Elem) =>
            childLabels(elem) mustBe Seq(
              "DocSpec",
              "AccountNumber",
              "AccountHolder",
              "ControllingPerson",
              "AccountBalance",
              "Payment",
              "DDProcedure",
              "AccountType"
            )
          case _ => fail("Missing AccountReport elements")
        }

        val result = XMLValidator.validate(parsed, crsXsdPath)

        result.isLeft mustBe false
      }

      "must fail with missing reportFi for a crs new information without a reportingFI" in {
        val payload = createPayLoad(reportId = reportId, xmlReportType = NewInformation, xmlRegime = XML_CRS, reportFi = None)

        xmlService.createXml(payload, reportId) mustBe Left(MissingReportingFI())
      }

      "must fail with Account Reports Empty for a crs new information without any accounts reports to report" in {
        val payload = createPayLoad(reportId = reportId, xmlReportType = NewInformation, xmlRegime = XML_CRS, reportFi = Some(reportingFi()))

        xmlService.createXml(payload, reportId) mustBe Left(AccountReportsEmpty())
      }
    }

    "fatca" - {
      val fatcaXsdPath = "/xsd/fatca/FatcaXML_v2.0.1.xsd"
      "must create a nil report with sponsor, reportingFI and nil tags" in {
        val fatcaReportId = reportId.copy(regime = FATCA)
        val payload = createPayLoad(reportId = fatcaReportId,
                                    xmlReportType = NilReport,
                                    xmlRegime = XML_FATCA,
                                    reportFi = Some(reportingFi(fatcaReportId)),
                                    sponsor = Some(sponsorWithFilerCategory)
        )

        val xml = xmlService.createXml(payload, fatcaReportId) match {
          case Right(value) => value
          case Left(error)  => fail(s"XML creation failed: $error")
        }
        val parsed = XML.loadString(xml.toString)

        parsed.prefix mustBe "ftc"
        parsed.attributes.asAttrMap("version") mustBe "2.0"
        parsed.label mustBe "FATCA_OECD"

        parsed.namespace mustBe "urn:oecd:ties:fatca:v2"

        (parsed \ "MessageSpec" \ "SendingCompanyIN").text mustBe "TestfiID"
        (parsed \ "MessageSpec" \ "TransmittingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "ReceivingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "MessageType").text mustBe "FATCA"
        (parsed \ "MessageSpec" \ "MessageRefId").text mustBe messageRefId
        (parsed \ "MessageSpec" \ "ReportingPeriod").text mustBe "2025-12-31"
        (parsed \ "MessageSpec" \ "Timestamp").text.matches("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{6}Z$""") mustBe true

        (parsed \ "FATCA").headOption.isDefined mustBe true
        val fatcaBodyRoot = parsed \ "FATCA"

        (fatcaBodyRoot \ "ReportingFI").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup" \ "Sponsor").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup" \ "NilReport").headOption.isDefined mustBe true

        (fatcaBodyRoot \ "ReportingFI" \ "DocSpec" \ "DocTypeIndic").text mustBe "FATCA1"
        (fatcaBodyRoot \ "ReportingGroup" \ "Sponsor" \ "DocSpec" \ "DocTypeIndic").text mustBe "FATCA1"
        (fatcaBodyRoot \ "ReportingGroup" \ "NilReport" \ "DocSpec" \ "DocTypeIndic").text mustBe "FATCA1"

        val result = XMLValidator.validate(parsed, fatcaXsdPath)

        result.isLeft mustBe false
      }

      "must fail with missing reportFi for a fatca nil report without a reportingFI" in {
        val fatcaReportId = reportId.copy(regime = FATCA)
        val payload =
          createPayLoad(reportId = fatcaReportId, xmlReportType = NilReport, xmlRegime = XML_FATCA, reportFi = None, sponsor = Some(sponsorWithFilerCategory))

        xmlService.createXml(payload, fatcaReportId) mustBe Left(MissingReportingFI())
      }

      "must create a nil report with reportingFiWithFiler and nil tags" in {
        val fatcaReportId = reportId.copy(regime = FATCA)
        val payload       = createPayLoad(reportId = fatcaReportId, xmlReportType = NilReport, xmlRegime = XML_FATCA, reportFi = Some(reportingFIWithFiler))

        val xml = xmlService.createXml(payload, fatcaReportId) match {
          case Right(value) => value
          case Left(error)  => fail(s"XML creation failed: $error")
        }
        val parsed = XML.loadString(xml.toString)

        parsed.prefix mustBe "ftc"
        parsed.attributes.asAttrMap("version") mustBe "2.0"
        parsed.label mustBe "FATCA_OECD"

        parsed.namespace mustBe "urn:oecd:ties:fatca:v2"

        (parsed \ "MessageSpec" \ "SendingCompanyIN").text mustBe "TestfiID"
        (parsed \ "MessageSpec" \ "TransmittingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "ReceivingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "MessageType").text mustBe "FATCA"
        (parsed \ "MessageSpec" \ "MessageRefId").text mustBe messageRefId
        (parsed \ "MessageSpec" \ "ReportingPeriod").text mustBe "2025-12-31"
        (parsed \ "MessageSpec" \ "Timestamp").text.matches("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{6}Z$""") mustBe true

        (parsed \ "FATCA").headOption.isDefined mustBe true
        val fatcaBodyRoot = parsed \ "FATCA"

        (fatcaBodyRoot \ "ReportingFI").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup" \ "Sponsor").headOption.isDefined mustBe false
        (fatcaBodyRoot \ "ReportingGroup" \ "NilReport").headOption.isDefined mustBe true

        (fatcaBodyRoot \ "ReportingFI" \ "DocSpec" \ "DocTypeIndic").text mustBe "FATCA1"
        (fatcaBodyRoot \ "ReportingGroup" \ "NilReport" \ "DocSpec" \ "DocTypeIndic").text mustBe "FATCA1"

        val result = XMLValidator.validate(parsed, fatcaXsdPath)

        result.isLeft mustBe false
      }

      "must create a new information report with sponsor, reportingFi and account reports" in {
        val fatcaReportId = reportId.copy(regime = FATCA)
        val accountReports = Seq(
          AccountReportForMarshaller(
            fatcAccount,
            orgAccountHolders = Seq(fatcaAccountHolder),
            orgCpsos = Seq(orgSubstantialOwner)
          )
        )
        val payload = createPayLoad(
          reportId = fatcaReportId,
          xmlReportType = NewInformation,
          xmlRegime = XML_FATCA,
          reportFi = Some(reportingFi(fatcaReportId)),
          sponsor = Some(sponsorWithFilerCategory),
          accountReports = accountReports
        )

        val xml = xmlService.createXml(payload, fatcaReportId) match {
          case Right(value) => value
          case Left(error)  => fail(s"XML creation failed: $error")
        }
        val parsed = XML.loadString(xml.toString)

        parsed.prefix mustBe "ftc"
        parsed.attributes.asAttrMap("version") mustBe "2.0"
        parsed.label mustBe "FATCA_OECD"

        parsed.namespace mustBe "urn:oecd:ties:fatca:v2"

        (parsed \ "MessageSpec" \ "SendingCompanyIN").text mustBe "TestfiID"
        (parsed \ "MessageSpec" \ "TransmittingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "ReceivingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "MessageType").text mustBe "FATCA"
        (parsed \ "MessageSpec" \ "MessageRefId").text mustBe messageRefId
        (parsed \ "MessageSpec" \ "ReportingPeriod").text mustBe "2025-12-31"
        (parsed \ "MessageSpec" \ "Timestamp").text.matches("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{6}Z$""") mustBe true

        (parsed \ "FATCA").headOption.isDefined mustBe true
        val fatcaBodyRoot = parsed \ "FATCA"

        (fatcaBodyRoot \ "ReportingFI").headOption.isDefined mustBe true

        (fatcaBodyRoot \ "ReportingGroup").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup" \ "Sponsor").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup" \ "AccountReport").headOption.isDefined mustBe true

        val result = XMLValidator.validate(parsed, fatcaXsdPath)

        result.isLeft mustBe false
      }

      // organization
      "must create a new information report with reportingFiWithFiler and account reports" in {
        val fatcaReportId = reportId.copy(regime = FATCA)
        val accountReports = Seq(
          AccountReportForMarshaller(
            fatcAccount,
            orgAccountHolders = Seq(fatcaAccountHolder),
            orgCpsos = Seq(orgSubstantialOwner),
            individualCpsos = Seq(substantialOwner)
          )
        )
        val payload = createPayLoad(reportId = fatcaReportId,
                                    xmlReportType = NewInformation,
                                    xmlRegime = XML_FATCA,
                                    reportFi = Some(reportingFIWithFiler),
                                    accountReports = accountReports
        )

        val xml = xmlService.createXml(payload, fatcaReportId) match {
          case Right(value) => value
          case Left(error)  => fail(s"XML creation failed: $error")
        }
        val parsed = XML.loadString(xml.toString)

        parsed.prefix mustBe "ftc"
        parsed.attributes.asAttrMap("version") mustBe "2.0"
        parsed.label mustBe "FATCA_OECD"

        parsed.namespace mustBe "urn:oecd:ties:fatca:v2"

        (parsed \ "MessageSpec" \ "SendingCompanyIN").text mustBe "TestfiID"
        (parsed \ "MessageSpec" \ "TransmittingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "ReceivingCountry").text mustBe "GB"
        (parsed \ "MessageSpec" \ "MessageType").text mustBe "FATCA"
        (parsed \ "MessageSpec" \ "MessageRefId").text mustBe messageRefId
        (parsed \ "MessageSpec" \ "ReportingPeriod").text mustBe "2025-12-31"
        (parsed \ "MessageSpec" \ "Timestamp").text.matches("""^\d{4}-\d{2}-\d{2}T\d{2}:\d{2}:\d{2}\.\d{6}Z$""") mustBe true

        (parsed \ "FATCA").headOption.isDefined mustBe true
        val fatcaBodyRoot = parsed \ "FATCA"

        (fatcaBodyRoot \ "ReportingFI").headOption.isDefined mustBe true

        (fatcaBodyRoot \ "ReportingGroup").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup").headOption.isDefined mustBe true
        (fatcaBodyRoot \ "ReportingGroup" \ "AccountReport").headOption.isDefined mustBe true

        val result = XMLValidator.validate(parsed, fatcaXsdPath)

        result.isLeft mustBe false
      }

      "must fail with missing reportFi for a fatca new information report without a reportingFI" in {
        val fatcaReportId = reportId.copy(regime = FATCA)
        val payload = createPayLoad(reportId = fatcaReportId,
                                    xmlReportType = NewInformation,
                                    xmlRegime = XML_FATCA,
                                    reportFi = None,
                                    sponsor = Some(sponsorWithFilerCategory)
        )

        xmlService.createXml(payload, fatcaReportId) mustBe Left(MissingReportingFI())
      }

      "must fail with Account Reports Empty for a fatca new information when there are no account reports" in {
        val fatcaReportId = reportId.copy(regime = FATCA)

        val payload = createPayLoad(reportId = fatcaReportId,
                                    xmlReportType = NewInformation,
                                    xmlRegime = XML_FATCA,
                                    reportFi = Some(reportingFIWithFiler),
                                    accountReports = Seq.empty
        )

        xmlService.createXml(payload, fatcaReportId) mustBe Left(AccountReportsEmpty())
      }
    }
  }
}
