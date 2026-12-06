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
import utils.manual.MessageSpecXml

import java.time.Instant
import scala.xml.Elem

class MessageSpecXmlSpec extends SpecBase {

  private val timeStamp = Instant.parse("2025-05-15T09:35:12Z")

  private def childLabels(element: Elem): Seq[String] =
    element.child.collect {
      case child: Elem => child.label
    }.toSeq

  private def childPrefixes(element: Elem): Seq[String] =
    element.child.collect {
      case child: Elem => child.prefix
    }

  private def textOf(element: Elem, label: String): String =
    (element \ label).text

  "MessageSpecXml.crsMessageSpec" - {

    "must build a crs MessageSpec with the children in schema order" in {
      val result = MessageSpecXml.crsMessageSpec("8P7L5M.12345.LE.456", "GB2025CRS-1", "CRS701", "2024-12-31", timeStamp)

      result.prefix mustBe "crs"
      result.label mustBe "MessageSpec"
      childLabels(result) mustBe Seq(
        "SendingCompanyIN",
        "TransmittingCountry",
        "ReceivingCountry",
        "MessageType",
        "MessageRefId",
        "MessageTypeIndic",
        "ReportingPeriod",
        "Timestamp"
      )
      childPrefixes(result) mustBe Seq.fill(8)("crs")
    }

    "must build the child values without any surrounding whitespace" in {
      val result = MessageSpecXml.crsMessageSpec("8P7L5M.12345.LE.456", "GB2025CRS-1", "CRS701", "2024-12-31", timeStamp)

      textOf(result, "SendingCompanyIN") mustBe "8P7L5M.12345.LE.456"
      textOf(result, "TransmittingCountry") mustBe "GB"
      textOf(result, "ReceivingCountry") mustBe "GB"
      textOf(result, "MessageType") mustBe "CRS"
      textOf(result, "MessageRefId") mustBe "GB2025CRS-1"
      textOf(result, "MessageTypeIndic") mustBe "CRS701"
      textOf(result, "ReportingPeriod") mustBe "2024-12-31"
      textOf(result, "Timestamp") mustBe "2025-05-15T09:35:12Z"
    }

  }

  "MessageSpecXml.fatcaMessageSpec" - {

    "must build an ftc MessageSpec with sfa children in schema order" in {
      val result = MessageSpecXml.fatcaMessageSpec("8P7L5M.12345.LE.456", "GB2025FATCA-1", "2024-12-31", timeStamp)

      result.prefix mustBe "ftc"
      result.label mustBe "MessageSpec"
      childLabels(result) mustBe Seq(
        "SendingCompanyIN",
        "TransmittingCountry",
        "ReceivingCountry",
        "MessageType",
        "MessageRefId",
        "ReportingPeriod",
        "Timestamp"
      )
      childPrefixes(result) mustBe Seq.fill(7)("sfa")
    }

    "must use the reporting period it is given, not a literal" in {
      val result = MessageSpecXml.fatcaMessageSpec("8P7L5M.12345.LE.456", "GB2025FATCA-1", "2024-12-31", timeStamp)

      textOf(result, "ReportingPeriod") mustBe "2024-12-31"
      textOf(result, "MessageType") mustBe "FATCA"
      textOf(result, "ReceivingCountry") mustBe "GB"
      textOf(result, "Timestamp") mustBe "2025-05-15T09:35:12Z"
    }

    "must never emit MessageTypeIndic, which FATCA does not define" in {
      val result = MessageSpecXml.fatcaMessageSpec("8P7L5M.12345.LE.456", "GB2025FATCA-1", "2024-12-31", timeStamp)

      childLabels(result) must not contain "MessageTypeIndic"
    }

  }
}
