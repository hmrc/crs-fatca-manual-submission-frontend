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

import connectors.{AddressLookupConnector, DatabaseConnector}
import models.{ReportId, UserAnswers}
import models.response.{Address, AddressLookup}
import pages.QuestionPage
import play.api.data.Form
import play.api.mvc.{Call, Result}
import play.api.mvc.Results.{BadRequest, Ok, Redirect}
import play.twirl.api.Html
import uk.gov.hmrc.govukfrontend.views.Aliases.Text
import uk.gov.hmrc.govukfrontend.views.viewmodels.radios.RadioItem
import uk.gov.hmrc.http.HeaderCarrier

import javax.inject.Inject
import scala.concurrent.{ExecutionContext, Future}

class AddressPickerService @Inject() (connector: AddressLookupConnector, repository: DatabaseConnector)(implicit ec: ExecutionContext) {

  def savePostcode(
    answers: UserAnswers,
    postcodePage: QuestionPage[String],
    lookupPage: QuestionPage[Seq[AddressLookup]],
    postcode: String
  )(implicit hc: HeaderCarrier, reportId: ReportId): Future[Option[UserAnswers]] =
    previewByPostCode(postcode.toUpperCase).flatMap {
      case Seq() => Future.successful(None)
      case matches =>
        for {
          answersJustPostcode   <- Future.fromTry(answers.setWithReportId(postcodePage, postcode))
          answersWithLookupData <- Future.fromTry(answersJustPostcode.setWithReportId(lookupPage, matches))
          _                     <- repository.set(if (matches.size == 1) answersWithLookupData else answersJustPostcode)
        } yield Some(answersWithLookupData)
    }

  private def addressesForPicker(answers: UserAnswers, postcode: QuestionPage[String], lookup: QuestionPage[Seq[AddressLookup]])(implicit
    hc: HeaderCarrier
  ): Future[Seq[AddressLookup]] =
    answers.get(postcode) match {
      case Some(value) => findByPostCode(value.toUpperCase)
      case None        => Future.successful(answers.get(lookup).getOrElse(Seq.empty))
    }

  def show(answers: UserAnswers,
           postcode: QuestionPage[String],
           lookup: QuestionPage[Seq[AddressLookup]],
           selectedAddressPage: QuestionPage[Address],
           form: Form[String]
  )(
    selectAddressView: (Form[String], Seq[RadioItem]) => Html
  )(implicit hc: HeaderCarrier): Future[Result] =
    addressesForPicker(answers, postcode, lookup).map {
      case Seq() => Redirect(controllers.routes.JourneyRecoveryController.onPageLoad())
      case addresses =>
        val addressesByLabel = addresses.groupBy(_.format)
        def radioValue(addressLookup: AddressLookup): String =
          if (addressesByLabel(addressLookup.format).size == 1) addressLookup.format else radioValueWithUprn(addressLookup)
        val radioItems = addresses.map(
          addressLookup => RadioItem(content = Text(addressLookup.formatRadios), value = Some(radioValue(addressLookup)))
        )
        if (form.hasErrors) BadRequest(selectAddressView(form, radioItems))
        else {
          val preparedForm = addresses
            .find(
              addressLookup => answers.get(selectedAddressPage).exists(addressLookup.toAddress.contains)
            )
            .fold(form)(
              addressLookup => form.fill(radioValue(addressLookup))
            )
          Ok(selectAddressView(preparedForm, radioItems))
        }
    }

  def submit(answers: UserAnswers,
             postcodePage: QuestionPage[String],
             lookup: QuestionPage[Seq[AddressLookup]],
             selectedAddressPage: QuestionPage[Address],
             form: Form[String]
  )(
    selectAddressView: (Form[String], Seq[RadioItem]) => Html,
    next: UserAnswers => Call
  )(implicit hc: HeaderCarrier, reportId: ReportId): Future[Result] =
    form.fold(
      errors => show(answers, postcodePage, lookup, selectedAddressPage, errors)(selectAddressView),
      value => {
        val matchedLookupRecord = answers.get(postcodePage) match {
          case Some(postcode) => selectedByPostCode(postcode.toUpperCase, value)
          case None =>
            Future.successful(
              answers
                .get(lookup)
                .flatMap(
                  addresses => findSelectedAddress(addresses.iterator, value)
                )
            )
        }
        matchedLookupRecord.map(_.flatMap(_.toAddress)).flatMap {
          case Some(address) =>
            for {
              answersWithoutLookup <- Future.fromTry(answers.remove(lookup))
              updatedAnswers       <- Future.fromTry(answersWithoutLookup.setWithReportId(selectedAddressPage, address))
              _                    <- repository.set(updatedAnswers)
            } yield Redirect(next(updatedAnswers))
          case None => Future.successful(Redirect(controllers.routes.JourneyRecoveryController.onPageLoad()))
        }
      }
    )

  private def radioValueWithUprn(address: AddressLookup): String = s"${address.uprn}|${address.format}"

  private def findSelectedAddress(addresses: Iterator[AddressLookup], value: String): Option[AddressLookup] =
    addresses
      .filter(
        address => address.format == value || radioValueWithUprn(address) == value
      )
      .distinct
      .take(2)
      .toList match {
      case address :: Nil => Some(address)
      case _              => None
    }

  private def previewByPostCode(postCode: String)(implicit hc: HeaderCarrier): Future[Seq[AddressLookup]] =
    connector.lookup(postCode)(_.take(2).toList)

  private def findByPostCode(postCode: String)(implicit hc: HeaderCarrier): Future[Seq[AddressLookup]] =
    connector.lookup(postCode)(_.toVector.sorted)

  private def selectedByPostCode(postCode: String, value: String)(implicit hc: HeaderCarrier): Future[Option[AddressLookup]] =
    connector.lookup(postCode)(findSelectedAddress(_, value))

}
