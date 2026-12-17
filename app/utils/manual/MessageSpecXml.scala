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

import java.time.Instant
import scala.xml.*

object MessageSpecXml {

  private val CrsElementPrefix   = "crs"
  private val CrsChildPrefix     = "crs"
  private val FatcaElementPrefix = "ftc"
  private val FatcaChildPrefix   = "sfa"

  def crsMessageSpec(
    sendingCompanyIN: String,
    messageRefId: String,
    messageTypeIndic: Option[String],
    reportingPeriod: String,
    timeStamp: Instant = Instant.now()
  ): Elem =
    messageSpec(
      elementPrefix = CrsElementPrefix,
      childPrefix = CrsChildPrefix,
      sendingCompanyIN = sendingCompanyIN,
      transmittingCountry = "GB",
      receivingCountry = "GB",
      messageType = "CRS",
      messageRefId = messageRefId,
      messageTypeIndic = messageTypeIndic,
      reportingPeriod = reportingPeriod,
      timeStamp = timeStamp
    )

  def fatcaMessageSpec(
    sendingCompanyIN: String,
    messageRefId: String,
    reportingPeriod: String,
    timeStamp: Instant = Instant.now()
  ): Elem =
    messageSpec(
      elementPrefix = FatcaElementPrefix,
      childPrefix = FatcaChildPrefix,
      sendingCompanyIN = sendingCompanyIN,
      transmittingCountry = "GB",
      receivingCountry = "GB",
      messageType = "FATCA",
      messageRefId = messageRefId,
      messageTypeIndic = None,
      reportingPeriod = reportingPeriod,
      timeStamp = timeStamp
    )

  private def messageSpec(
    elementPrefix: String,
    childPrefix: String,
    sendingCompanyIN: String,
    transmittingCountry: String,
    receivingCountry: String,
    messageType: String,
    messageRefId: String,
    messageTypeIndic: Option[String],
    reportingPeriod: String,
    timeStamp: Instant
  ): Elem = {
    val children: Seq[Node] =
      Seq(
        textElement(childPrefix, "SendingCompanyIN", sendingCompanyIN),
        textElement(childPrefix, "TransmittingCountry", transmittingCountry),
        textElement(childPrefix, "ReceivingCountry", receivingCountry),
        textElement(childPrefix, "MessageType", messageType)
      ) ++
        Seq(textElement(childPrefix, "MessageRefId", messageRefId)) ++
        messageTypeIndic.map(textElement(childPrefix, "MessageTypeIndic", _)).toSeq ++
        Seq(
          textElement(childPrefix, "ReportingPeriod", reportingPeriod),
          textElement(childPrefix, "Timestamp", timeStamp.toString)
        )

    Elem(elementPrefix, "MessageSpec", Null, TopScope, minimizeEmpty = false, children*)
  }

  private def textElement(prefix: String, label: String, value: String): Elem =
    Elem(prefix, label, Null, TopScope, minimizeEmpty = false, Text(value))
}
