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

package models.manual.sponsor

import models.response.{Address, Country}
import models.{AddressNonUk, UkAddress}
import play.api.libs.json.{Json, OFormat}

case class Sponsor(
  haveSponsor: Option[Boolean],
  sponsorName: Option[String],
  whatIsGIINForSponsor: Option[String],
  isSponsorBasedInUK: Option[Boolean],
  ukAddressForSponsor: Option[UkAddress], // manual
  whatIsAddressForSponsor: Option[Address], // multiple select
  addressNonUk: Option[AddressNonUk],
  taxResidentCountries: Option[Seq[Country]]
)

object Sponsor {
  implicit val format: OFormat[Sponsor] = Json.format
}
