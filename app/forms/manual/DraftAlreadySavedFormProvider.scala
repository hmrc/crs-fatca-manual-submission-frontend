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

package forms.manual

import javax.inject.Inject
import forms.mappings.Mappings
import models.SubmissionsConstants.RegimeType
import play.api.data.Form

class DraftAlreadySavedFormProvider @Inject() extends Mappings {

  def apply(regimeType: RegimeType, reportingPeriod: Int): Form[Boolean] =
    Form(
      "value" -> boolean("draftAlreadySaved.error.required", args = Seq(regimeType.toString, reportingPeriod.toString))
    )
}
