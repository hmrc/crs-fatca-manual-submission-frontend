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

package models

case class DocSpec(
                    docTypeIndic: DocTypeIndic,
                    docRefId: String,
                    corrMessageRefId: Option[String] = None,
                    corrDocRefId: Option[String] = None
                  )
sealed trait DocTypeIndic {
  def xmlValue: String
}

object DocTypeIndic {

  case object CRS_NEW_INFORMATION extends DocTypeIndic { val xmlValue = "OECD1" }

  case object FATCA_NEW_INFORMATION extends DocTypeIndic { val xmlValue = "FATCA1" }

}


