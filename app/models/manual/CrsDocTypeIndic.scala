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

package models.manual

import models.SubmissionsConstants.{CRS701, CRS702}
import models.manual.CrsDocTypeIndic.{OECD0, OECD2, OECD3}

enum CrsDocTypeIndic:

  case OECD0, OECD1, OECD2, OECD3


def getMessageTypeIndic(docTypeIndic: List[CrsDocTypeIndic]) =
  if (docTypeIndic.forall(s=> s == OECD0 | s ==OECD2 | s == OECD3)) {
    CRS702.value
  } else {
    CRS701.value
  }

