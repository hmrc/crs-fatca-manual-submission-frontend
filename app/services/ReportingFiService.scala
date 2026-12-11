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

import com.google.inject.Inject
import models.SubmissionsConstants.CRS
import models.manual.OrgPartyType.{ReportingFI, ReportingFIWithFiler}
import models.manual.filercategory.WhatTypeOfFiler
import models.manual.TaxResidentInformation
import models.response.{AddressDetails, Country, FIDetail}
import models.{AddressModel, AddressNonUk, ReportId, UserAnswers}
import pages.manual.filercategory.WhatTypeOfFilerPage
import pages.manual.sponsor.HaveSponsorPage

class ReportingFiService @Inject() () {

  def getReportingFi(fiDetail: FIDetail, userAnswers: UserAnswers, reportId: ReportId): Option[ReportingFI | ReportingFIWithFiler] =
    reportId.regime match {
      case CRS =>
        toReportingFI(fiDetail, reportId)
      case _ =>
        userAnswers.get(HaveSponsorPage()(using reportId)) match {
          case Some(true) => toReportingFI(fiDetail, reportId)
          case Some(false) | None =>
            userAnswers.get(WhatTypeOfFilerPage()(using reportId)) match {
              case Some(filerType) =>
                Some(
                  ReportingFIWithFiler(
                    fiDetail.FIName,
                    toAddress(fiDetail.AddressDetails),
                    toTaxResidentInformation(fiDetail),
                    reportId,
                    filerType
                  )
                )
              case None => None
            }
        }
    }

  private def toTaxResidentInformation(fiDetail: FIDetail): Seq[TaxResidentInformation] =
    fiDetail.TINDetails
      .map(
        _.map(
          tinDetails => TaxResidentInformation(Country(tinDetails.IssuedBy, ""), taxIdentifierNumber = Some(tinDetails.TIN))
        )
      )
      .getOrElse(Seq.empty)

  private def toAddress(addressDetails: AddressDetails): AddressModel =
    AddressNonUk(
      addressDetails.AddressLine1,
      addressDetails.AddressLine2,
      addressDetails.AddressLine3.getOrElse(""),
      addressDetails.AddressLine4,
      postcode = addressDetails.PostalCode,
      country = addressDetails.CountryCode.getOrElse("")
    )

  private def toReportingFI(fiDetail: FIDetail, reportId: ReportId): Option[ReportingFI] =
    Some(ReportingFI(fiDetail.FIName, toAddress(fiDetail.AddressDetails), toTaxResidentInformation(fiDetail), reportId))

}
