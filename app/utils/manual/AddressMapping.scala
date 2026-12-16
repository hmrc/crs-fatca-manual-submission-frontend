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

package utils.manual

import models.UkAddress
import models.response.Address

object AddressMapping {

  def toUkAddress(address: Address): UkAddress =
    UkAddress(
      addressLine1 = address.addressLine1,
      addressLine2 = address.addressLine2,
      city = address.town,
      county = address.addressLine3,
      postcode = address.postCode.getOrElse(""),
      country = address.country.code
    )
}
