/*
 * Copyright 2023 HM Revenue & Customs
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

import config.FrontendAppConfig
import models.ServiceErrors.{AddressLookup_Error, Other_Error}
import models.SubmissionsConstants.CRFA
import models.requests.LookupAddressByPostcode
import models.response.AddressLookup
import play.api.Logging
import play.api.http.Status.OK
import play.api.libs.json.{JsArray, Json}
import play.api.libs.ws.writeableOf_JsValue
import uk.gov.hmrc.http.*
import uk.gov.hmrc.http.HttpReads.Implicits.readRaw
import uk.gov.hmrc.http.client.HttpClientV2

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class AddressLookupConnector @Inject() (http: HttpClientV2, config: FrontendAppConfig) extends Logging {

  def lookup[A](postCode: String)(read: Iterator[AddressLookup] => A)(implicit hc: HeaderCarrier, ec: ExecutionContext): Future[A] =
    http
      .post(url"${config.addressLookUpUrl}")
      .setHeader("X-Hmrc-Origin" -> CRFA.toString)
      .withBody(Json.toJson(LookupAddressByPostcode(postCode, None)))
      .execute[HttpResponse]
      .flatMap {
        response =>
          response.status match {
            case OK =>
              val addresses = response.json
                .as[JsArray]
                .value
                .iterator
                .map(_.as[AddressLookup])
                .filter(
                  address => address.addressLine1.nonEmpty || address.addressLine2.nonEmpty
                )
              Future.successful(read(addresses))
            case status =>
              logger.error(s"Address lookup failed with status $status")
              Future.failed(AddressLookup_Error)
          }
      }
      .recoverWith {
        case AddressLookup_Error =>
          Future.failed(AddressLookup_Error)

        case e: Exception =>
          logger.error("Unable to read address lookup response", e)
          Future.failed(AddressLookup_Error)
      }
}
