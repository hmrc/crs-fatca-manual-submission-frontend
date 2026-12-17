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

package controllers

import base.SpecBase
import connectors.{DatabaseConnector, FileDetailsConnector}
import models.ReportId
import models.SubmissionsConstants.CRS
import models.manual.ConversationId
import pages.ReportIdPage
import pages.manual.ConversationIdPage
import play.api.inject.bind
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import services.{ConfirmationEmailRecipientsService, ViewFIService}
import viewmodels.manual.ReportSentViewModel
import views.html.ReportSentView

class ReportSentControllerSpec extends SpecBase {
  val mockFDC: FileDetailsConnector                = mock[FileDetailsConnector]
  val mockCERS: ConfirmationEmailRecipientsService = mock[ConfirmationEmailRecipientsService]
  val mockVFIS: ViewFIService                      = mock[ViewFIService]
  val mockDBC: DatabaseConnector                   = mock[DatabaseConnector] // needed??

  "ReportSent Controller" - {
    val repId = ReportId(CRS, 2025, None, "testFiID")
    val ua = emptyUserAnswers
      .withPage(ReportIdPage, repId)
      .withPage(ConversationIdPage(repId), ConversationId("someConvId"))

    "must return OK and the correct view for a GET" in { // TODO fix spec mocks

      val summaryList = ReportSentViewModel.getSummaryRows(fiDetail, testFileDetails)
      val application = applicationBuilder(maybeUserAnswers = Some(ua))
        .overrides(
          bind[DatabaseConnector].toInstance(mockDBC),
          bind[FileDetailsConnector]
            .toInstance(mockFDC),
          bind[ConfirmationEmailRecipientsService]
            .toInstance(
              mockCERS
            ),
          bind[ViewFIService]
            .toInstance(mockVFIS)
        )
        .build()

      running(application) {

        val request = FakeRequest(GET, routes.ReportSentController.onPageLoad().url)

        val result = route(application, request).value
        val view   = application.injector.instanceOf[ReportSentView]
        status(result) mustEqual OK
        contentAsString(result) mustEqual view(
          summaryList,
          "emailContent",
          showElectionsContent = testFileDetails.electionSubmitted.get,
          reportingYear = testFileDetails.reportingPeriod.getYear,
          fiId = fiDetail.FIID,
          fiName = fiDetail.FIName
        )(request, messages(application)).toString
      }
    }
  }
}
