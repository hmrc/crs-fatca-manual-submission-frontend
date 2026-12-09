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

package models.manual.xml

sealed trait XmlReportPayloadError extends Throwable {
  def message: String
  override def getMessage: String = message
}

final case class MissingReportingFI() extends XmlReportPayloadError {
  val message = s"Expected ReportingFi missing"
}

final case class AccountReportsMissingInformation(errorMessage: String) extends XmlReportPayloadError {
  val message = errorMessage
}

final case class AccountReportsEmpty() extends XmlReportPayloadError {
  val message = "There are no account reports"
}

final case class UnexpectedRegimeAndReportType() extends XmlReportPayloadError {
  val message = "Wrong regime and reportType"
}

final case class MissingReportType() extends XmlReportPayloadError {
  val message = s"Expected report type missing"
}

final case class MissingSponsor() extends XmlReportPayloadError {
  val message = s"Expected Sponsor missing"
}
