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
import connectors.SubmissionConnector
import models.ServiceErrors.{Downstream_Error, NoFiDetailFound}
import models.TypeOfReport
import models.TypeOfReport.Information
import models.manual.ConversationId
import models.manual.xml.XmlRegime.XML_FATCA
import models.manual.xml.{CreateXmlReportPayload, MissingReportingFI, XmlProcessingError, XmlRegime, XmlReportType}
import models.requests.{CRSReportType, FATCAReportType, MessageType, SubmissionRequest}
import models.response.{AddressDetails, FIDetail, SubmissionResponse}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, reset, verify, when}
import uk.gov.hmrc.http.{HeaderCarrier, HttpException}

import java.time.LocalDate
import scala.concurrent.{ExecutionContext, Future}
import scala.xml.Elem

class SubmissionServiceSpec extends SpecBase {

  private val mockSubmissionConnector           = mock[SubmissionConnector]
  private val mockCreateXmlReportPayloadService = mock[CreateXmlReportPayloadService]
  private val mockXmlService                    = mock[XmlService]
  private val mockViewFIService                 = mock[ViewFIService]

  private val service = new SubmissionService(
    mockSubmissionConnector,
    mockCreateXmlReportPayloadService,
    mockXmlService,
    mockViewFIService
  )

  override def afterEach(): Unit = {
    super.afterEach()
    reset(mockSubmissionConnector, mockCreateXmlReportPayloadService, mockXmlService, mockViewFIService)
  }

  implicit private val ec: ExecutionContext = ExecutionContext.global
  implicit private val hc: HeaderCarrier    = HeaderCarrier()

  private val subscriptionId = "subscription-id"

  private val fiDetail = FIDetail(
    FIID = "TES683373339",
    FIName = "First FI",
    SubscriptionID = subscriptionId,
    TINDetails = None,
    GIIN = None,
    IsFIUser = true,
    AddressDetails = AddressDetails("1 Street", None, None, None, Some("GB"), None),
    PrimaryContactDetails = None,
    SecondaryContactDetails = None
  )

  private val payload = CreateXmlReportPayload(
    messageRefId = "some-message-ref-id",
    xmlRegime = XmlRegime.XML_CRS,
    reportType = XmlReportType.NewInformation,
    reportId = reportId
  )

  private val xml: Elem = <crs:CRS_OECD version="3.0"/>

  private val conversationId     = ConversationId("conversation-id")
  private val submissionResponse = SubmissionResponse(conversationId)

  private val nilReportId      = reportId.copy(reportType = Some(TypeOfReport.NilReport))
  private val fatcaReportId    = reportId.copy(regime = models.SubmissionsConstants.FATCA)
  private val fatcaNilReportId = fatcaReportId.copy(reportType = Some(TypeOfReport.NilReport))

  private def stubSuccessfulBuild(): Unit = {
    when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
    when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Right(payload))
    when(mockXmlService.createXml(any(), any())).thenReturn(Right(xml))
    when(mockSubmissionConnector.submit(any())(using any())).thenReturn(Future.successful(submissionResponse))
  }

  private def submittedRequest(report: models.ReportId = reportId): SubmissionRequest = {
    stubSuccessfulBuild()

    val request = ArgumentCaptor.forClass(classOf[SubmissionRequest])

    service.submit(emptyUserAnswers, report, subscriptionId).futureValue

    verify(mockSubmissionConnector).submit(request.capture())(using any())
    request.getValue
  }

  "SubmissionService.submit" - {

    "must return the conversation id returned by the submission connector" in {
      stubSuccessfulBuild()

      val result = service.submit(emptyUserAnswers, reportId, subscriptionId).futureValue

      result mustBe conversationId
    }

    "must look the financial institution up with the subscription id and the report's FI id" in {
      stubSuccessfulBuild()

      service.submit(emptyUserAnswers, reportId, subscriptionId).futureValue

      verify(mockViewFIService).getFIDetail(eqTo(subscriptionId), eqTo(reportId.fiId))(using any())
    }

    "must build the payload for the report and turn it into xml before submitting" in {
      stubSuccessfulBuild()

      val answers = emptyUserAnswers
      service.submit(answers, reportId, subscriptionId).futureValue

      verify(mockCreateXmlReportPayloadService).createXmlReportPayload(any(), eqTo(answers), eqTo(fiDetail), eqTo(reportId))
      verify(mockXmlService).createXml(eqTo(payload), eqTo(reportId))
    }

    "must submit the generated xml with the report and file details" in {
      val request = submittedRequest()

      request.reportingEntityName mustBe Some(fiDetail.FIName)
      request.reportingPeriod mustBe LocalDate.of(reportId.reportingYear, 12, 31)
      request.sendingCompanyIn mustBe reportId.fiId
      request.payload mustBe xml.toString
    }

    "must submit a CRS new information report as CRS / NewInformation" in {
      val request = submittedRequest(reportId)

      request.messageType mustBe MessageType.CRS
      request.reportType mustBe CRSReportType.NewInformation
    }

    "must submit a CRS nil report as CRS / NilReport" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any()))
        .thenReturn(Right(payload.copy(reportType = XmlReportType.NilReport)))
      when(mockXmlService.createXml(any(), any())).thenReturn(Right(xml))
      when(mockSubmissionConnector.submit(any())(using any())).thenReturn(Future.successful(submissionResponse))

      val request = ArgumentCaptor.forClass(classOf[SubmissionRequest])

      service.submit(emptyUserAnswers, nilReportId, subscriptionId).futureValue

      verify(mockSubmissionConnector).submit(request.capture())(using any())
      val verifier = request.getValue

      verifier.messageType mustBe MessageType.CRS
      verifier.reportType mustBe CRSReportType.NilReport
    }

    "must submit a FATCA new information report as FATCA / NewInformation" in {
      // val request = submittedRequest(fatcaReportId.copy(reportType = Some(Information)))

      // request.messageType mustBe MessageType.FATCA
      // request.reportType mustBe FATCAReportType.NewInformation

      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any()))
        .thenReturn(Right(payload.copy(reportType = XmlReportType.NewInformation, xmlRegime = XML_FATCA)))
      when(mockXmlService.createXml(any(), any())).thenReturn(Right(xml))
      when(mockSubmissionConnector.submit(any())(using any())).thenReturn(Future.successful(submissionResponse))

      val request = ArgumentCaptor.forClass(classOf[SubmissionRequest])

      service.submit(emptyUserAnswers, fatcaReportId.copy(reportType = Some(Information)), subscriptionId).futureValue

      verify(mockSubmissionConnector).submit(request.capture())(using any())
      val verifier = request.getValue

      verifier.messageType mustBe MessageType.FATCA
      verifier.reportType mustBe FATCAReportType.NewInformation
    }

    "must submit a FATCA nil report as FATCA / NilReport" in {

      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any()))
        .thenReturn(Right(payload.copy(reportType = XmlReportType.NilReport, xmlRegime = XML_FATCA)))
      when(mockXmlService.createXml(any(), any())).thenReturn(Right(xml))
      when(mockSubmissionConnector.submit(any())(using any())).thenReturn(Future.successful(submissionResponse))

      val request = ArgumentCaptor.forClass(classOf[SubmissionRequest])

      service.submit(emptyUserAnswers, fatcaNilReportId, subscriptionId).futureValue

      verify(mockSubmissionConnector).submit(request.capture())(using any())
      val verifier = request.getValue

      verifier.messageType mustBe MessageType.FATCA
      verifier.reportType mustBe FATCAReportType.NilReport
    }

    "must use one message reference id for the payload and the submission request" in {
      stubSuccessfulBuild()

      val messageRefId = ArgumentCaptor.forClass(classOf[String])
      val request      = ArgumentCaptor.forClass(classOf[SubmissionRequest])

      service.submit(emptyUserAnswers, reportId, subscriptionId).futureValue

      verify(mockCreateXmlReportPayloadService).createXmlReportPayload(messageRefId.capture(), any(), any(), any())
      verify(mockSubmissionConnector).submit(request.capture())(using any())

      messageRefId.getValue must fullyMatch regex s"^GB${reportId.reportingYear}GB-${reportId.fiId}-[0-9A-F]{8}$$"
      request.getValue.messageRefId.value mustBe messageRefId.getValue
    }

    "must fail with the payload error when the payload cannot be created" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Left(MissingReportingFI()))

      val result = service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue

      result mustBe XmlProcessingError(MissingReportingFI().message)
      verify(mockXmlService, never()).createXml(any(), any())
      verify(mockSubmissionConnector, never()).submit(any())(using any())
    }

    "must fail with the xml error when the xml cannot be created" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Right(payload))
      when(mockXmlService.createXml(any(), any())).thenReturn(Left(MissingReportingFI()))

      val result = service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue

      result mustBe XmlProcessingError(MissingReportingFI().message)
      verify(mockSubmissionConnector, never()).submit(any())(using any())
    }

    "must propagate the failure to look up the financial institution and not submit anything" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.failed(NoFiDetailFound))

      val result = service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue

      result mustBe NoFiDetailFound
      verify(mockCreateXmlReportPayloadService, never()).createXmlReportPayload(any(), any(), any(), any())
      verify(mockXmlService, never()).createXml(any(), any())
      verify(mockSubmissionConnector, never()).submit(any())(using any())
    }

    "must fail with Downstream_Error when the submission connector fails" in {
      stubSuccessfulBuild()
      when(mockSubmissionConnector.submit(any())(using any())).thenReturn(Future.failed(Downstream_Error))

      service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue mustBe Downstream_Error
    }

    "must convert any exception thrown by the connector into Downstream_Error" in {
      stubSuccessfulBuild()
      when(mockSubmissionConnector.submit(any())(using any()))
        .thenReturn(Future.failed(HttpException("submission failed", 500)))

      service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue mustBe Downstream_Error
    }
  }
}
