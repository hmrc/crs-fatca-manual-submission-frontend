/*
 * Copyright 2025 HM Revenue & Customs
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

package models.manual

import play.api.libs.json.{JsString, Reads, Writes}
import play.api.mvc.PathBindable

opaque type MessageRefId = String

object MessageRefId {

  def apply(value: String): MessageRefId = value

  extension (id: MessageRefId) def value: String = id

  given Writes[MessageRefId] = messageRefId => JsString(messageRefId.value)

  given Reads[MessageRefId] = Reads.StringReads.map(MessageRefId.apply)

  given pathBindable: PathBindable[MessageRefId] = new PathBindable[MessageRefId] {
    override def bind(key: String, value: String): Either[String, MessageRefId] =
      implicitly[PathBindable[String]].bind(key, value).map(MessageRefId(_))

    override def unbind(key: String, value: MessageRefId): String =
      value.value
  }
}
