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

package utils

import base.SpecBase
import java.nio.charset.StandardCharsets

import java.util.UUID

class DocRefIdGeneratorSpec extends SpecBase {
  val input                      = "my-custom-string"
  val uuid                       = UUID.nameUUIDFromBytes(input.getBytes(StandardCharsets.UTF_8))
  val generateUuid: () => String = () => uuid.toString

  "CRS" - {
    val messageRefId = "GB2025GB-ABC1234567890-A123BCDEF45678"

    "create a document Ref from message ref id" in {
      val expected = "ade35956894d3e97b6b817af2ca08fe6"

      val result = DocRefIdGenerator.crs(messageRefId, generateUuid)
      println(result)
      result mustBe s"GB2025GB-ABC1234567890-A123BCDEF45678-ade35956894d3e97b6b817af2ca08fe6"
    }
  }

  "FATCA" - {
    val messageRefId = "GB2025GB-ABC1234567890-A123BCDEF45678"
    "create a doc ref id" in {
      val expected = "ade35956894d3e97b6b817af2ca08fe6".take(24)

      val result = DocRefIdGenerator.fatca(reportId, messageRefId, generateUuid)
      result mustBe s"2025-TestfiID-GB2025GB-ABC1234567890-A123BCDEF45678ade35956894d3e97b6b817af"
    }
  }
}
