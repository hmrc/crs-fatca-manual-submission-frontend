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
import models.ServiceErrors.NoFiDetailFound
import models.manual.ConversationId
import models.manual.xml.{CreateXmlReportPayload, MissingReportingFI, XmlProcessingError, XmlRegime, XmlReportType}
import models.response.{AddressDetails, FIDetail, SubmissionResponse}
import org.mockito.ArgumentCaptor
import org.mockito.ArgumentMatchers.{any, eq as eqTo}
import org.mockito.Mockito.{never, reset, verify, when}
import uk.gov.hmrc.http.HeaderCarrier
import scala.concurrent.{ExecutionContext, Future}
import scala.xml.Elem

class SubmissionServiceSpec extends SpecBase {

  private val mockCreateXmlReportPayloadService = mock[CreateXmlReportPayloadService]
  private val mockXmlService                    = mock[XmlService]
  private val mockViewFIService                 = mock[ViewFIService]
  private val mockSubmissionConnector           = mock[SubmissionConnector]

  private val service = new SubmissionService(
    mockSubmissionConnector,
    mockCreateXmlReportPayloadService,
    mockXmlService,
    mockViewFIService
  )

  private val conversationId = ConversationId("some-conversation-id")

  override def afterEach(): Unit = {
    super.afterEach()
    reset(mockViewFIService, mockCreateXmlReportPayloadService, mockXmlService, mockSubmissionConnector)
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

  "SubmissionService.submit" - {

    "must return a conversation id when the payload and the xml are built" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Right(payload))
      when(mockXmlService.createXml(any(), any())).thenReturn(Right(xml))
      when(mockSubmissionConnector.submit(any())(using any())).thenReturn(Future.successful(SubmissionResponse(conversationId)))

      val result = service.submit(emptyUserAnswers, reportId, subscriptionId).futureValue

      result.value must not be empty
      result.value mustBe "some-conversation-id"
    }

    "must look the financial institution up with the subscription id and the report's FI id" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Right(payload))
      when(mockXmlService.createXml(any(), any())).thenReturn(Right(xml))

      service.submit(emptyUserAnswers, reportId, subscriptionId).futureValue

      verify(mockViewFIService).getFIDetail(eqTo(subscriptionId), eqTo(reportId.fiId))(using any())
    }

    "must build the payload for the report and turn it into xml" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Right(payload))
      when(mockXmlService.createXml(any(), any())).thenReturn(Right(xml))

      val answers = emptyUserAnswers
      service.submit(answers, reportId, subscriptionId).futureValue

      verify(mockCreateXmlReportPayloadService).createXmlReportPayload(any(), eqTo(answers), eqTo(fiDetail), eqTo(reportId))
      verify(mockXmlService).createXml(eqTo(payload), eqTo(reportId))
    }

    "must generate a message reference id in the GB<period>GB-<fiId>-<sequence> shape" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Right(payload))
      when(mockXmlService.createXml(any(), any())).thenReturn(Right(xml))

      val messageRefId = ArgumentCaptor.forClass(classOf[String])

      service.submit(emptyUserAnswers, reportId, subscriptionId).futureValue

      verify(mockCreateXmlReportPayloadService).createXmlReportPayload(messageRefId.capture(), any(), any(), any())
      messageRefId.getValue must fullyMatch regex s"^GB${reportId.reportingYear}GB-${reportId.fiId}-[0-9A-F]{8}$$"
    }

    "must fail with the payload error when the payload cannot be created" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Left(MissingReportingFI()))

      val result = service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue

      result mustBe XmlProcessingError(MissingReportingFI().message)
      verify(mockXmlService, never()).createXml(any(), any())
    }

    "must fail with the xml error when the xml cannot be created" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.successful(fiDetail))
      when(mockCreateXmlReportPayloadService.createXmlReportPayload(any(), any(), any(), any())).thenReturn(Right(payload))
      when(mockXmlService.createXml(any(), any())).thenReturn(Left(MissingReportingFI()))

      val result = service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue

      result mustBe XmlProcessingError(MissingReportingFI().message)
    }

    "must propagate the failure to look up the financial institution" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.failed(NoFiDetailFound))

      val result = service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue

      result mustBe NoFiDetailFound
      verify(mockCreateXmlReportPayloadService, never()).createXmlReportPayload(any(), any(), any(), any())
      verify(mockXmlService, never()).createXml(any(), any())
    }

    "must not call the payload service when the FI lookup fails" in {
      when(mockViewFIService.getFIDetail(any(), any())(using any())).thenReturn(Future.failed(NoFiDetailFound))

      service.submit(emptyUserAnswers, reportId, subscriptionId).failed.futureValue

      verify(mockCreateXmlReportPayloadService, never()).createXmlReportPayload(any(), any(), any(), any())
    }
  }
}
