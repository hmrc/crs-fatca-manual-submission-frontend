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

import com.google.inject.Inject
import config.FrontendAppConfig
import models.ServiceErrors.Downstream_Error
import models.requests.SubmissionRequest
import models.response.SubmissionResponse
import play.api.Logging
import play.api.http.Status.ACCEPTED
import play.api.libs.json.*
import play.api.libs.ws.writeableOf_JsValue
import uk.gov.hmrc.http.HttpReads.Implicits.*
import uk.gov.hmrc.http.client.HttpClientV2
import uk.gov.hmrc.http.{HeaderCarrier, HttpResponse, StringContextOps}

import scala.concurrent.{ExecutionContext, Future}
import scala.util.{Failure, Success, Try}

class SubmissionConnector @Inject() (client: HttpClientV2, config: FrontendAppConfig)(implicit ec: ExecutionContext) extends Logging {
  private val url = config.crsFatcaReportingBackendUrl

  def submit(request: SubmissionRequest)(using hc: HeaderCarrier): Future[SubmissionResponse] =
    val endPoint = url"$url/crs-fatca-reporting/manual/submit"

    client
      .post(endPoint)
      .withBody(Json.toJson(request))
      .execute[HttpResponse]
      .flatMap {
        response =>
          response.status match {
            case ACCEPTED =>
              Try(response.json.validate[SubmissionResponse]) match {
                case Success(JsSuccess(submissionResponse, _)) =>
                  Future.successful(submissionResponse)

                case Success(JsError(errors)) =>
                  logger.error(s"Invalid JSON returned from submission: $errors")
                  Future.failed(Downstream_Error)

                case Failure(exception) =>
                  logger.error("Unable to parse JSON returned from submission", exception)
                  Future.failed(Downstream_Error)
              }
            case status =>
              logger.error(s"Submission is failed with $status status")
              Future.failed(Downstream_Error)
          }
      }
}
