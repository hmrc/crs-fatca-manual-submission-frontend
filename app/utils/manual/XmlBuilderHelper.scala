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
import scala.xml.NodeSeq

object XmlBuilderHelper {

  def crsMessageSpec(sendingCompanyIN: String,
                     messageRefId: String,
                     messageTypeIndic: String,
                     reportingPeriod: String,
                     timeStamp: Instant = Instant.now()
  ): NodeSeq =
    <crs:MessageSpec>
          <crs:SendingCompanyIN>{sendingCompanyIN}</crs:SendingCompanyIN>
          <crs:TransmittingCountry>GB</crs:TransmittingCountry>
          <crs:ReceivingCountry>GB</crs:ReceivingCountry>
          <crs:MessageType>CRS</crs:MessageType>
          <crs:MessageRefId>{messageRefId}</crs:MessageRefId>
          <crs:MessageTypeIndic>{messageTypeIndic}</crs:MessageTypeIndic>
          <crs:ReportingPeriod>{reportingPeriod}</crs:ReportingPeriod>
          <crs:Timestamp>{timeStamp.toString}</crs:Timestamp>
        </crs:MessageSpec>

  def fatcaMessageSpec(sendingCompanyIN: String, messageRefId: String, reportingPeriod: String, timeStamp: Instant = Instant.now()): NodeSeq =
    <ftc:MessageSpec>
      <sfa:SendingCompanyIN>{sendingCompanyIN}</sfa:SendingCompanyIN>
      <sfa:TransmittingCountry>GB</sfa:TransmittingCountry>
      <sfa:ReceivingCountry>US</sfa:ReceivingCountry>
      <sfa:MessageType>FATCA</sfa:MessageType>
      <sfa:MessageRefId>{messageRefId}</sfa:MessageRefId>
      <sfa:ReportingPeriod>reportingPeriod</sfa:ReportingPeriod>
      <sfa:Timestamp>{timeStamp.toString}</sfa:Timestamp>
    </ftc:MessageSpec>

}
