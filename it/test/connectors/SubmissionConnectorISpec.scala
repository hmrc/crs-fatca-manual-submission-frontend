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

package connectors

import models.ServiceErrors.Downstream_Error
import models.manual.{ConversationId, MessageRefId}
import models.requests.CRSReportType.NewInformation
import models.requests.MessageType.CRS
import models.requests.{CRSReportType, SubmissionRequest}
import models.response.SubmissionResponse
import org.scalatest.matchers.must.Matchers.{must, mustBe}
import play.api.http.Status.*
import play.api.libs.json.Json
import utils.ISpecBase

import java.time.LocalDate
import scala.concurrent.{Await, Future}
import scala.concurrent.duration.DurationInt

class SubmissionConnectorISpec extends ISpecBase {

  lazy val connector: SubmissionConnector = app.injector.instanceOf[SubmissionConnector]

  "SubmissionConnector" - {

    "submit" - {

      val manualSubmit = "/crs-fatca-reporting/manual/submit"

      val request = SubmissionRequest(
        messageRefId = MessageRefId("testRefId"),
        reportingEntityName = None,
        reportingPeriod = LocalDate.of(2025,1,1),
        messageType = CRS, reportType = NewInformation,
        sendingCompanyIn = "TestFIID", payload = "<testxml />"
      )

      val response = SubmissionResponse(conversationId = ConversationId("TestConversationId"))

      "should return the SubmissionResponse when Backend returns a successful response" in {
        stubPostResponse(
          manualSubmit,
          ACCEPTED,
          Json.toJson(response).toString()
        )

        val result = Await.result(connector.submit(request), 2.seconds)

        result mustBe response
      }

      "should return the Future failure when Backend any invalid json" in {
        val invalidJson = Json.obj(
          "invalidField" -> "test"
        )
        stubPostResponse(
          manualSubmit,
          ACCEPTED,
          invalidJson.toString
        )

        val result: Future[SubmissionResponse] = connector.submit(request)

        val exception = result.failed.futureValue

        exception mustBe Downstream_Error
      }

      "should return the Future failure when Backend returns invalid content" in {
        val malformedJson = """{"conversationId": """

        stubPostResponse(
          manualSubmit,
          ACCEPTED,
          malformedJson
        )

        val result: Future[SubmissionResponse] = connector.submit(request)

        val exception = result.failed.futureValue

        exception mustBe Downstream_Error
      }


      "should return the Future failure when Backend any other response status" in {
        stubPostResponse(
          manualSubmit,
          INTERNAL_SERVER_ERROR
        )

        val result: Future[SubmissionResponse] = connector.submit(request)

        val exception = result.failed.futureValue

        exception mustBe Downstream_Error
      }

    }
  }
}