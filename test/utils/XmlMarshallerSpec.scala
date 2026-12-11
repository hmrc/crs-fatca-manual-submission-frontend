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
import models.NumberType.Iban
import models.SubmissionsConstants.{CRS, FATCA}
import models.manual.AccountType.{CrsAccount, FatcaAccount}
import models.manual.IndividualType.{ControllingPerson, CrsIndividualAccountHolder, SubstantialOwner}
import models.manual.OrgPartyType.{CrsAccountHolder, FatcaAccountHolder, ReportingFI, ReportingFIWithFiler, Sponsor}
import models.manual.account.PaymentType.CRSDividends
import models.manual.account.WhatAccountType.Depository
import models.manual.account.{AccountNumber, AccountPaymentsAmount}
import models.manual.accountHolders.*
import models.manual.accountHolders.EquityInterestType.{BeneficiaryEquivalent, SettlorOfTrust, TrusteeOfTrust}
import models.manual.accountHolders.OrganisationCrs.PassiveWithMultiplePersons
import models.manual.accountHolders.OrganisationFatca.OwnerDocumented
import models.manual.accountHolders.SelfCertification.{NotReported, Yes}
import models.manual.cpso.ControllingPersonType.{OwnershipOfLegalPerson, SeniorManagingOfficial}
import models.manual.filercategory.WhatTypeOfFiler.Registered
import models.manual.filercategory.WhatTypeOfFilerIsSponsor.DirectNonFinancial
import models.manual.*
import models.response.Country
import models.{AccountBalance, AddressNonUk, Currency, DocSpec, DocTypeIndic, ReportId, UkAddress}
import org.scalatest.PrivateMethodTester
import org.scalatest.matchers.should.Matchers.{should, shouldEqual}
import utils.manual.XmlMarshaller

import java.time.LocalDate
import scala.language.postfixOps
import scala.xml.{Elem, NodeSeq, Null, TopScope}

class XmlMarshallerSpec extends SpecBase with PrivateMethodTester {

  def childLabels(element: Elem): Seq[String] =
    element.child.collect {
      case child: Elem => child.label
    }

  val nonUkAddress = AddressNonUk(addressLine1 = "Middle of nowhere",
                                  addressLine2 = None,
                                  addressLine3 = "bad place",
                                  addressLine4 = None,
                                  postcode = Some("Hell22"),
                                  country = "HE"
  )
  val residency: TaxResidentInformation = TaxResidentInformation(Country("GB", "United Kingdom"), taxIdentifierNumber = Some("12345"))
  val ukAddress = UkAddress(addressLine1 = "line1", addressLine2 = None, city = "Bradford", county = None, postcode = "D17", country = "UK")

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

  val fatcaAh = FatcaAccountHolder(
    name = "FATCA Org",
    address = nonUkAddress,
    residency = Seq(residency),
    reportId = reportId.copy(regime = FATCA),
    accountHolderType = OwnerDocumented
  )
  val selfCert = models.manual.cpso.CpsoSelfCertification.NotReported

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

  private def wrapElement(elementName: String, reportId: ReportId)(children: NodeSeq): Elem =
    Elem(
      prefix = reportId.parentPrefix,
      label = elementName,
      attributes = Null,
      scope = TopScope,
      minimizeEmpty = false,
      child = children*
    )

  val substantialOwner = SubstantialOwner(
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
  "XmlMarshaller" - {

    "withPrefixRecursive" in {
      val withPrefixRecursive = PrivateMethod[Elem](Symbol("withPrefixRecursive"))
      val sample =
        <sfa:Address>
          <sfa:CountryCode>$
            {"GB"}
          </sfa:CountryCode>
        </sfa:Address>

      val result = XmlMarshaller invokePrivate withPrefixRecursive(sample, "somePrefix")
      result.prefix mustEqual "somePrefix"
    }

    "taxIdToXml" - {
      "create a TIN with sfa prefix for FATCA" in {
        val taxIdToXml = PrivateMethod[NodeSeq](Symbol("taxIdToXml"))
        val reportId   = ReportId(FATCA, 2020, None, "fi12")
        val result     = XmlMarshaller invokePrivate taxIdToXml(residency, reportId, false)
        println(s"result looks like ${result.toString}")
        result.size mustEqual 2
        result.head.prefix mustEqual "sfa"
        result.last.label mustEqual "TIN"
        (result.last \ "@issuedBy").text mustEqual "GB"
        result.last.text.trim mustEqual "12345"
      }

      "create a In with crs prefix for FATCA" in {
        val taxIdToXml = PrivateMethod[NodeSeq](Symbol("taxIdToXml"))
        val residency  = TaxResidentInformation(Country("USA", "United Kingdom"), taxIdentifierNumber = Some("1111"))
        val reportId   = ReportId(CRS, 2020, None, "fi12")
        val result     = XmlMarshaller invokePrivate taxIdToXml(residency, reportId, false)
        result.size mustEqual 2
        result.head.prefix mustEqual "crs"
        result.last.label mustEqual "IN"
        (result.last \ "@issuedBy").text.trim mustEqual "USA"
        result.last.text.trim mustEqual "1111"
      }

      "taxId shouldnt contain escape characters" in {
        val taxIdToXml = PrivateMethod[NodeSeq](Symbol("taxIdToXml"))
        val testCases = Seq(
          "1111'"  -> "1111&apos;",
          "1111’"  -> "1111&apos;",
          "1111`"  -> "1111&apos;",
          "1111\"" -> "1111&quot;",
          "1111&"  -> "1111&amp;",
          "1111<"  -> "1111&lt;",
          "1111>"  -> "1111&gt;"
        )

        testCases.foreach {
          case (escapeChar, expected) =>
            val residency = TaxResidentInformation(Country("USA", "United Kingdom"), taxIdentifierNumber = Some(escapeChar))
            val reportId  = ReportId(CRS, 2020, None, "fi12")
            val result    = XmlMarshaller invokePrivate taxIdToXml(residency, reportId, false)
            result.last.text.trim mustEqual expected
        }
      }
    }

    "ukAddressToAddressFix" - {
      val ukAddressToAddressFix = PrivateMethod[NodeSeq](Symbol("ukAddressToAddressFix"))
      "must create a valid AddressFix with the correct prefixes for CRS" in {
        val reportId = ReportId(CRS, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate ukAddressToAddressFix(ukAddress, reportId)
        result.head.prefix mustEqual "crs"
        (result \ "AddressFix").head.prefix mustEqual "cfc"
        (result \ "CountryCode").text.trim mustEqual "UK"
        (result \ "CountryCode").head.prefix mustEqual "cfc"
        (result \ "AddressFree").text.trim mustEqual ukAddress.addressFreeFormat
        (result \ "AddressFree").head.prefix mustEqual "cfc"
        (result \ "AddressFix" \ "Street").text.trim mustEqual "line1"
        (result \ "AddressFix" \ "Street").head.prefix mustEqual "cfc"
        (result \ "AddressFix" \ "DistrictName") mustBe empty
        (result \ "AddressFix" \ "PostCode").text.trim mustEqual "D17"
        (result \ "AddressFix" \ "PostCode").head.prefix mustEqual "cfc"
        (result \ "AddressFix" \ "City").text.trim mustEqual "Bradford"
        (result \ "AddressFix" \ "City").head.prefix mustEqual "cfc"
      }

      "must create a valid AddressFix with the correct prefixes for FATCA" in {
        val address  = ukAddress.copy(county = Some("Yorkshire"))
        val reportId = ReportId(FATCA, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate ukAddressToAddressFix(address, reportId)
        result.head.prefix mustEqual "sfa"
        (result \ "CountryCode").text.trim mustEqual "UK"
        (result \ "CountryCode").head.prefix mustEqual "sfa"
        (result \ "AddressFree").text.trim mustEqual address.addressFreeFormat
        (result \ "AddressFix" \ "Street").text.trim mustEqual "line1"
        (result \ "AddressFix" \ "Street").head.prefix mustEqual "sfa"
        (result \ "AddressFix" \ "DistrictName").text.trim mustEqual "Yorkshire"
        (result \ "AddressFix" \ "BuildingIdentifier") mustBe empty
        (result \ "AddressFix" \ "SuiteIdentifier") mustBe empty
        (result \ "AddressFix" \ "FloorIdentifier") mustBe empty
        (result \ "AddressFix" \ "PoB") mustBe empty
        (result \ "AddressFix" \ "PostCode").text.trim mustEqual "D17"
        (result \ "AddressFix" \ "City").text.trim mustEqual "Bradford"
      }

      "must escape special characters" in {
        val testCases = Seq(
          UkAddress(addressLine1 = "line1'", addressLine2 = Some("line2'"), city = "Bradford'", county = Some("county'"), postcode = "D17", country = "UK")
            -> "&apos;",
          UkAddress(addressLine1 = "line1’", addressLine2 = Some("line2’"), city = "Bradford’", county = Some("county’"), postcode = "D17", country = "UK")
            -> "&apos;",
          UkAddress(addressLine1 = "line1`", addressLine2 = Some("line2`"), city = "Bradford`", county = Some("county`"), postcode = "D17", country = "UK")
            -> "&apos;",
          UkAddress(addressLine1 = "line1\"", addressLine2 = Some("line2\""), city = "Bradford\"", county = Some("county\""), postcode = "D17", country = "UK")
            -> "&quot;",
          UkAddress(addressLine1 = "line1&", addressLine2 = Some("line2&"), city = "Bradford&", county = Some("county&"), postcode = "D17", country = "UK")
            -> "&amp;",
          UkAddress(addressLine1 = "line1<", addressLine2 = Some("line2<"), city = "Bradford<", county = Some("county<"), postcode = "D17", country = "UK")
            -> "&lt;",
          UkAddress(addressLine1 = "line1>", addressLine2 = Some("line2>"), city = "Bradford>", county = Some("county>"), postcode = "D17", country = "UK")
            -> "&gt;"
        )
        testCases.foreach {
          case (escapeChar, expected) =>
            val reportId = ReportId(FATCA, 2020, None, "fi12")
            val result   = XmlMarshaller invokePrivate ukAddressToAddressFix(escapeChar, reportId)
            (result \ "AddressFree").text.trim mustEqual s"line1$expected, line2$expected, Bradford$expected, county$expected, D17, UK"
            (result \ "AddressFix" \ "Street").text.trim mustEqual s"line1$expected"
            (result \ "AddressFix" \ "DistrictName").text.trim mustEqual s"county$expected"
            (result \ "AddressFix" \ "PostCode").text.trim mustEqual "D17"
            (result \ "AddressFix" \ "City").text.trim mustEqual s"Bradford$expected"
        }
      }
    }

    "nonUkAddressToAddressFix" - {
      val nonUkAddressToAddressFix = PrivateMethod[NodeSeq](Symbol("nonUkAddressToAddressFix"))
      "must create a valid AddressFix with the correct prefixes for CRS" in {
        val reportId = ReportId(CRS, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate nonUkAddressToAddressFix(nonUkAddress, reportId)
        result.head.prefix mustEqual "crs"
        (result \ "CountryCode").text.trim mustEqual "HE"
        (result \ "CountryCode").head.prefix mustEqual "cfc"
        (result \ "AddressFree").text.trim mustEqual nonUkAddress.addressFreeFormat
        (result \ "AddressFree").head.prefix mustEqual "cfc"
        (result \ "AddressFix" \ "Street").text.trim mustEqual "Middle of nowhere"
        (result \ "AddressFix" \ "Street").head.prefix mustEqual "cfc"
        (result \ "AddressFix" \ "DistrictName") mustBe empty
        (result \ "AddressFix" \ "BuildingIdentifier") mustBe empty
        (result \ "AddressFix" \ "SuiteIdentifier") mustBe empty
        (result \ "AddressFix" \ "FloorIdentifier") mustBe empty
        (result \ "AddressFix" \ "PoB") mustBe empty
        (result \ "AddressFix" \ "PostCode").text.trim mustEqual "Hell22"
        (result \ "AddressFix" \ "PostCode").head.prefix mustEqual "cfc"
        (result \ "AddressFix" \ "City").text.trim mustEqual "bad place"
        (result \ "AddressFix" \ "City").head.prefix mustEqual "cfc"
      }

      "must create a valid AddressFix with the correct prefixes for FATCA" in {
        val address  = nonUkAddress.copy(postcode = None)
        val reportId = ReportId(FATCA, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate nonUkAddressToAddressFix(address, reportId)
        result.head.prefix mustEqual "sfa"
        (result \ "CountryCode").text.trim mustEqual "HE"
        (result \ "AddressFree").text.trim mustEqual address.addressFreeFormat
        (result \ "AddressFix" \ "Street").text.trim mustEqual "Middle of nowhere"
        (result \ "AddressFix" \ "DistrictName") mustBe empty
        (result \ "AddressFix" \ "PostCode") mustBe empty
        (result \ "AddressFix" \ "City").text.trim mustEqual "bad place"
      }

      "must escape special characters" in {
        val testCases = Seq(
          AddressNonUk(
            addressLine1 = "Middle of nowhere'",
            addressLine2 = Some("line2'"),
            addressLine3 = "bad place'",
            addressLine4 = Some("line4'"),
            postcode = Some("Hell22"),
            country = "HE"
          ) -> "&apos;",
          AddressNonUk(
            addressLine1 = "Middle of nowhere’",
            addressLine2 = Some("line2’"),
            addressLine3 = "bad place’",
            addressLine4 = Some("line4’"),
            postcode = Some("Hell22"),
            country = "HE"
          ) -> "&apos;",
          AddressNonUk(
            addressLine1 = "Middle of nowhere`",
            addressLine2 = Some("line2`"),
            addressLine3 = "bad place`",
            addressLine4 = Some("line4`"),
            postcode = Some("Hell22"),
            country = "HE"
          ) -> "&apos;",
          AddressNonUk(
            addressLine1 = "Middle of nowhere\"",
            addressLine2 = Some("line2\""),
            addressLine3 = "bad place\"",
            addressLine4 = Some("line4\""),
            postcode = Some("Hell22"),
            country = "HE"
          ) -> "&quot;",
          AddressNonUk(
            addressLine1 = "Middle of nowhere&",
            addressLine2 = Some("line2&"),
            addressLine3 = "bad place&",
            addressLine4 = Some("line4&"),
            postcode = Some("Hell22"),
            country = "HE"
          ) -> "&amp;",
          AddressNonUk(
            addressLine1 = "Middle of nowhere<",
            addressLine2 = Some("line2<"),
            addressLine3 = "bad place<",
            addressLine4 = Some("line4<"),
            postcode = Some("Hell22"),
            country = "HE"
          ) -> "&lt;",
          AddressNonUk(
            addressLine1 = "Middle of nowhere>",
            addressLine2 = Some("line2>"),
            addressLine3 = "bad place>",
            addressLine4 = Some("line4>"),
            postcode = Some("Hell22"),
            country = "HE"
          ) -> "&gt;"
        )
        testCases.foreach {
          case (escapeChar, expected) =>
            val reportId = ReportId(FATCA, 2020, None, "fi12")
            val result   = XmlMarshaller invokePrivate nonUkAddressToAddressFix(escapeChar, reportId)
            (result \ "AddressFree").text.trim mustEqual
              s"Middle of nowhere$expected, line2$expected, bad place$expected, line4$expected, Hell22, HE"
            (result \ "AddressFix" \ "Street").text.trim mustEqual s"Middle of nowhere$expected"
            (result \ "AddressFix" \ "City").text.trim mustEqual s"bad place$expected"
        }
      }
    }

    "accountHolderToXml" - {
      val accountHolderToXml = PrivateMethod[NodeSeq](Symbol("accountHolderToXml"))
      "must create account holder type with the correct prefix for fatca" in {
        val reportId = ReportId(FATCA, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate accountHolderToXml("someType", reportId)
        result.head.prefix mustEqual "ftc"
        result.head.text.trim mustEqual "someType"
      }
      "must create account holder type with the correct prefix for CRS" in {
        val reportId = ReportId(CRS, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate accountHolderToXml("someType", reportId)
        result.head.prefix mustEqual "crs"
        result.head.text.trim mustEqual "someType"
      }
    }
    "filerCategoryToXml" - {
      "should create filer category" in {
        val filerCategoryToXml = PrivateMethod[NodeSeq](Symbol("filerCategoryToXml"))
        val result             = XmlMarshaller invokePrivate filerCategoryToXml("filer")
        result.head.prefix mustEqual "ftc"
        result.head.text.trim mustEqual "filer"
      }

    }
    "crsAccountHolderToXml" - {
      val crsAccountHolderToXml = PrivateMethod[NodeSeq](Symbol("crsAccountHolderToXml"))
      "must create account holder type when Equity type is provided" in {
        val result = XmlMarshaller invokePrivate crsAccountHolderToXml(Yes, Seq(SettlorOfTrust))
        result.head.prefix mustEqual "crs"
        result.size mustEqual 2
        result.head.text.trim mustEqual SettlorOfTrust.xmlValue
        result.last.text.trim mustEqual Yes.toString
      }
      "must create one equity interest type per provided type" in {
        val result = XmlMarshaller invokePrivate crsAccountHolderToXml(Yes, Seq(SettlorOfTrust, TrusteeOfTrust))
        result.size mustEqual 3
        result.map(_.text.trim) mustEqual Seq(SettlorOfTrust.xmlValue, TrusteeOfTrust.xmlValue, Yes.toString)
      }
      "must create account holder type when Equity type is NOT provided" in {
        val result = XmlMarshaller invokePrivate crsAccountHolderToXml(NotReported, Seq.empty)
        result.head.prefix mustEqual "crs"
        result.size mustEqual 1
        result.head.text.trim mustEqual NotReported.toString
      }
    }

    "createNameType" - {
      val createNameType = PrivateMethod[NodeSeq](Symbol("createNameType"))
      "must create individual name with appropriate prefix for fatca" in {
        val reportId = ReportId(CRS, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate createNameType("firstName", "lastName", reportId)
        result.head.prefix mustEqual "crs"
        (result \ "FirstName").head.text.trim mustEqual "firstName"
        (result \ "LastName").head.text.trim mustEqual "lastName"
      }
      "must create individual name with appropriate prefix for crs" in {
        val reportId = ReportId(FATCA, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate createNameType("firstName", "lastName", reportId)
        result.head.prefix mustEqual "sfa"
        (result \ "FirstName").head.text.trim mustEqual "firstName"
        (result \ "LastName").head.text.trim mustEqual "lastName"
      }

      "must escape special characters" in {
        val reportId = ReportId(FATCA, 2020, None, "fi12")
        val testCases = Seq(
          "'"  -> "&apos;",
          "’"  -> "&apos;",
          "`"  -> "&apos;",
          "\"" -> "&quot;",
          "&"  -> "&amp;",
          "<"  -> "&lt;",
          ">"  -> "&gt;"
        )
        testCases.foreach {
          case (escapeChar, expected) =>
            val result = XmlMarshaller invokePrivate createNameType(s"firstName$escapeChar", s"lastName$escapeChar", reportId)
            (result \ "FirstName").head.text.trim mustEqual s"firstName$expected"
            (result \ "LastName").head.text.trim mustEqual s"lastName$expected"
        }
      }
    }

    "createBirthInfo" - {
      val createBirthInfo = PrivateMethod[NodeSeq](Symbol("createBirthInfo"))
      "must create an empty NodeSeq if none have been provided" in {
        val reportId = ReportId(CRS, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate createBirthInfo(reportId, None, None, None, None)
        result.size mustEqual 0
      }
      "must BirthInfo with only birthDate" in {
        val reportId = ReportId(FATCA, 2020, None, "fi12")
        val date     = LocalDate.now()
        val result   = XmlMarshaller invokePrivate createBirthInfo(reportId, Some(date), None, None, None)
        result.size mustEqual 1
        result.head.prefix mustEqual "sfa"
        (result \ "BirthDate").text.trim mustEqual date.toString
        (result \ "CitySubEntity") mustBe empty
        (result \ "City") mustBe empty
        (result \ "CountryInfo") mustBe empty
      }
      "must BirthInfo with only country" in {
        val reportId = ReportId(CRS, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate createBirthInfo(reportId, None, Some(CountryBirthInfo("uk")), None, None)
        result.size mustEqual 1
        result.head.prefix mustEqual "crs"
        (result \ "CountryInfo" \ "CountryCode").text.trim mustEqual "uk"
        (result \ "CitySubEntity") mustBe empty
        (result \ "City") mustBe empty
        (result \ "BirthDate") mustBe empty
      }
      "must BirthInfo with only city" in {
        val reportId = ReportId(CRS, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate createBirthInfo(reportId, None, None, Some(CityBirthInfo("Newcastle")), None)
        result.size mustEqual 1
        result.head.prefix mustEqual "crs"
        (result \ "City").text.trim mustEqual "Newcastle"
        (result \ "CitySubEntity") mustBe empty
        (result \ "BirthDate") mustBe empty
        (result \ "CountryInfo") mustBe empty
      }
      "must BirthInfo with only region" in {
        val reportId = ReportId(FATCA, 2020, None, "fi12")
        val result   = XmlMarshaller invokePrivate createBirthInfo(reportId, None, None, None, Some(RegionBirthInfo("north east")))
        result.size mustEqual 1
        result.head.prefix mustEqual "sfa"
        (result \ "CitySubentity").text.trim mustEqual "north east"
        (result \ "BirthDate") mustBe empty
        (result \ "City") mustBe empty
        (result \ "CountryInfo") mustBe empty
      }

      "must escape special characters" in {
        val reportId = ReportId(FATCA, 2020, None, "fi12")
        val testCases = Seq(
          "'"  -> "&apos;",
          "’"  -> "&apos;",
          "`"  -> "&apos;",
          "\"" -> "&quot;",
          "&"  -> "&amp;",
          "<"  -> "&lt;",
          ">"  -> "&gt;"
        )
        testCases.foreach {
          case (escapeChar, expected) =>
            val result = XmlMarshaller invokePrivate createBirthInfo(reportId, None, None, None, Some(RegionBirthInfo(s"north east$escapeChar")))
            (result \ "CitySubentity").text.trim mustEqual s"north east$expected"
        }
      }
    }

    "createCPInfo" - {
      val createCPInfo = PrivateMethod[NodeSeq](Symbol("createCPInfo"))
      "must create controlling person type and self cert when called" in {
        val yes    = models.manual.cpso.CpsoSelfCertification.Yes
        val result = XmlMarshaller invokePrivate createCPInfo(yes, Seq(SeniorManagingOfficial))
        result.head.prefix mustEqual "crs"
        result.size mustEqual 2
        result.last.text.trim mustEqual yes.toString
        result.head.text.trim mustEqual SeniorManagingOfficial.xmlValue
      }
    }

    "toOrganisationPartyType" - {

      "must marshal a CrsAccountHolder with EquityInterestType" in {
        val crsAh = CrsAccountHolder(
          name = "CRS Org Ltd",
          address = ukAddress,
          residency = Seq(residency),
          reportId = reportId,
          accountHolderType = PassiveWithMultiplePersons,
          interestTypes = Seq(BeneficiaryEquivalent),
          selfCert = Yes
        )

        val result = XmlMarshaller.toOrganisationPartyType(crsAh)

        result.prefix mustEqual "crs"
        result.label mustEqual "AccountHolder"
        (result \ "Organisation" \ "ResCountryCode").text.trim mustEqual "GB"
        (result \ "Organisation" \ "IN").text.trim mustEqual "12345"
        (result \ "Organisation" \ "Name").text.trim mustEqual "CRS Org Ltd"
        (result \ "Organisation" \ "Name").head.prefix mustEqual "crs"
        (result \ "Organisation" \ "Address").head.prefix mustEqual "crs"
        (result \ "AcctHolderType").text.trim mustEqual PassiveWithMultiplePersons.toString
        (result \ "AcctHolderType").head.prefix mustEqual "crs"
        (result \ "SelfCert").text.trim mustEqual Yes.toString
        (result \ "SelfCert").head.prefix mustEqual "crs"
        (result \ "EquityInterestType").text.trim mustEqual BeneficiaryEquivalent.xmlValue
        (result \ "EquityInterestType").head.prefix mustEqual "crs"
      }

      "must marshal a CrsAccountHolder without EquityInterestType" in {
        val crsAh = CrsAccountHolder(
          name = "CRS Org No Interest Ltd",
          address = nonUkAddress,
          residency = Seq(residency),
          reportId = reportId,
          accountHolderType = PassiveWithMultiplePersons,
          interestTypes = Seq.empty,
          selfCert = Yes
        )

        val result = XmlMarshaller.toOrganisationPartyType(crsAh)

        result.prefix mustEqual "crs"
        result.label mustEqual "AccountHolder"
        (result \ "Organisation" \ "Name").text.trim mustEqual "CRS Org No Interest Ltd"
        (result \ "AcctHolderType").text.trim mustEqual PassiveWithMultiplePersons.toString
        (result \ "SelfCert").text.trim mustEqual Yes.toString
        (result \ "EquityInterestType") mustBe empty
      }

      "must marshal a FatcaAccountHolder" in {

        val result = XmlMarshaller.toOrganisationPartyType(fatcaAh)
        println(result)
        result.prefix mustEqual "ftc"
        result.label mustEqual "AccountHolder"
        (result \ "Organisation" \ "ResCountryCode").text.trim mustEqual "GB"
        (result \ "Organisation" \ "TIN").text.trim mustEqual "12345"
        (result \ "Organisation" \ "Name").text.trim mustEqual "FATCA Org"
        (result \ "Organisation" \ "Name").head.prefix mustEqual "sfa"
        (result \ "Organisation" \ "Address").head.prefix mustEqual "sfa"
        (result \ "AcctHolderType").text.trim mustEqual OwnerDocumented.toString
        (result \ "AcctHolderType").head.prefix mustEqual "ftc"
        (result \ "SelfCert") mustBe empty
        (result \ "FilerCategory") mustBe empty
      }

      "create a Sponsor" in {
        val sponsor = Sponsor(
          name = "FATCA Org",
          address = nonUkAddress,
          residency = Seq(residency),
          reportId = reportId.copy(regime = FATCA),
          filerCategory = DirectNonFinancial
        )

        val result = XmlMarshaller.toOrganisationPartyType(sponsor)
        println(result)
        result.prefix mustEqual "ftc"
        result.label mustEqual "Sponsor"
        (result \ "AcctHolderType") mustBe empty
        result.head.prefix mustEqual "ftc"
        (result \ "Address" \ "AddressFix").head.prefix mustEqual "sfa"
        (result \ "SelfCert") mustBe empty
        (result \ "FilerCategory").text.trim mustEqual DirectNonFinancial.xmlValue
        (result \ "FilerCategory").head.prefix mustEqual "ftc"
      }

      "create a ReportingFiWithFiler" in {
        val sponsor = ReportingFIWithFiler(
          name = "FATCA Org",
          address = nonUkAddress,
          residency = Seq(residency),
          reportId = reportId.copy(regime = FATCA),
          filerCategory = Registered
        )

        val result = XmlMarshaller.toOrganisationPartyType(sponsor)
        println(result)
        result.prefix mustEqual "ftc"
        result.label mustEqual "ReportingFI"
        (result \ "AcctHolderType") mustBe empty
        result.head.prefix mustEqual "ftc"
        (result \ "Address" \ "AddressFix").head.prefix mustEqual "sfa"
        (result \ "SelfCert") mustBe empty
        (result \ "FilerCategory").text.trim mustEqual Registered.xmlValue
        (result \ "FilerCategory").head.prefix mustEqual "ftc"
      }

      "must escape special character" in {

        val testCases = Seq(
          "'"  -> "&apos;",
          "’"  -> "&apos;",
          "`"  -> "&apos;",
          "\"" -> "&quot;",
          "&"  -> "&amp;",
          "<"  -> "&lt;",
          ">"  -> "&gt;"
        )
        testCases.foreach {
          case (escapeChar, expected) =>
            val crsAh = CrsAccountHolder(
              name = s"CRS Org Ltd$escapeChar",
              address = ukAddress,
              residency = Seq(residency),
              reportId = reportId,
              accountHolderType = PassiveWithMultiplePersons,
              interestTypes = Seq(BeneficiaryEquivalent),
              selfCert = Yes
            )

            val result = XmlMarshaller.toOrganisationPartyType(crsAh)

            (result \ "Organisation" \ "Name").text.trim mustEqual s"CRS Org Ltd$expected"
        }
      }
    }
    "toIndividualType" - {
      "CrsIndividualAccountHolder" in {

        val result = XmlMarshaller.toIndividualType(crsIndividualAccountHolder)
        println(result)
        result.prefix mustEqual "crs"
        result.label mustEqual "AccountHolder"
        (result \ "AcctHolderType") mustBe empty
        (result \ "SelfCert").text.trim mustBe NotReported.toString
        (result \ "EquityInterestType").text.trim mustBe SettlorOfTrust.xmlValue
        (result \ "Individual" \ "Name" \ "FirstName").text.trim mustBe "James"
        (result \ "Individual" \ "Name" \ "LastName").text.trim mustBe "Bond"
        (result \ "Individual" \ "BirthInfo" \ "BirthDate").text.trim mustBe LocalDate.of(1999, 12, 12).toString
        (result \ "Individual" \ "BirthInfo" \ "City").text.trim mustBe "London"
        (result \ "Individual" \ "BirthInfo" \ "CitySubentity").text.trim mustBe "Greater London"
        (result \ "Individual" \ "BirthInfo" \ "CountryInfo" \ "CountryCode").text.trim mustBe "GB"
      }

      "controllingPerson" in {
        val result = XmlMarshaller.toIndividualType(controllingPerson)

        result.prefix mustEqual "crs"
        result.label mustEqual "ControllingPerson"
        (result \ "SelfCert").text.trim mustBe selfCert.toString
        (result \ "CtrlgPersonType").text.trim mustBe OwnershipOfLegalPerson.xmlValue
        (result \ "Individual" \ "Name" \ "FirstName").text.trim mustBe "James"
        (result \ "Individual" \ "Name" \ "LastName").text.trim mustBe "Bond"
        (result \ "Individual" \ "BirthInfo" \ "BirthDate").text.trim mustBe LocalDate.of(1999, 12, 12).toString
        (result \ "Individual" \ "BirthInfo" \ "City").text.trim mustBe "London"
        (result \ "Individual" \ "BirthInfo" \ "CitySubentity").text.trim mustBe "Greater London"
        (result \ "Individual" \ "BirthInfo" \ "CountryInfo" \ "CountryCode").text.trim mustBe "GB"
      }

      "SubstantialOwner" in {
        val result = XmlMarshaller.toIndividualType(substantialOwner)
        result.prefix mustEqual "ftc"
        result.label mustEqual "SubstantialOwner"
        (result \ "SelfCert") mustBe empty
        (result \ "CtrlgPersonType") mustBe empty
        (result \ "EquityInterestType") mustBe empty
        (result \ "Individual" \ "Name" \ "FirstName").text.trim mustBe "James"
        (result \ "Individual" \ "Name" \ "FirstName").head.prefix mustBe "sfa"
        (result \ "Individual" \ "Name" \ "LastName").head.prefix mustBe "sfa"
        (result \ "Individual" \ "Name" \ "LastName").text.trim mustBe "Bond"
        (result \ "Individual" \ "BirthInfo" \ "BirthDate").text.trim mustBe LocalDate.of(1999, 12, 12).toString
        (result \ "Individual" \ "BirthInfo" \ "City").text.trim mustBe "London"
        (result \ "Individual" \ "BirthInfo" \ "CitySubentity").text.trim mustBe "Greater London"
        (result \ "Individual" \ "BirthInfo" \ "CountryInfo" \ "CountryCode").text.trim mustBe "GB"
      }

    }

    "toAccountReport" - {
      val payments = List(Payment(CRSDividends, AccountPaymentsAmount(Currency.GBP, "400")), Payment(CRSDividends, AccountPaymentsAmount(Currency.GBP, "200")))
      val accountBalance = AccountBalance(Currency.GBP, "200")
      val repId          = reportId.copy(regime = FATCA)
      "wrap fatca account with accountHolder and substancial owner into a reportingGroup" in {
        val fatcaAccountHolder = XmlMarshaller.toOrganisationPartyType(fatcaAh)
        val so                 = XmlMarshaller.toIndividualType(substantialOwner)
        val fatcAccount = FatcaAccount(
          numberType = Some(Iban),
          accountIdentifier = AccountNumber(id = "account1"),
          balance = accountBalance,
          isClosed = true,
          payments = payments
        )
        val result = wrapElement("ReportingGroup", repId)(XmlMarshaller.toAccountReport(fatcAccount, repId)(fatcaAccountHolder ++ so))
        result.prefix mustEqual "ftc"
        result.label mustEqual "ReportingGroup"
        (result \ "AccountReport" \ "Payment").size mustEqual 2
        (result \ "AccountReport" \ "AccountClosed").head.text.trim mustEqual "true"
        (result \ "AccountReport" \ "AccountNumber").head.text.trim mustEqual "account1"
        (result \ "AccountReport" \ "AccountNumber").head \@ "AcctNumberType" mustEqual Iban.xmlValue
        (result \ "AccountReport" \ "Payment" \ "Type").head.text.trim mustEqual CRSDividends.toString
        (result \ "AccountReport" \ "Payment" \ "PaymentAmnt").map(_ \@ "currCode") must contain only Currency.GBP.code
        (result \ "AccountReport" \ "Payment" \ "PaymentAmnt").map(_.text.trim.toInt).sum mustEqual 600
        (result \ "AccountReport" \ "AccountBalance").head.text.trim mustEqual "200"
        (result \ "AccountReport" \ "AccountBalance").head \@ "currCode" mustEqual Currency.GBP.code
        (result \ "AccountReport" \ "SubstantialOwner").size mustEqual 1
        (result \ "AccountReport" \ "SubstantialOwner").head.prefix mustEqual "ftc"
        (result \ "AccountReport" \ "AccountHolder").head.prefix mustEqual "ftc"
        (result \ "AccountReport" \ "AccountHolder").size mustEqual 1
      }

      "wrap crs account with accountHolder and controlling person into a reportingGroup" in {
        val crsAccountHolder = XmlMarshaller.toIndividualType(crsIndividualAccountHolder)
        val cp               = XmlMarshaller.toIndividualType(controllingPerson)
        val crsAccount = CrsAccount(
          numberType = Some(Iban),
          accountIdentifier = AccountNumber(id = "account1"),
          accountBalance = accountBalance,
          isClosed = true, // if accountClosed then account balance must be 0
          isUndocumented = true,
          isDormant = false,
          wasOpenInRP = models.manual.account.WasAccountOpen.Yes,
          howManyJointHolders = Some(2),
          accountType = Depository,
          payments = payments :+ Payment(CRSDividends, AccountPaymentsAmount(Currency.GBP, "100"))
        )
        val result =
          wrapElement("ReportingGroup", repId.copy(regime = CRS))(XmlMarshaller.toAccountReport(crsAccount, repId.copy(regime = CRS))(crsAccountHolder ++ cp))
        println(result.toString)
        result.prefix mustEqual "crs"
        result.label mustEqual "ReportingGroup"
        (result \ "AccountReport" \ "Payment").size mustEqual 3
        (result \ "AccountReport" \ "AccountNumber").head \@ "ClosedAccount" mustEqual "true"
        (result \ "AccountReport" \ "AccountType").head.text.trim mustEqual Depository.toString
        (result \ "AccountReport" \ "DDProcedure").head.text.trim mustEqual models.manual.account.WasAccountOpen.Yes.xmlValue
        (result \ "AccountReport" \ "AccountNumber").head \@ "UndocumentedAccount" mustEqual "true"
        (result \ "AccountReport" \ "AccountNumber").head \@ "DormantAccount" mustEqual "false"
        (result \ "AccountReport" \ "AccountNumber").head.text.trim mustEqual "account1"
        (result \ "AccountReport" \ "AccountNumber").head \@ "AcctNumberType" mustEqual Iban.xmlValue
        (result \ "AccountReport" \ "Payment" \ "Type").head.text.trim mustEqual CRSDividends.toString
        (result \ "AccountReport" \ "Payment" \ "PaymentAmnt").map(_ \@ "currCode") must contain only Currency.GBP.code
        (result \ "AccountReport" \ "Payment" \ "PaymentAmnt").map(_.text.trim.toInt).sum mustEqual 700
        (result \ "AccountReport" \ "AccountBalance").head.text.trim mustEqual "0.00"
        (result \ "AccountReport" \ "AccountBalance").head \@ "currCode" mustEqual Currency.GBP.code
        (result \ "AccountReport" \ "ControllingPerson").size mustEqual 1
        (result \ "AccountReport" \ "ControllingPerson").head.prefix mustEqual "crs"
        (result \ "AccountReport" \ "AccountHolder").head.prefix mustEqual "crs"
        (result \ "AccountReport" \ "AccountHolder" \ "Individual").size mustEqual 1
        (result \ "AccountReport" \ "AccountHolder").size mustEqual 1
      }

      "must escape special character - fatca account number" in {
        val testCases = Seq(
          "'"  -> "&apos;",
          "’"  -> "&apos;",
          "`"  -> "&apos;",
          "\"" -> "&quot;",
          "&"  -> "&amp;",
          "<"  -> "&lt;",
          ">"  -> "&gt;"
        )
        testCases.foreach {
          case (escapeChar, expected) =>
            val fatcaAccountHolder = XmlMarshaller.toOrganisationPartyType(fatcaAh)
            val so                 = XmlMarshaller.toIndividualType(substantialOwner)
            val fatcAccount = FatcaAccount(
              numberType = Some(Iban),
              accountIdentifier = AccountNumber(id = s"account1$escapeChar"),
              balance = accountBalance,
              isClosed = true,
              payments = payments
            )
            val result = wrapElement("ReportingGroup", repId)(XmlMarshaller.toAccountReport(fatcAccount, repId)(fatcaAccountHolder ++ so))
            (result \ "AccountReport" \ "AccountNumber").head.text.trim mustEqual s"account1$expected"
        }
      }

      "must escape special character - crs account number" in {
        val testCases = Seq(
          "'"  -> "&apos;",
          "’"  -> "&apos;",
          "`"  -> "&apos;",
          "\"" -> "&quot;",
          "&"  -> "&amp;",
          "<"  -> "&lt;",
          ">"  -> "&gt;"
        )
        testCases.foreach {
          case (escapeChar, expected) =>
            val crsAccountHolder = XmlMarshaller.toIndividualType(crsIndividualAccountHolder)
            val cp               = XmlMarshaller.toIndividualType(controllingPerson)
            val crsAccount = CrsAccount(
              numberType = Some(Iban),
              accountIdentifier = AccountNumber(id = s"account1$escapeChar"),
              accountBalance = accountBalance,
              isClosed = true, // if accountClosed then account balance must be 0
              isUndocumented = true,
              isDormant = false,
              wasOpenInRP = models.manual.account.WasAccountOpen.Yes,
              howManyJointHolders = Some(2),
              accountType = Depository,
              payments = payments :+ Payment(CRSDividends, AccountPaymentsAmount(Currency.GBP, "100"))
            )
            val result = wrapElement("ReportingGroup", repId.copy(regime = CRS))(
              XmlMarshaller.toAccountReport(crsAccount, repId.copy(regime = CRS))(crsAccountHolder ++ cp)
            )
            (result \ "AccountReport" \ "AccountNumber").head.text.trim mustEqual s"account1$expected"
        }

      }
    }

  }

  "schema element order" - {

    val crsAccountHolder = CrsAccountHolder(
      name = "CRS Org Ltd",
      address = ukAddress,
      residency = Seq(residency),
      reportId = reportId,
      accountHolderType = PassiveWithMultiplePersons,
      interestTypes = Seq(BeneficiaryEquivalent, SettlorOfTrust),
      selfCert = Yes
    )

    "must creaate a CRS AccountHolder as EquityInterestType*, SelfCert, Organisation, AcctHolderType" in {
      val result = XmlMarshaller.toOrganisationPartyType(crsAccountHolder)
      println(result)
      childLabels(result) mustEqual
        Seq("EquityInterestType", "EquityInterestType", "SelfCert", "Organisation", "AcctHolderType")
    }

    "must create a FATCA Account as Organisation, AcctHolderType" in {
      val result = XmlMarshaller.toOrganisationPartyType(fatcaAh)
      println(result)
      childLabels(result) mustEqual Seq("Organisation", "AcctHolderType")
    }

    "must create a FATCA Substantial owner as Organisation" in {
      val result = XmlMarshaller.toOrganisationPartyType(orgSubstantialOwner)
      println(result)
      childLabels(result) mustEqual Seq("Organisation")
    } // orgSubstantialOwner

    "must create a CRS ReportingFI as ResCountryCode, Name, Address without the Organization wrapper" in {
      val reportingFi = ReportingFI(
        name = "First FI",
        address = nonUkAddress,
        residency = Seq(residency),
        reportId = reportId
      )

      val result = XmlMarshaller.toOrganisationPartyType(reportingFi)
      println(result)
      childLabels(result) mustEqual Seq("ResCountryCode", "IN", "Name", "Address")
      (result \ "Organisation") mustBe empty
    }

    "must create a FATCA ReportingFI with filer as ResCountryCode, TIN, Name, Address, FilerCategory" in {
      val reportingFi = ReportingFIWithFiler(
        name = "FATCA Org",
        address = nonUkAddress,
        residency = Seq(residency),
        reportId = reportId.copy(regime = FATCA),
        filerCategory = Registered
      )

      val result = XmlMarshaller.toOrganisationPartyType(reportingFi)
      println(result)
      childLabels(result) mustEqual Seq("ResCountryCode", "TIN", "Name", "Address", "FilerCategory")
    }

    "must creat a Sponsor as ResCountryCode, TIN, Name, Address, FilerCategory" in {
      val sponsor = Sponsor(
        name = "Sponsor Ltd",
        address = nonUkAddress,
        residency = Seq(residency),
        reportId = reportId.copy(regime = FATCA),
        filerCategory = DirectNonFinancial
      )
      val result = XmlMarshaller.toOrganisationPartyType(sponsor)
      println(result)
      childLabels(result) mustEqual
        Seq("ResCountryCode", "TIN", "Name", "Address", "FilerCategory")
    }

    "must create a CRS individual AccountHolder as EquityInterestType*, SelfCert, Individual" in {
      val result = XmlMarshaller.toIndividualType(crsIndividualAccountHolder)
      println(result)
      childLabels(result) mustEqual
        Seq("EquityInterestType", "SelfCert", "Individual")
    }

    "must create a SubstantialOwner as Individual" in {
      val result = XmlMarshaller.toIndividualType(substantialOwner)
      println(result)
      childLabels(result) mustEqual Seq("Individual")
    }

    "SubstantialOwner Individual sub elements must be ResCountryCode, TIN, Name, Address, BirthInfo" in {
      val result = XmlMarshaller.toIndividualType(substantialOwner)

      childLabels(result) mustEqual Seq("Individual")
      childLabels((result \ "Individual").head.asInstanceOf[Elem]) mustEqual
        Seq("ResCountryCode", "TIN", "Name", "Address", "BirthInfo")
    }

    "must create a ControllingPerson as Individual, CtrlgPersonType*, SelfCert" in {
      val result = XmlMarshaller.toIndividualType(controllingPerson)
      println(result)
      childLabels(result) mustEqual
        Seq("Individual", "CtrlgPersonType", "SelfCert")
    }

    "must create a CRS AccountReport as AccountNumber, AccountHolder, ControllingPerson, AccountBalance, Payment*, DDProcedure, AccountType, JointAccount" in {
      val payments = List(Payment(CRSDividends, AccountPaymentsAmount(Currency.GBP, "400")))
      val crsAccount = CrsAccount(
        numberType = Some(Iban),
        accountIdentifier = AccountNumber("account1"),
        isUndocumented = false,
        isDormant = false,
        isClosed = false,
        wasOpenInRP = models.manual.account.WasAccountOpen.Yes,
        accountBalance = AccountBalance(Currency.GBP, "200"),
        howManyJointHolders = Some(2),
        accountType = Depository,
        payments = payments
      )

      val result = wrapElement("ReportingGroup", reportId)(
        XmlMarshaller.toAccountReport(crsAccount, reportId)(
          XmlMarshaller.toIndividualType(crsIndividualAccountHolder) ++ XmlMarshaller.toIndividualType(controllingPerson)
        )
      )

      val accountReport = (result \ "AccountReport").head.asInstanceOf[Elem]
      println(accountReport)
      childLabels(accountReport) mustEqual
        Seq("AccountNumber", "AccountHolder", "ControllingPerson", "AccountBalance", "Payment", "DDProcedure", "AccountType", "JointAccount")
    }

    "must emit a FATCA AccountReport as AccountNumber, AccountClosed, AccountHolder, SubstantialOwner, AccountBalance, Payment*" in {
      val payments = List(Payment(CRSDividends, AccountPaymentsAmount(Currency.GBP, "400")))
      val fatcaAccount = FatcaAccount(
        numberType = Some(Iban),
        accountIdentifier = AccountNumber("account1"),
        balance = AccountBalance(Currency.GBP, "200"),
        isClosed = true,
        payments = payments
      )
      val fatcaReportId = reportId.copy(regime = FATCA)
      val result = wrapElement("ReportingGroup", fatcaReportId)(
        XmlMarshaller.toAccountReport(fatcaAccount, fatcaReportId)(
          XmlMarshaller.toOrganisationPartyType(fatcaAh) ++ XmlMarshaller.toIndividualType(substantialOwner)
        )
      )

      val accountReport = (result \ "AccountReport").head.asInstanceOf[Elem]
      println(accountReport)
      childLabels(accountReport) mustEqual
        Seq("AccountNumber", "AccountClosed", "AccountHolder", "SubstantialOwner", "AccountBalance", "Payment")
    }
  }

  "DocSpec" - {
    val docRefId = "GB-2025-FI-0001"

    "must marshal a CRS DocSpec with stf children" in {
      val result = XmlMarshaller.docSpecToXml(DocSpec(DocTypeIndic.CRS_NEW_INFORMATION, docRefId), reportId)

      result.prefix mustEqual "crs"
      result.label mustEqual "DocSpec"
      childLabels(result) mustEqual Seq("DocTypeIndic", "DocRefId")
      result.child.collect {
        case child: Elem => child.prefix
      }.toSeq mustEqual Seq("stf", "stf")
      (result \ "DocTypeIndic").text mustEqual "OECD1"
      (result \ "DocRefId").text mustEqual "GB-2025-FI-0001"
    }

    "must marshal a FATCA DocSpec with ftc children" in {
      val result = XmlMarshaller.docSpecToXml(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, docRefId), reportId.copy(regime = FATCA))

      result.prefix mustEqual "ftc"
      childLabels(result) mustEqual Seq("DocTypeIndic", "DocRefId")

      (result \ "DocTypeIndic").text mustEqual "FATCA1"
      (result \ "DocRefId").text mustEqual "GB-2025-FI-0001"
    }

    "must place the DocSpec last in a CRS ReportingFI" in {
      val reportingFi = ReportingFI(name = "First FI", address = nonUkAddress, residency = Seq(residency), reportId = reportId)

      val result = XmlMarshaller.toOrganisationPartyType(reportingFi, Some(DocSpec(DocTypeIndic.CRS_NEW_INFORMATION, docRefId)))

      childLabels(result) mustEqual Seq("ResCountryCode", "IN", "Name", "Address", "DocSpec")
      (result \ "DocSpec" \ "DocRefId").text mustEqual "GB-2025-FI-0001"
    }

    "must place the DocSpec last in a FATCA ReportingFI, after the filer category" in {
      val reportingFi = ReportingFIWithFiler(
        name = "FATCA Org",
        address = nonUkAddress,
        residency = Seq(residency),
        reportId = reportId.copy(regime = FATCA),
        filerCategory = Registered
      )

      val result = XmlMarshaller.toOrganisationPartyType(reportingFi, Some(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, docRefId)))

      childLabels(result) mustEqual Seq("ResCountryCode", "TIN", "Name", "Address", "FilerCategory", "DocSpec")
    }

    "must place the DocSpec last in a FATCA Sponsor, after the filer category" in {
      val sponsor = Sponsor(
        name = "FATCA Org",
        address = nonUkAddress,
        residency = Seq(residency),
        reportId = reportId.copy(regime = FATCA),
        filerCategory = DirectNonFinancial
      )

      val result = XmlMarshaller.toOrganisationPartyType(sponsor, Some(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, docRefId)))

      childLabels(result) mustEqual Seq("ResCountryCode", "TIN", "Name", "Address", "FilerCategory", "DocSpec")
    }

    "must place the DocSpec first in a CRS AccountReport" in {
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
        payments = List.empty
      )

      val result = wrapElement("ReportingGroup", reportId)(
        XmlMarshaller.toAccountReport(crsAccount, reportId, Some(DocSpec(DocTypeIndic.CRS_NEW_INFORMATION, docRefId)))(
          XmlMarshaller.toIndividualType(crsIndividualAccountHolder)
        )
      )

      println(result)
      val accountReport = (result \ "AccountReport").head.asInstanceOf[Elem]

      childLabels(accountReport) mustEqual Seq("DocSpec", "AccountNumber", "AccountHolder", "AccountBalance", "DDProcedure", "AccountType")
      (accountReport \ "DocSpec" \ "DocRefId").text mustEqual "GB-2025-FI-0001"
    }

    "must place the DocSpec first in a FATCA AccountReport" in {
      val fatcaAccount = FatcaAccount(
        numberType = Some(Iban),
        accountIdentifier = AccountNumber("account1"),
        balance = AccountBalance(Currency.GBP, "200"),
        isClosed = false,
        payments = List.empty
      )

      val result = wrapElement("ReportingGroup", reportId)(
        XmlMarshaller.toAccountReport(fatcaAccount, reportId.copy(regime = FATCA), Some(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, docRefId)))(
          XmlMarshaller.toOrganisationPartyType(fatcaAh)
        )
      )

      val accountReport = (result \ "AccountReport").head.asInstanceOf[Elem]

      childLabels(accountReport) mustEqual Seq("DocSpec", "AccountNumber", "AccountClosed", "AccountHolder", "AccountBalance")
    }
  }

  "fatca Nil report" - {
    val docRefId = "GB-2025-FI-0001"

    "must marshal a Fatca NilReport" in {
      val fatcaReportId = reportId.copy(regime = FATCA)
      val result = wrapElement("ReportingGroup", fatcaReportId)(
        XmlMarshaller.buildFatcaNilReportXml(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, docRefId), fatcaReportId)
      )

      result.prefix mustEqual "ftc"
      result.label mustEqual "ReportingGroup"
      println(result)
      childLabels(result) mustEqual Seq("NilReport")
      result.child.collect {
        case child: Elem => child.prefix
      }.toSeq mustEqual Seq("ftc")

      (result \ "NilReport" \ "DocSpec" \ "DocTypeIndic").text mustEqual "FATCA1"
      (result \ "NilReport" \ "DocSpec" \ "DocRefId").text mustEqual "GB-2025-FI-0001"
      (result \ "NilReport" \ "NoAccountToReport").text mustEqual "yes"
    }
  }
}
