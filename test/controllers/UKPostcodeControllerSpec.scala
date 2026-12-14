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
import connectors.{AddressLookupConnector, DatabaseConnector}
import forms.manual.sponsor.UKPostcodeFormProvider
import models.SubmissionsConstants.CRS
import models.response.{AddressLookup, Country}
import models.{NormalMode, ReportId, UserAnswers}
import navigation.{FakeManualSubmissionNavigator, ManualSubmissionNavigator}
import org.mockito.ArgumentMatchers.any
import org.mockito.ArgumentCaptor
import org.mockito.Mockito.{verify, when}
import org.scalatestplus.mockito.MockitoSugar
import pages.ReportIdPage
import pages.manual.sponsor.{AddressLookupPage, SponsorNamePage, UKPostcodePage}
import play.api.data.FormError
import play.api.inject.bind
import play.api.mvc.Call
import play.api.test.FakeRequest
import play.api.test.Helpers.*
import views.html.manual.sponsor.UKPostcodeView

import scala.concurrent.Future

class UKPostcodeControllerSpec extends SpecBase with MockitoSugar {

  private def stubLookup(connector: AddressLookupConnector, addresses: Seq[AddressLookup]): Unit = {
    when(connector.lookup[Any](any())(any())(any(), any())).thenAnswer {
      (invocation: org.mockito.invocation.InvocationOnMock) =>
        val read = invocation.getArgument[Iterator[AddressLookup] => Any](1)
        Future.successful(read(addresses.iterator))
    }
    ()
  }

  def onwardRoute = Call("GET", "/foo")

  val formProvider = new UKPostcodeFormProvider()
  val form         = formProvider()
  val testPostcode = "ZZ1 1ZZ"
  val fieldName    = "value"

  lazy val uKPostcodeRoute = controllers.manual.sponsor.routes.UKPostcodeController.onPageLoad(NormalMode).url

  "UKPostcode Controller" - {

    implicit val reportId: ReportId = ReportId(CRS, 2025, None, "TestfiID")
    val sponsorName                 = "Test Sponsor Name"
    val ua = emptyUserAnswers
      .withPage(ReportIdPage, reportId)
      .withPage(SponsorNamePage(), sponsorName)

    "must return OK and the correct view for a GET" in {

      val application = applicationBuilder(maybeUserAnswers = Some(ua)).build()

      running(application) {
        val request = FakeRequest(GET, uKPostcodeRoute)

        val result = route(application, request).value

        val view = application.injector.instanceOf[UKPostcodeView]

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(form, NormalMode, sponsorName)(request, messages(application)).toString
      }
    }

    "must populate the view correctly on a GET when the question has previously been answered" in {

      val userAnswers = ua.set(UKPostcodePage(), testPostcode).success.value

      val application = applicationBuilder(maybeUserAnswers = Some(userAnswers)).build()

      running(application) {
        val request = FakeRequest(GET, uKPostcodeRoute)

        val view = application.injector.instanceOf[UKPostcodeView]

        val result = route(application, request).value

        status(result) mustEqual OK
        contentAsString(result) mustEqual view(form.fill(testPostcode), NormalMode, sponsorName)(request, messages(application)).toString
      }
    }

    "must show error page when valid data is submitted & connector response no address" in {

      val mockSessionRepository = mock[DatabaseConnector]
      val mockConnector         = mock[AddressLookupConnector]

      when(mockSessionRepository.set(any())(any())) thenReturn Future.successful(())
      stubLookup(mockConnector, Seq())

      val application =
        applicationBuilder(maybeUserAnswers = Some(ua))
          .overrides(
            bind[ManualSubmissionNavigator].toInstance(new FakeManualSubmissionNavigator(onwardRoute)),
            bind[AddressLookupConnector].toInstance(mockConnector),
            bind[DatabaseConnector].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, uKPostcodeRoute)
            .withFormUrlEncodedBody((fieldName, testPostcode))

        val boundForm = form
          .bind(Map(fieldName -> testPostcode))
          .withError(FormError(fieldName, "No addresses found — enter a different postcode or enter the address manually"))

        val view = application.injector.instanceOf[UKPostcodeView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(boundForm, NormalMode, sponsorName)(request, messages(application)).toString
      }
    }

    "must redirect to the next page when valid data is submitted & connector response with address" in {

      val mockSessionRepository = mock[DatabaseConnector]
      val mockConnector         = mock[AddressLookupConnector]
      val addressLookup =
        AddressLookup(990091234514L, Some("2 Other place"), None, Some("Some District"), None, "Town", Some("County"), "postcode", Some(Country.GB))

      when(mockSessionRepository.set(any())(any())) thenReturn Future.successful(())
      stubLookup(mockConnector, Seq(addressLookup))

      val application =
        applicationBuilder(maybeUserAnswers = Some(ua))
          .overrides(
            bind[ManualSubmissionNavigator].toInstance(new FakeManualSubmissionNavigator(onwardRoute)),
            bind[AddressLookupConnector].toInstance(mockConnector),
            bind[DatabaseConnector].toInstance(mockSessionRepository)
          )
          .build()

      running(application) {
        val request =
          FakeRequest(POST, uKPostcodeRoute)
            .withFormUrlEncodedBody((fieldName, testPostcode))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual onwardRoute.url
      }
    }

    "must open the picker and save only the postcode when several addresses match" in {
      val repository = mock[DatabaseConnector]
      val connector  = mock[AddressLookupConnector]
      val first      = AddressLookup(1L, Some("1 High Street"), None, None, None, "Town", None, testPostcode, Some(Country.GB))
      val second     = first.copy(uprn = 2L, addressLine1 = Some("2 High Street"))
      val previous   = ua.set(AddressLookupPage(), Seq(first, second)).success.value
      when(repository.set(any())(any())).thenReturn(Future.successful(()))
      stubLookup(connector, Seq(first, second))

      val application = applicationBuilder(maybeUserAnswers = Some(previous))
        .overrides(bind[AddressLookupConnector].toInstance(connector), bind[DatabaseConnector].toInstance(repository))
        .build()

      running(application) {
        val request = FakeRequest(POST, uKPostcodeRoute).withFormUrlEncodedBody(fieldName -> testPostcode)
        val result  = route(application, request).value
        redirectLocation(result).value mustEqual controllers.manual.sponsor.routes.WhatIsAddressForSponsorController.onPageLoad(NormalMode).url
        val written = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(repository).set(written.capture())(any())
        written.getValue.get(UKPostcodePage()) mustBe Some(testPostcode)
        written.getValue.get(AddressLookupPage()) mustBe None
      }
    }

    "must render every option for a saved postcode and persist the last selection" in {
      val first      = AddressLookup(1L, Some("1 High Street"), None, None, None, "Town", None, testPostcode, Some(Country.GB))
      val last       = first.copy(uprn = 2L)
      val value      = s"${last.uprn}|${last.format}"
      val connector  = mock[AddressLookupConnector]
      val repository = mock[DatabaseConnector]
      stubLookup(connector, Seq(first, last))
      when(repository.set(any())(any())).thenReturn(Future.successful(()))
      val application = applicationBuilder(Some(ua.withPage(UKPostcodePage(), testPostcode)))
        .overrides(bind[AddressLookupConnector].toInstance(connector), bind[DatabaseConnector].toInstance(repository))
        .build()

      running(application) {
        val url  = controllers.manual.sponsor.routes.WhatIsAddressForSponsorController.onPageLoad(NormalMode).url
        val html = contentAsString(route(application, FakeRequest(GET, url)).value)
        html must include(s"${first.uprn}|${first.format}")
        html must include(value)
        val result = route(application, FakeRequest(POST, url).withFormUrlEncodedBody("value" -> value)).value
        status(result) mustEqual SEE_OTHER
        val written = ArgumentCaptor.forClass(classOf[UserAnswers])
        verify(repository).set(written.capture())(any())
        written.getValue.get(pages.manual.sponsor.WhatIsAddressForSponsorPage()) mustEqual last.toAddress
        written.getValue.get(AddressLookupPage()) mustBe None
      }
    }

    "must return a Bad Request and errors when invalid data is submitted" in {

      val application = applicationBuilder(maybeUserAnswers = Some(ua)).build()

      running(application) {
        val request =
          FakeRequest(POST, uKPostcodeRoute)
            .withFormUrlEncodedBody(("value", ""))

        val boundForm = form.bind(Map("value" -> ""))

        val view = application.injector.instanceOf[UKPostcodeView]

        val result = route(application, request).value

        status(result) mustEqual BAD_REQUEST
        contentAsString(result) mustEqual view(boundForm, NormalMode, sponsorName)(request, messages(application)).toString
      }
    }

    "must redirect to Journey Recovery for a GET if no existing data is found" in {

      val application = applicationBuilder(maybeUserAnswers = None).build()

      running(application) {
        val request = FakeRequest(GET, uKPostcodeRoute)

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }

    "must redirect to Journey Recovery for a POST if no existing data is found" in {

      val application = applicationBuilder(maybeUserAnswers = None).build()

      running(application) {
        val request =
          FakeRequest(POST, uKPostcodeRoute)
            .withFormUrlEncodedBody(("value", "answer"))

        val result = route(application, request).value

        status(result) mustEqual SEE_OTHER
        redirectLocation(result).value mustEqual routes.JourneyRecoveryController.onPageLoad().url
      }
    }
  }
}
