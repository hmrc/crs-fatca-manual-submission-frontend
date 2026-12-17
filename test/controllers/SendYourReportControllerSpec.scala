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

package controllers

import base.SpecBase
import connectors.{DatabaseConnector, FileDetailsConnector}
import models.SubmissionsConstants.CRS
import models.TypeOfReport.NilReport
import models.fileDetails.{Accepted, Pending, Rejected, RejectedSDES}
import models.manual.ConversationId
import models.{ReportId, UserAnswers}
import org.mockito.ArgumentMatchers.{any, argThat}
import org.mockito.Mockito.{never, reset, verify, when}
import pages.ReportIdPage
import pages.manual.ConversationIdPage
import play.api.inject
import play.api.inject.bind
import play.api.libs.json.Json
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import services.SubmissionService
import uk.gov.hmrc.http.HeaderCarrier
import views.html.manual.SendYourReportView

import scala.concurrent.{ExecutionContext, Future}

class SendYourReportControllerSpec extends SpecBase {

  private val mockService              = mock[SubmissionService]
  private val mockFileDetailsConnector = mock[FileDetailsConnector]

  private val mockRepository = mock[DatabaseConnector]

  override def afterEach(): Unit = {
    reset(mockRepository, mockService, mockFileDetailsConnector)
    super.afterEach()
  }

  "SendYourReport Controller" - {

    val ua = emptyUserAnswers.withPage(ReportIdPage, reportId)

    val conversationId = "test-conversation-id"

    val isNilReport = false

    "onPageLoad" - {

      "must return OK and the correct view for a GET" in {

        val application = applicationBuilder(maybeUserAnswers = Some(ua)).build()

        running(application) {
          val request = FakeRequest(GET, controllers.manual.routes.SendYourReportController.onPageLoad().url)

          val result = route(application, request).value

          val view = application.injector.instanceOf[SendYourReportView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(isNilReport)(request, messages(application)).toString
        }
      }

      "must return OK and the correct view for a GET - NilReport" in {

        implicit val reportId: ReportId = ReportId(CRS, 2025, None, "TestfiID", Some(NilReport))

        val ua = emptyUserAnswers.withPage(ReportIdPage, reportId)

        when(mockSessionRepository.get(any())).thenReturn(Future.successful(Some(emptyUserAnswers.withPage(ReportIdPage, reportId))))

        val application = applicationBuilder(maybeUserAnswers = Some(ua)).build()

        running(application) {
          val request = FakeRequest(GET, controllers.manual.routes.SendYourReportController.onPageLoad().url)

          val result = route(application, request).value

          val view = application.injector.instanceOf[SendYourReportView]

          status(result) mustEqual OK
          contentAsString(result) mustEqual view(true)(request, messages(application)).toString
        }
      }

    }

    "onSubmit" - {

      "must save conversationId and redirect when submission succeeds" in {

        val id = ConversationId(conversationId)

        when(mockService.submit(any(), any(), any())(using any(), any())).thenReturn(Future.successful(id))

        when(mockRepository.set(any())(any())).thenReturn(Future.successful(()))

        val application =
          applicationBuilder(maybeUserAnswers = Some(ua))
            .overrides(
              bind[SubmissionService].toInstance(mockService),
              bind[DatabaseConnector].toInstance(mockRepository)
            )
            .build()

        running(application) {

          val request =
            FakeRequest(
              POST,
              controllers.manual.routes.SendYourReportController
                .onSubmit()
                .url
            )

          val result = route(application, request).value

          status(result) mustEqual SEE_OTHER

          redirectLocation(result).value mustEqual
            controllers.routes.ReportSentController
              .onPageLoad()
              .url

          verify(mockService).submit(any(), any(), any())(using any(), any())

          verify(mockRepository).set(
            argThat[UserAnswers] {
              ua =>
                ua.get(ConversationIdPage(reportId)).contains(conversationId)
            }
          )(any())
        }
      }

      "must redirect to JourneyRecoveryController when service submission fails" in {

        when(mockService.submit(any[UserAnswers], any[ReportId], any[String])(using any(), any()))
          .thenReturn(
            Future.failed(new RuntimeException("Submission failed"))
          )

        val application =
          applicationBuilder(maybeUserAnswers = Some(ua))
            .overrides(
              bind[SubmissionService].toInstance(mockService),
              bind[DatabaseConnector].toInstance(mockRepository)
            )
            .build()

        running(application) {

          val request =
            FakeRequest(
              POST,
              controllers.manual.routes.SendYourReportController
                .onSubmit()
                .url
            )

          val result = route(application, request).value

          status(result) mustEqual INTERNAL_SERVER_ERROR

          verify(mockService).submit(any[UserAnswers], any[ReportId], any[String])(using any(), any())

          verify(mockRepository, never()).set(any())(any())
        }
      }
    }

    "getStatus" - {

      "must return OK with ReportSentController URL when ConversationId exists and file status is Accepted" in {

        val id = ConversationId(conversationId)

        val updatedUA = ua
          .setWithReportId(
            ConversationIdPage(reportId),
            id
          )
          .get

        when(mockFileDetailsConnector.getStatus(any[ConversationId]())(using any[HeaderCarrier], any[ExecutionContext]))
          .thenReturn(Future.successful(Some(Accepted)))

        val application =
          applicationBuilder(maybeUserAnswers = Some(updatedUA))
            .overrides(
              bind[FileDetailsConnector].toInstance(mockFileDetailsConnector)
            )
            .build()

        running(application) {

          val request = FakeRequest(
            GET,
            controllers.manual.routes.SendYourReportController.getStatus.url
          )

          val result = route(application, request).value

          status(result) mustEqual OK

          contentAsJson(result) mustEqual Json.obj(
            "url" -> controllers.routes.ReportSentController
              .onPageLoad()
              .url
          )
        }
      }

      "must return OK and return no content when status is Pending" in {
        val id = ConversationId(conversationId)

        val updatedUA = ua
          .setWithReportId(
            ConversationIdPage(reportId),
            id
          )
          .get

        when(mockFileDetailsConnector.getStatus(any[ConversationId]())(using any[HeaderCarrier], any[ExecutionContext]))
          .thenReturn(Future.successful(Some(Pending)))

        val application =
          applicationBuilder(maybeUserAnswers = Some(updatedUA))
            .overrides(
              bind[FileDetailsConnector].toInstance(mockFileDetailsConnector)
            )
            .build()

        running(application) {

          val request = FakeRequest(
            GET,
            controllers.manual.routes.SendYourReportController.getStatus.url
          )

          val result = route(application, request).value

          status(result) mustEqual NO_CONTENT
        }
      }

      "must return OK and return journey recovery when file status is Rejected" in {
        val id = ConversationId(conversationId)

        val updatedUA = ua
          .setWithReportId(
            ConversationIdPage(reportId),
            id
          )
          .get

        when(mockFileDetailsConnector.getStatus(any[ConversationId]())(using any[HeaderCarrier], any[ExecutionContext]))
          .thenReturn(Future.successful(Some(Rejected)))

        val application =
          applicationBuilder(maybeUserAnswers = Some(updatedUA))
            .overrides(
              bind[FileDetailsConnector].toInstance(mockFileDetailsConnector)
            )
            .build()

        running(application) {

          val request = FakeRequest(
            GET,
            controllers.manual.routes.SendYourReportController.getStatus.url
          )

          val result = route(application, request).value

          status(result) mustEqual OK

          contentAsJson(result) mustEqual Json.obj(
            "url" -> controllers.routes.JourneyRecoveryController
              .onPageLoad()
              .url
          )
        }
      }

      "must return OK and return journey recovery when file status is RejectedSdes" in {
        val id = ConversationId(conversationId)

        val updatedUA = ua
          .setWithReportId(
            ConversationIdPage(reportId),
            id
          )
          .get

        when(mockFileDetailsConnector.getStatus(any[ConversationId]())(using any[HeaderCarrier], any[ExecutionContext]))
          .thenReturn(Future.successful(Some(RejectedSDES)))

        val application =
          applicationBuilder(maybeUserAnswers = Some(updatedUA))
            .overrides(
              bind[FileDetailsConnector].toInstance(mockFileDetailsConnector)
            )
            .build()

        running(application) {

          val request = FakeRequest(
            GET,
            controllers.manual.routes.SendYourReportController.getStatus.url
          )

          val result = route(application, request).value

          status(result) mustEqual OK

          contentAsJson(result) mustEqual Json.obj(
            "url" -> controllers.routes.JourneyRecoveryController
              .onPageLoad()
              .url
          )
        }
      }

      "must return OK and return journey recovery when file status is None" in {
        val id = ConversationId(conversationId)

        val updatedUA = ua
          .setWithReportId(
            ConversationIdPage(reportId),
            id
          )
          .get

        when(mockFileDetailsConnector.getStatus(any[ConversationId]())(using any[HeaderCarrier], any[ExecutionContext]))
          .thenReturn(Future.successful(None))

        val application =
          applicationBuilder(maybeUserAnswers = Some(updatedUA))
            .overrides(
              bind[FileDetailsConnector].toInstance(mockFileDetailsConnector)
            )
            .build()

        running(application) {

          val request = FakeRequest(
            GET,
            controllers.manual.routes.SendYourReportController.getStatus.url
          )

          val result = route(application, request).value

          status(result) mustEqual OK

          contentAsJson(result) mustEqual Json.obj(
            "url" -> controllers.routes.JourneyRecoveryController
              .onPageLoad()
              .url
          )
        }
      }

      "must return InternalServerError when ConversationId is missing" in {

        val application = applicationBuilder(maybeUserAnswers = Some(ua)).build()

        running(application) {

          val request = FakeRequest(
            GET,
            controllers.manual.routes.SendYourReportController.getStatus.url
          )

          val result = route(application, request).value

          status(result) mustEqual INTERNAL_SERVER_ERROR
        }
      }

    }
  }

}
