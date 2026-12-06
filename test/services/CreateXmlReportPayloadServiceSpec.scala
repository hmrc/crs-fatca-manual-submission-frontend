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

package services

import base.SpecBase

class CreateXmlReportPayloadServiceSpec extends SpecBase {
  val mockViewFiService                   = mock[ViewFIService]
  val mockReportingFiService              = mock[ReportingFiService]
  val mockSponsorService                  = mock[SponsorService]
  val mockAccountReportTransformerService = mock[AccountReportTransformerService]

  "createXmlReportPayload" - {
    "CRS" - {
      "Return expected request payload for a CRS nil report" in {}
      "Return expected request payload for a CRS new report" in {}
    }

    "FATCA" - {
      "Return expected request payload for a FATCA nil report  a sponsor" in {}
      "Return expected request payload for a FATCA nil report without a sponsor" in {}
      "Return expected request payload for a FATCA new report a sponsor" in {}
      "Return expected request payload for a FATCA new report without a sponsor" in {}
    }

  }
}
