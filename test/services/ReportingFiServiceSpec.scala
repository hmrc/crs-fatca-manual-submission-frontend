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
import models.manual.OrgPartyType.{ReportingFI, ReportingFIWithFiler}
import models.manual.TaxResidentInformation
import models.manual.filercategory.WhatTypeOfFiler
import models.response.TINType._
import models.response.{AddressDetails, Country, FIDetail, TINDetails}
import models.{AddressNonUk, ReportId}
import org.scalatest.OptionValues
import pages.manual.filercategory.WhatTypeOfFilerPage
import pages.manual.sponsor.HaveSponsorPage

class ReportingFiServiceSpec extends SpecBase with OptionValues {

  private val service = new ReportingFiService()

  private val fatcaReportId = ReportId(FATCA, 2025, None, "TestfiID")

  private val addressDetails = AddressDetails(
    AddressLine1 = "1 Test Street",
    AddressLine2 = Some("Test Area"),
    AddressLine3 = Some("Test Town"),
    AddressLine4 = Some("Test County"),
    CountryCode = Some("GB"),
    PostalCode = Some("TE1 1ST")
  )

  private val tinDetails = Seq(
    TINDetails(UTR, "1234567890", "GB"),
    TINDetails(CRN, "AB123456", "IE")
  )

  private def fiDetail(tins: Option[Seq[TINDetails]] = Some(tinDetails)): FIDetail =
    FIDetail(
      FIID = "TES683373339",
      FIName = "First FI",
      SubscriptionID = "subscription-id",
      TINDetails = tins,
      GIIN = None,
      IsFIUser = true,
      AddressDetails = addressDetails,
      PrimaryContactDetails = None,
      SecondaryContactDetails = None
    )

  private val expectedAddress = AddressNonUk(
    addressLine1 = "1 Test Street",
    addressLine2 = Some("Test Area"),
    addressLine3 = "Test Town",
    addressLine4 = Some("Test County"),
    postcode = Some("TE1 1ST"),
    country = "GB"
  )

  private val expectedResidency = Seq(
    TaxResidentInformation(Country("GB", ""), taxIdentifierNumber = Some("1234567890")),
    TaxResidentInformation(Country("IE", ""), taxIdentifierNumber = Some("AB123456"))
  )

  "ReportingFiService.getReportingFi" - {

    "for a CRS report" - {

      "must return a ReportingFI with the FI name, address and tax resident information" in {
        val result = service.getReportingFi(fiDetail(), emptyUserAnswers, reportId)

        result.value mustBe ReportingFI(
          name = "First FI",
          address = expectedAddress,
          residency = expectedResidency,
          reportId = reportId
        )
      }

      "must map each TIN detail to a tax resident information entry" in {
        val result = service.getReportingFi(fiDetail(), emptyUserAnswers, reportId)

        val residency = result.value.residency

        residency.map(_.country.code) mustBe Seq("GB", "IE")
        residency.flatMap(_.taxIdentifierNumber) mustBe Seq("1234567890", "AB123456")
      }

      "must return no tax resident information when the FI has no TIN details" in {
        val result = service.getReportingFi(fiDetail(tins = None), emptyUserAnswers, reportId)

        result.value.residency mustBe empty
      }

      "must map the FI address" in {
        val result = service.getReportingFi(fiDetail(), emptyUserAnswers, reportId)

        result.value.address mustBe expectedAddress
      }

      "must ignore the sponsor and filer type answers" in {
        val answers = emptyUserAnswers
          .withPage(HaveSponsorPage(), true)
          .withPage(WhatTypeOfFilerPage(), WhatTypeOfFiler.Foreign)

        val result = service.getReportingFi(fiDetail(), answers, reportId)

        result.value mustBe a[ReportingFI]
      }
    }

    "for a FATCA report" - {

      "must return a ReportingFI when the FI has a sponsor" in {
        val answers = emptyUserAnswers.withPage(HaveSponsorPage()(using fatcaReportId), true)

        val result = service.getReportingFi(fiDetail(), answers, fatcaReportId)

        result.value mustBe ReportingFI(
          name = "First FI",
          address = expectedAddress,
          residency = expectedResidency,
          reportId = fatcaReportId
        )
      }

      "must return a ReportingFIWithFiler when there is no sponsor but a filer type" in {
        val answers = emptyUserAnswers
          .withPage(HaveSponsorPage()(using fatcaReportId), false)
          .withPage(WhatTypeOfFilerPage()(using fatcaReportId), WhatTypeOfFiler.Foreign)

        val result = service.getReportingFi(fiDetail(), answers, fatcaReportId)

        result.value mustBe ReportingFIWithFiler(
          name = "First FI",
          address = expectedAddress,
          residency = expectedResidency,
          reportId = fatcaReportId,
          filerCategory = WhatTypeOfFiler.Foreign
        )
      }

      "must return a ReportingFIWithFiler when the sponsor question is unanswered but a filer type is given" in {
        val answers = emptyUserAnswers
          .withPage(WhatTypeOfFilerPage()(using fatcaReportId), WhatTypeOfFiler.Registered)

        val result = service.getReportingFi(fiDetail(), answers, fatcaReportId)

        result.value mustBe ReportingFIWithFiler(
          name = "First FI",
          address = expectedAddress,
          residency = expectedResidency,
          reportId = fatcaReportId,
          filerCategory = WhatTypeOfFiler.Registered
        )
      }

      "must prefer the sponsor answer over the filer type" in {
        val answers = emptyUserAnswers
          .withPage(HaveSponsorPage()(using fatcaReportId), true)
          .withPage(WhatTypeOfFilerPage()(using fatcaReportId), WhatTypeOfFiler.Foreign)

        val result = service.getReportingFi(fiDetail(), answers, fatcaReportId)

        result.value mustBe a[ReportingFI]
      }

      "must return None when there is no sponsor and no filer type" in {
        val answers = emptyUserAnswers.withPage(HaveSponsorPage()(using fatcaReportId), false)

        service.getReportingFi(fiDetail(), answers, fatcaReportId) mustBe None
      }

      "must return None when there are no answers at all" in {
        service.getReportingFi(fiDetail(), emptyUserAnswers, fatcaReportId) mustBe None
      }

      "must not require any sponsor or filer answers for a CRS report" in {
        service.getReportingFi(fiDetail(), emptyUserAnswers, reportId) mustBe defined
      }
    }
  }
}
