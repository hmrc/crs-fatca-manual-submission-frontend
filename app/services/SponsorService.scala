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

import cats.syntax.all.*
import models.SubmissionsConstants.FATCA
import models.manual.filercategory.WhatTypeOfFilerIsSponsor
import models.manual.sponsor.Sponsor
import models.manual.{OrgPartyType, TaxResidentInformation}
import models.response.Address
import models.{AddressModel, ReportId, UserAnswers}
import pages.manual.filercategory.WhatTypeOfFilerIsSponsorPage
import pages.manual.sponsor.SponsorPage
import utils.manual.AddressMapping.toUkAddress

import javax.inject.Inject

class SponsorService @Inject() () {

  def getSponsor(userAnswers: UserAnswers, reportId: ReportId): Option[OrgPartyType.Sponsor] =
    reportId.regime match {
      case FATCA =>
        val fileCategory = userAnswers.get(WhatTypeOfFilerIsSponsorPage()(using reportId))
        val sponsor      = userAnswers.get(SponsorPage(reportId))

        (sponsor, fileCategory).mapN {
          (sp, fc) =>
            for {
              name    <- sp.sponsorName
              address <- addressOf(sp)
              taxResidents <- sp.taxResidentCountries.map(
                countries => countries.map(TaxResidentInformation(_))
              )

            } yield OrgPartyType.Sponsor(
              name = name,
              address = address,
              residency = taxResidents,
              reportId = reportId,
              filerCategory = fc
            )
        }.flatten
      case _ => None
    }

  private def addressOf(sponsor: Sponsor): Option[AddressModel] =
    if (sponsor.isSponsorBasedInUK.contains(true)) {
      sponsor.ukAddressForSponsor
        .orElse(sponsor.whatIsAddressForSponsor.map(toUkAddress))
    } else sponsor.addressNonUk
}
