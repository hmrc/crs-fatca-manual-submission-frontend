package services

import models.manual.filercategory.WhatTypeOfFilerIsSponsor
import models.manual.sponsor.Sponsor
import models.manual.{OrgPartyType, TaxResidentInformation}
import models.response.Address
import models.viewModels.manual.cpso.ControllingOrSubstantialOwner
import models.{AddressModel, ReportId, UkAddress, UserAnswers}
import pages.manual.filercategory.{WhatTypeOfFilerIsSponsorPage, WhatTypeOfFilerPage}
import pages.manual.sponsor.SponsorPage
import utils.manual.AccountReportTransformer.toUkAddress

import javax.inject.Inject
import cats.syntax.all.*
import models.SubmissionsConstants.FATCA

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
    sponsor.ukAddressForSponsor
      .orElse(sponsor.whatIsAddressForSponsor.map(toUkAddress))
      .orElse(sponsor.addressNonUk)

  private def toUkAddress(address: Address): UkAddress =
    UkAddress(
      addressLine1 = address.addressLine1,
      addressLine2 = address.addressLine2,
      city = address.town,
      county = address.addressLine3,
      postcode = address.postCode.getOrElse(""),
      country = address.country.code
    )

}
