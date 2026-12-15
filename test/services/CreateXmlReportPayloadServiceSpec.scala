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
import models.TypeOfReport.{Information, NilReport}
import models.manual.AccountType.CrsAccount
import models.manual.OrgPartyType
import models.manual.account.{AccountNumber, WasAccountOpen, WhatAccountType}
import models.manual.account.report.AccountReportForMarshaller
import models.manual.filercategory.WhatTypeOfFilerIsSponsor.DirectNonFinancial
import models.manual.xml.{
  AccountReportsEmpty,
  AccountReportsMissingInformation,
  CreateXmlReportPayload,
  MissingReportingFI,
  MissingSponsor,
  XmlRegime,
  XmlReportType
}
import models.response.{AddressDetails, FIDetail}
import models.{AccountBalance, Currency, DocTypeIndic, NumberType, ReportId, TypeOfReport, UkAddress, UserAnswers}
import org.mockito.ArgumentMatchers.any
import org.mockito.Mockito.when
import pages.manual.reportdetails.TypeOfReportPage
import pages.manual.sponsor.HaveSponsorPage
import utils.manual.MissingField

class CreateXmlReportPayloadServiceSpec extends SpecBase {

  private val mockSponsorService                  = mock[SponsorService]
  private val mockReportingFiService              = mock[ReportingFiService]
  private val mockAccountReportTransformerService = mock[AccountReportTransformerService]

  private val service = new CreateXmlReportPayloadService(
    mockSponsorService,
    mockReportingFiService,
    mockAccountReportTransformerService
  )

  private val fatcaReportId = reportId.copy(regime = FATCA)

  private val ukAddress = UkAddress("1 Street", None, "Leeds", None, "LS1 1AA", "GB")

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

  private def reportingFi(report: ReportId = reportId): OrgPartyType.ReportingFI =
    OrgPartyType.ReportingFI("First FI", ukAddress, Seq.empty, report)

  private def sponsor(report: ReportId = fatcaReportId): OrgPartyType.Sponsor =
    OrgPartyType.Sponsor("Sponsor Ltd", ukAddress, Seq.empty, report, DirectNonFinancial)

  private val crsAccount = CrsAccount(
    numberType = Some(NumberType.Iban),
    accountIdentifier = AccountNumber("ACC-49"),
    isUndocumented = false,
    isDormant = false,
    isClosed = false,
    wasOpenInRP = WasAccountOpen.Yes,
    accountBalance = AccountBalance(Currency.GBP, "100"),
    howManyJointHolders = None,
    accountType = WhatAccountType.Depository,
    payments = List.empty
  )

  private val transformedReports = Seq(AccountReportForMarshaller(account = crsAccount))

  private def answers(
    reportType: TypeOfReport = Information,
    haveSponsor: Option[Boolean] = None,
    report: ReportId = reportId
  ): UserAnswers = {
    val withReportType = emptyUserAnswers.withPage(TypeOfReportPage, reportType)

    haveSponsor.fold(withReportType)(
      value => withReportType.withPage(HaveSponsorPage()(using report), value)
    )
  }

  "CreateXmlReportPayloadService.createXmlReportPayload" - {

    "for a CRS report" - {

      "must build a nil report payload with no account reports or reporting FI" in {
        val nilReportReportId = reportId.copy(reportType = Some(NilReport))
        val result            = service.createXmlReportPayload("ref-1", answers(NilReport), fiDetail, nilReportReportId)

        result mustBe Right(
          CreateXmlReportPayload(
            messageRefId = "ref-1",
            xmlRegime = XmlRegime.XML_CRS,
            reportType = XmlReportType.NilReport,
            reportId = nilReportReportId,
            messageTypeIndic = Some("CRS703")
          )
        )
      }

      "must build a new information payload with the transformed account reports and the reporting FI" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Right(transformedReports))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi()))

        val result = service
          .createXmlReportPayload("ref-1", answers(Information), fiDetail, reportId.copy(reportType = Some(TypeOfReport.Information)))
          .getOrElse(fail("Expected Payload but got error"))

        result.messageRefId mustBe "ref-1"
        result.xmlRegime mustBe XmlRegime.XML_CRS
        result.reportType mustBe XmlReportType.NewInformation
        result.reportId mustBe reportId.copy(reportType = Some(TypeOfReport.Information))
        result.accountReports mustBe transformedReports
        result.reportFi mustBe Some(reportingFi())
        result.sponsor mustBe None
        result.messageTypeIndic mustBe Some("CRS701")
        result.docTypeIndic mustBe Some(DocTypeIndic.CRS_NEW_INFORMATION.xmlValue)
      }

      "must fail when the reporting FI cannot be found" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Right(transformedReports))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(None)

        service.createXmlReportPayload("ref-1", answers(Information), fiDetail, reportId.copy(reportType = Some(TypeOfReport.Information))) mustBe
          Left(MissingReportingFI())
      }

      "must fail with the mapping message when the account reports cannot be transformed" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Left(MissingField("Missing address")))

        service.createXmlReportPayload("ref-1", answers(Information), fiDetail, reportId.copy(reportType = Some(TypeOfReport.Information))) mustBe
          Left(AccountReportsMissingInformation("Missing address"))
      }

      "must fail with there are no account reports if account reports are empty for new information" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Right(Seq.empty))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi()))

        service.createXmlReportPayload("ref-1", answers(Information), fiDetail, reportId.copy(reportType = Some(TypeOfReport.Information))) mustBe
          Left(AccountReportsEmpty())
      }
    }

    "for a FATCA report" - {

      "must build a nil report payload with a sponsor" in {
        val nilReportId = fatcaReportId.copy(reportType = Some(NilReport))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi(nilReportId)))
        when(mockSponsorService.getSponsor(any(), any())).thenReturn(Some(sponsor()))

        val result = service
          .createXmlReportPayload("ref-1", answers(NilReport, Some(true), nilReportId), fiDetail, nilReportId)
          .getOrElse(fail("Expected Payload but got error"))

        result.xmlRegime mustBe XmlRegime.XML_FATCA
        result.reportType mustBe XmlReportType.NilReport
        result.reportFi mustBe Some(reportingFi(nilReportId))
        result.sponsor mustBe Some(sponsor())
        result.accountReports mustBe empty
        result.docTypeIndic mustBe Some(DocTypeIndic.FATCA_NEW_INFORMATION.xmlValue)
      }

      "must build a nil report payload without a sponsor" in {
        val nilReportId = fatcaReportId.copy(reportType = Some(NilReport))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi(nilReportId)))
        when(mockSponsorService.getSponsor(any(), any())).thenReturn(None)

        val result = service
          .createXmlReportPayload("ref-1", answers(NilReport, Some(false), nilReportId), fiDetail, nilReportId)
          .getOrElse(fail("Expected Payload but got error"))

        result.sponsor mustBe None
        result.reportFi mustBe Some(reportingFi(nilReportId))
      }

      "must fail a nil report when a sponsor is required but cannot be found" in {
        val nilReportId = fatcaReportId.copy(reportType = Some(NilReport))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi(nilReportId)))
        when(mockSponsorService.getSponsor(any(), any())).thenReturn(None)

        val result = service.createXmlReportPayload("ref-1", answers(NilReport, Some(true), nilReportId), fiDetail, nilReportId)

        result mustBe Left(MissingSponsor())
      }

      "must fail a nil report when the reporting FI cannot be found" in {
        val nilReportId = fatcaReportId.copy(reportType = Some(NilReport))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(None)

        val result = service.createXmlReportPayload("ref-1", answers(NilReport, Some(false), nilReportId), fiDetail, nilReportId)

        result mustBe Left(MissingReportingFI())
      }

      "must build a new information payload with a sponsor" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Right(transformedReports))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi(fatcaReportId)))
        when(mockSponsorService.getSponsor(any(), any())).thenReturn(Some(sponsor()))

        val result = service
          .createXmlReportPayload("ref-1",
                                  answers(Information, Some(true), fatcaReportId),
                                  fiDetail,
                                  fatcaReportId.copy(reportType = Some(TypeOfReport.Information))
          )
          .getOrElse(fail("Expected Payload but got error"))

        result.xmlRegime mustBe XmlRegime.XML_FATCA
        result.reportType mustBe XmlReportType.NewInformation
        result.accountReports mustBe transformedReports
        result.reportFi mustBe Some(reportingFi(fatcaReportId))
        result.sponsor mustBe Some(sponsor())
        result.docTypeIndic mustBe Some(DocTypeIndic.FATCA_NEW_INFORMATION.xmlValue)
      }

      "must build a new information payload without a sponsor" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Right(transformedReports))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi(fatcaReportId)))
        when(mockSponsorService.getSponsor(any(), any())).thenReturn(None)

        val result = service
          .createXmlReportPayload("ref-1",
                                  answers(Information, Some(false), fatcaReportId),
                                  fiDetail,
                                  fatcaReportId.copy(reportType = Some(TypeOfReport.Information))
          )
          .getOrElse(fail("Expected Payload but got error"))

        result.sponsor mustBe None
        result.reportFi mustBe Some(reportingFi(fatcaReportId))
      }

      "must fail a new information report when a sponsor is required but cannot be found" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Right(transformedReports))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi(fatcaReportId)))
        when(mockSponsorService.getSponsor(any(), any())).thenReturn(None)

        val result = service.createXmlReportPayload("ref-1",
                                                    answers(Information, Some(true), fatcaReportId),
                                                    fiDetail,
                                                    fatcaReportId.copy(reportType = Some(TypeOfReport.Information))
        )

        result mustBe Left(MissingSponsor())
      }

      "must fail a new information report when the reporting FI cannot be found" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Right(transformedReports))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(None)

        val result = service.createXmlReportPayload("ref-1",
                                                    answers(Information, Some(false), fatcaReportId),
                                                    fiDetail,
                                                    fatcaReportId.copy(reportType = Some(TypeOfReport.Information))
        )

        result mustBe Left(MissingReportingFI())
      }

      "must fail a new information report when the account reports cannot be transformed" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Left(MissingField("Missing address")))

        val result = service.createXmlReportPayload("ref-1",
                                                    answers(Information, Some(false), fatcaReportId),
                                                    fiDetail,
                                                    fatcaReportId.copy(reportType = Some(TypeOfReport.Information))
        )

        result mustBe Left(AccountReportsMissingInformation("Missing address"))
      }

      "must fail with no account reports when there are no account reports" in {
        when(mockAccountReportTransformerService.getTransformedAccountReports(any(), any())).thenReturn(Right(Seq.empty))
        when(mockReportingFiService.getReportingFi(any(), any(), any())).thenReturn(Some(reportingFi(fatcaReportId)))
        when(mockSponsorService.getSponsor(any(), any())).thenReturn(Some(sponsor()))

        val result = service.createXmlReportPayload("ref-1",
                                                    answers(Information, Some(false), fatcaReportId),
                                                    fiDetail,
                                                    fatcaReportId.copy(reportType = Some(TypeOfReport.Information))
        )

        result mustBe Left(AccountReportsEmpty())
      }
    }
  }
}
