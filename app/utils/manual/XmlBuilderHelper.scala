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
