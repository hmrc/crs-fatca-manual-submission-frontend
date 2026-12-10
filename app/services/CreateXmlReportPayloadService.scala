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

import com.google.inject.Inject
import models.SubmissionsConstants.CRS
import models.TypeOfReport.{Information, NilReport}
import models.manual.xml.XmlRegime.{XML_CRS, XML_FATCA}
import models.manual.xml.XmlReportType.{NewInformation, NilReport as XmlNilReport}
import models.manual.xml.{
  AccountReportsEmpty,
  AccountReportsMissingInformation,
  CreateXmlReportPayload,
  MissingReportType,
  MissingReportingFI,
  MissingSponsor,
  XmlReportPayloadError,
  XmlReportType
}
import models.response.FIDetail
import models.{DocTypeIndic, ReportId, TypeOfReport, UserAnswers}
import pages.manual.reportdetails.TypeOfReportPage
import pages.manual.sponsor.HaveSponsorPage
import utils.manual.MissingField

class CreateXmlReportPayloadService @Inject() (sponsorService: SponsorService,
                                               reportingFiService: ReportingFiService,
                                               accountReportTransformerService: AccountReportTransformerService
) {

  def createXmlReportPayload(messageRefId: String,
                             userAnswers: UserAnswers,
                             fiDetail: FIDetail,
                             reportId: ReportId
  ): Either[XmlReportPayloadError, CreateXmlReportPayload] = {
    val xmlRegime = if reportId.regime == CRS then XML_CRS else XML_FATCA

    reportTypeOf(userAnswers).fold(
      error => Left(error),
      xmlReportType =>
        (xmlRegime, xmlReportType) match {
          case (XML_CRS, XmlNilReport) =>
            Right(
              CreateXmlReportPayload(messageRefId, xmlRegime, xmlReportType, reportId, messageTypeIndic = Some("CRS703"))
            )
          case (XML_CRS, NewInformation) =>
            accountReportTransformerService.getTransformedAccountReports(userAnswers, reportId) match {
              case Right(reports) =>
                if (reports.isEmpty) {
                  Left(AccountReportsEmpty())
                } else {
                  reportingFiService.getReportingFi(fiDetail, userAnswers, reportId) match {
                    case Some(reportingFi) =>
                      Right(
                        CreateXmlReportPayload(
                          messageRefId,
                          xmlRegime,
                          xmlReportType,
                          reportId,
                          accountReports = reports,
                          reportFi = Some(reportingFi),
                          sponsor = None,
                          messageTypeIndic = Some("CRS701"),
                          docTypeIndic = Some(DocTypeIndic.CRS_NEW_INFORMATION.xmlValue)
                        )
                      )
                    case None =>
                      Left(MissingReportingFI())
                  }
                }
              case Left(error) =>
                error match {
                  case MissingField(msg) =>
                    Left(AccountReportsMissingInformation(msg))
                }

            }
          case (XML_FATCA, NewInformation) =>
            accountReportTransformerService.getTransformedAccountReports(userAnswers, reportId) match {
              case Right(reports) =>
                if (reports.isEmpty) {
                  Left(AccountReportsEmpty())
                } else {
                  reportingFiService.getReportingFi(fiDetail, userAnswers, reportId) match {
                    case Some(reportingFi) =>
                      val sponsor = sponsorService.getSponsor(userAnswers, reportId)
                      if (userAnswers.get(HaveSponsorPage()(reportId)).contains(true) && sponsor.isEmpty) {
                        Left(MissingSponsor())
                      } else {
                        Right(
                          CreateXmlReportPayload(
                            messageRefId,
                            xmlRegime,
                            xmlReportType,
                            reportId,
                            accountReports = reports,
                            reportFi = Some(reportingFi),
                            sponsor = sponsor,
                            docTypeIndic = Some(DocTypeIndic.FATCA_NEW_INFORMATION.xmlValue)
                          )
                        )
                      }

                    case None =>
                      Left(MissingReportingFI())
                  }
                }
              case Left(MissingField(message)) =>
                Left(AccountReportsMissingInformation(message))
            }
          case (XML_FATCA, XmlNilReport) =>
            reportingFiService.getReportingFi(fiDetail, userAnswers, reportId) match {
              case Some(reportingFi) =>
                val sponsor = sponsorService.getSponsor(userAnswers, reportId)
                if (userAnswers.get(HaveSponsorPage()(reportId)).contains(true) && sponsor.isEmpty) {
                  Left(MissingSponsor())
                } else {
                  Right(
                    CreateXmlReportPayload(
                      messageRefId,
                      xmlRegime,
                      xmlReportType,
                      reportId,
                      reportFi = Some(reportingFi),
                      sponsor = sponsor,
                      docTypeIndic = Some(DocTypeIndic.FATCA_NEW_INFORMATION.xmlValue)
                    )
                  )
                }
              case None =>
                Left(MissingReportingFI())
            }
        }
    )
  }

  private def reportTypeOf(userAnswers: UserAnswers): Either[XmlReportPayloadError, XmlReportType] =
    userAnswers.get(TypeOfReportPage) match {
      case Some(Information) => Right(NewInformation)
      case Some(NilReport)   => Right(XmlNilReport)
      case None              => Left(MissingReportType())
    }
}
