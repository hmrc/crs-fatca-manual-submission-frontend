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

import jakarta.inject.Inject
import models.SubmissionsConstants.CRS
import models.{CRSMessageTypeIndic, DocSpec, DocTypeIndic, ReportId}
import models.manual.xml.{AccountReportsEmpty, CreateXmlReportPayload, MissingReportingFI, XmlReportPayloadError}
import models.manual.xml.XmlRegime.{XML_CRS, XML_FATCA}
import models.manual.xml.XmlReportType.{NewInformation as XMLNewInformation, NilReport as XmlNilReport}
import utils.DocRefIdGenerator
import utils.manual.{AeoiXmlWrapper, MessageSpecXml, XmlMarshaller}

import java.time.{Clock, Instant}
import java.util.UUID
import scala.xml.*

class XmlService @Inject() (clock: Clock) {
  val xmlWrapper = new AeoiXmlWrapper()

  def createXml(payload: CreateXmlReportPayload, reportId: ReportId): Either[XmlReportPayloadError, Elem] = {
    val xmlRegime     = payload.xmlRegime
    val xmlReportType = payload.reportType

    (xmlRegime, xmlReportType) match {
      case (XML_CRS, XmlNilReport) =>
        val nilReportCode = Some(CRSMessageTypeIndic.CRS703.xmlValue)
        val messageSpec = MessageSpecXml.crsMessageSpec(
          sendingCompanyIN = reportId.fiId,
          messageRefId = payload.messageRefId,
          messageTypeIndic = nilReportCode,
          reportingPeriod = reportingPeriodOf(reportId),
          timeStamp = Instant.now(clock)
        )

        Right(xmlWrapper.wrap(xmlRegime)(messageSpec))

      case (XML_CRS, XMLNewInformation) =>
        payload.reportFi match {
          case None => Left(MissingReportingFI())
          case Some(reportingFi) =>
            if (payload.accountReports.isEmpty) {
              Left(AccountReportsEmpty())
            } else {
              val newInformation = Some(CRSMessageTypeIndic.CRS701.xmlValue)
              val messageSpec = MessageSpecXml.crsMessageSpec(
                sendingCompanyIN = reportId.fiId,
                messageRefId = payload.messageRefId,
                messageTypeIndic = newInformation,
                reportingPeriod = reportingPeriodOf(reportId),
                timeStamp = Instant.now(clock)
              )

              val docRefId     = DocRefIdGenerator.crs(payload.messageRefId)
              val reportFiElem = XmlMarshaller.toOrganisationPartyType(reportingFi, Some(DocSpec(DocTypeIndic.CRS_NEW_INFORMATION, docRefId)))

              val accountReportsElems = accountReports(payload, reportId, DocTypeIndic.CRS_NEW_INFORMATION)

              val wrapAccountReports = wrapElement(
                "ReportingGroup",
                reportId
              )(accountReportsElems)

              val crsBodyContent = Seq(reportFiElem) ++ wrapAccountReports

              val bodyContent = wrapElement(
                "CrsBody",
                reportId
              )(crsBodyContent)

              Right(xmlWrapper.wrap(xmlRegime)(messageSpec, bodyContent))
            }
        }
      case (XML_FATCA, XmlNilReport) =>
        payload.reportFi match {
          case None => Left(MissingReportingFI())
          case Some(reportingFi) =>
            val messageSpec = MessageSpecXml.fatcaMessageSpec(
              sendingCompanyIN = reportId.fiId,
              messageRefId = payload.messageRefId,
              reportingPeriod = reportingPeriodOf(reportId),
              timeStamp = Instant.now(clock)
            )

            val reportingFiDocRefId = DocRefIdGenerator.fatca(reportId, payload.messageRefId)
            val reportFiElem        = XmlMarshaller.toOrganisationPartyType(reportingFi, Some(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, reportingFiDocRefId)))

            val sponsorElem = payload.sponsor match {
              case None => NodeSeq.Empty
              case Some(sponsor) =>
                val sponsorDocRefId = DocRefIdGenerator.fatca(reportId, payload.messageRefId)
                XmlMarshaller.toOrganisationPartyType(sponsor, Some(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, sponsorDocRefId)))
            }

            val nilReportDocRefId = DocRefIdGenerator.fatca(reportId, payload.messageRefId)
            val nilReportElem     = XmlMarshaller.buildFatcaNilReportXml(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, nilReportDocRefId), reportId)

            val reportingGroup = wrapElement(
              "ReportingGroup",
              reportId
            )(sponsorElem ++ nilReportElem)

            val fatcaBody = wrapElement(
              "FATCA",
              reportId
            )(reportFiElem ++ reportingGroup)

            Right(xmlWrapper.wrap(xmlRegime)(messageSpec, fatcaBody))
        }

      case (XML_FATCA, XMLNewInformation) =>
        payload.reportFi match {
          case None => Left(MissingReportingFI())
          case Some(reportingFi) =>
            if (payload.accountReports.isEmpty) {
              Left(AccountReportsEmpty())
            } else {
              val messageSpec = MessageSpecXml.fatcaMessageSpec(
                sendingCompanyIN = reportId.fiId,
                messageRefId = payload.messageRefId,
                reportingPeriod = reportingPeriodOf(reportId),
                timeStamp = Instant.now(clock)
              )

              val reprtingFiDocRefId = DocRefIdGenerator.fatca(reportId, payload.messageRefId)
              val reportFiElem       = XmlMarshaller.toOrganisationPartyType(reportingFi, Some(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, reprtingFiDocRefId)))

              val sponsorElem = payload.sponsor match {
                case None => NodeSeq.Empty
                case Some(sponsor) =>
                  val sponsorDocRefId = DocRefIdGenerator.fatca(reportId, payload.messageRefId)
                  XmlMarshaller.toOrganisationPartyType(sponsor, Some(DocSpec(DocTypeIndic.FATCA_NEW_INFORMATION, sponsorDocRefId)))
              }

              val accountReportsElems = accountReports(payload, reportId, DocTypeIndic.FATCA_NEW_INFORMATION)

              val reportingGroup = wrapElement(
                "ReportingGroup",
                reportId
              )(sponsorElem ++ accountReportsElems)

              val fatcaBody = wrapElement(
                "FATCA",
                reportId
              )(reportFiElem ++ reportingGroup)

              Right(xmlWrapper.wrap(xmlRegime)(messageSpec, fatcaBody))
            }
        }
    }

  }

  private def reportingPeriodOf(reportId: ReportId) = s"${reportId.reportingYear}-12-31"

  private def wrapElement(elementName: String, reportId: ReportId)(children: NodeSeq): Elem =
    Elem(
      prefix = reportId.parentPrefix,
      label = elementName,
      attributes = Null,
      scope = TopScope,
      minimizeEmpty = false,
      child = children*
    )

  private def accountReports(payload: CreateXmlReportPayload, reportId: ReportId, docTypeIndic: DocTypeIndic) = payload.accountReports.map {
    accountReport =>
      val accountHolderOrgs = accountReport.orgAccountHolders.map {
        orgAccHolder =>
          XmlMarshaller.toOrganisationPartyType(orgAccHolder)
      }

      val accountHolderInds = accountReport.individualAccountHolders.map {
        indAccHolder =>
          XmlMarshaller.toIndividualType(indAccHolder)
      }
      val allAccountHoldersElems = accountHolderOrgs ++ accountHolderInds

      val individualControllingPersonElems = accountReport.individualCpsos.map {
        cpso =>
          XmlMarshaller.toIndividualType(cpso)
      }

      val orgControllingPersonElems = accountReport.orgCpsos.map {
        cpso =>
          XmlMarshaller.toOrganisationPartyType(cpso)
      }
      val allCpsoElems = individualControllingPersonElems ++ orgControllingPersonElems

      val accountDocRefId =
        if reportId.regime == CRS then DocRefIdGenerator.crs(payload.messageRefId) else DocRefIdGenerator.fatca(reportId, payload.messageRefId)
      XmlMarshaller.toAccountReport(accountReport.account, reportId, Some(DocSpec(docTypeIndic, accountDocRefId)))(
        allAccountHoldersElems ++ allCpsoElems
      )
  }
}
