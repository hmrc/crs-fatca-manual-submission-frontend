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
import models.manual.OrgPartyType
import models.manual.filercategory.WhatTypeOfFilerIsSponsor
import models.manual.filercategory.WhatTypeOfFilerIsSponsor.{DirectNonFinancial, ForeignFI}
import models.manual.sponsor.Sponsor
import models.manual.TaxResidentInformation
import models.response.{Address as SelectedAddress, Country}
import models.{AddressNonUk, ReportId, UkAddress, UserAnswers}
import pages.manual.filercategory.WhatTypeOfFilerIsSponsorPage
import pages.manual.sponsor.SponsorPage

class SponsorServiceSpec extends SpecBase {

  private val service = new SponsorService()

  private val fatcaReportId = ReportId(FATCA, 2025, None, "TestfiID")

  private val manualUkAddress = UkAddress("1 Test Street", None, "Leeds", None, "LS1 1AA", "GB")
  private val nonUkAddress    = AddressNonUk("1 Test Street", None, "", None, None, "ZW")

  private val selectedAddress = SelectedAddress(
    uprn = None,
    addressLine1 = "1 Selected Street",
    addressLine2 = None,
    addressLine3 = None,
    addressLine4 = None,
    town = "Leeds",
    postCode = Some("LS1 1AA"),
    country = Country("GB", "United Kingdom")
  )

  private val selectedAddressAsUkAddress = UkAddress(
    addressLine1 = "1 Selected Street",
    addressLine2 = None,
    city = "Leeds",
    county = None,
    postcode = "LS1 1AA",
    country = "GB"
  )

  private val countries = Seq(Country("GB", "United Kingdom"), Country("IE", "Ireland"))

  private def sponsor(
    sponsorName: Option[String] = Some("Sponsor Ltd"),
    ukAddressForSponsor: Option[UkAddress] = Some(manualUkAddress),
    whatIsAddressForSponsor: Option[SelectedAddress] = None,
    addressNonUk: Option[AddressNonUk] = None,
    taxResidentCountries: Option[Seq[Country]] = Some(countries),
    isSponsorBasedInUK: Option[Boolean] = Some(true)
  ): Sponsor =
    Sponsor(
      haveSponsor = Some(true),
      sponsorName = sponsorName,
      whatIsGIINForSponsor = None,
      isSponsorBasedInUK = isSponsorBasedInUK,
      ukAddressForSponsor = ukAddressForSponsor,
      whatIsAddressForSponsor = whatIsAddressForSponsor,
      addressNonUk = addressNonUk,
      taxResidentCountries = taxResidentCountries
    )

  private def answersWith(
    sponsorAnswer: Option[Sponsor],
    filerCategory: Option[WhatTypeOfFilerIsSponsor],
    report: ReportId = fatcaReportId
  ): UserAnswers = {
    val withSponsor = sponsorAnswer.fold(emptyUserAnswers)(
      value => emptyUserAnswers.withPage(SponsorPage(report), value)
    )

    filerCategory.fold(withSponsor)(
      value => withSponsor.withPage(WhatTypeOfFilerIsSponsorPage()(using report), value)
    )
  }

  "SponsorService.getSponsor" - {

    "must return the sponsor with its name, address, residency and filer category for a FATCA report" in {
      val result = service.getSponsor(answersWith(Some(sponsor()), Some(ForeignFI)), fatcaReportId)

      result.value mustBe OrgPartyType.Sponsor(
        name = "Sponsor Ltd",
        address = manualUkAddress,
        residency = Seq(TaxResidentInformation(Country("GB", "United Kingdom")), TaxResidentInformation(Country("IE", "Ireland"))),
        reportId = fatcaReportId,
        filerCategory = ForeignFI
      )
    }

    "must map every tax resident country, preserving their order" in {
      val result = service.getSponsor(answersWith(Some(sponsor()), Some(ForeignFI)), fatcaReportId)

      result.value.residency.map(_.country.code) mustBe Seq("GB", "IE")
    }

    "must return the sponsor with no tax residents when the country list is empty" in {
      val result = service.getSponsor(answersWith(Some(sponsor(taxResidentCountries = Some(Seq.empty))), Some(ForeignFI)), fatcaReportId)

      result.value.residency mustBe empty
    }

    "must carry the filer category through" in {
      val result = service.getSponsor(answersWith(Some(sponsor()), Some(DirectNonFinancial)), fatcaReportId)

      result.value.filerCategory mustBe DirectNonFinancial
    }

    "must map a selected UK address to UkAddress" in {
      val theSponsor = sponsor(ukAddressForSponsor = None, whatIsAddressForSponsor = Some(selectedAddress))

      val result = service.getSponsor(answersWith(Some(theSponsor), Some(ForeignFI)), fatcaReportId)

      result.value.address mustBe selectedAddressAsUkAddress
    }

    "must use the non-UK address when isSponsorBasedInUK is false" in {
      val theSponsor = sponsor(isSponsorBasedInUK = Some(false), addressNonUk = Some(nonUkAddress))

      val result = service.getSponsor(answersWith(Some(theSponsor), Some(ForeignFI)), fatcaReportId)

      result.value.address mustBe nonUkAddress
    }

    "must return None when the sponsor has no name" in {
      service.getSponsor(answersWith(Some(sponsor(sponsorName = None)), Some(ForeignFI)), fatcaReportId) mustBe None
    }

    "must return None when the sponsor has no address" in {
      service.getSponsor(answersWith(Some(sponsor(ukAddressForSponsor = None)), Some(ForeignFI)), fatcaReportId) mustBe None
    }

    "must return None when the sponsor has no tax resident countries" in {
      service.getSponsor(answersWith(Some(sponsor(taxResidentCountries = None)), Some(ForeignFI)), fatcaReportId) mustBe None
    }

    "must return None when the sponsor page is missing" in {
      service.getSponsor(answersWith(None, Some(ForeignFI)), fatcaReportId) mustBe None
    }

    "must return None when the filer category is missing" in {
      service.getSponsor(answersWith(Some(sponsor()), None), fatcaReportId) mustBe None
    }

    "must return None when there are no answers at all" in {
      service.getSponsor(emptyUserAnswers, fatcaReportId) mustBe None
    }

    "must return None for a CRS report, even when the sponsor answers are present" in {
      val answers = answersWith(Some(sponsor()), Some(ForeignFI), report = reportId)

      service.getSponsor(answers, reportId) mustBe None
    }
  }
}
