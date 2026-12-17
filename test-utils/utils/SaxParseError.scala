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

package utils

import play.api.libs.json.{Json, OFormat}
import cats.syntax.option._

sealed trait ExtractError
case class SchemaValidationErrors(errors: List[SaxParseError]) extends ExtractError
case class FileStructureErrors(errors: List[SaxFileError]) extends ExtractError

case class SaxParseError(lineNumber: Int, errorMessage: String, errorCode: Option[String])
case class SaxFileError(lineNumber: Int, errorMessage: String, errorCode: Option[String])

object SaxParseError {
  implicit val format: OFormat[SaxParseError] = Json.format[SaxParseError]

  def extractErrorCode(message: String): Option[String] = message.takeWhile(_ != ':').trim.some.filter(_.nonEmpty)
}
