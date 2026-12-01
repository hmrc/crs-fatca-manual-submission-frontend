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

package models.manual.account.report

import models.{AccountBalance, NumberType, ReportId}
import models.SubmissionsConstants.CRS
import models.manual.AccountType.{CrsAccount, FatcaAccount}
import models.manual.account.{AccountNumber, AccountPayment}
import models.manual.{AccountType, IndividualType, OrgPartyType, Payment}
import models.viewModels.Account

sealed trait MappingError
case class MissingField(field: String) extends MappingError

case class AccountReportForMarshaller(account: AccountType,
                                      individualAccountHolders: Seq[IndividualType] = Seq.empty,
                                      orgAccountHolders: Seq[OrgPartyType] = Seq.empty,
                                      individualCpsos: Seq[IndividualType] = Seq.empty,
                                      orgCpsos: Seq[OrgPartyType] = Seq.empty
)

object AccountReportTransformer {

  def transformAccountReport(accountReport: AccountReport, reportId: ReportId) = {}

  private def transformToAccountType(account: Account, reportId: ReportId): Either[MappingError, AccountType] =
    reportId.regime match {
      case CRS =>
        toCrsAccount(account)
      case _ =>
        toFatcaAccount(account)
    }

  private def isAccountPaymentComplete(payments: Seq[AccountPayment]): Boolean =
    payments.forall(_.accountPaymentsAmount.isDefined)

  private def toFatcaAccount(account: Account): Either[MappingError, AccountType] =
    for {
      haveAccNumber <- account.haveNumber.toRight(MissingField("Missing haveNumber"))
      accountIdentifier <-
        if (haveAccNumber) account.whatIsAccountNumber.toRight(MissingField("Missing whatIsAccountNumber"))
        else account.identifier.toRight(MissingField("Missing identifier"))
      whatWasTheAccountBalance <- account.whatWasTheAccountBalance.toRight(MissingField("Missing whatWasTheAccountBalance"))
      isClosed                 <- account.accountClosed.toRight(MissingField("Missing isClosed"))
      havePayments             <- account.havePayments.toRight(MissingField("Missing havePayments"))
      accountPayments <-
        if (havePayments) account.accountPayments.toRight(MissingField("accountPayments missing"))
        else Some(List.empty).toRight(MissingField("accountPayments missing"))
    } yield FatcaAccount(
      numberType = account.numberType,
      accountIdentifier = AccountNumber(accountIdentifier),
      balance = whatWasTheAccountBalance,
      isClosed = isClosed,
      payments = if (havePayments && isAccountPaymentComplete(accountPayments)) {
        accountPayments
          .map(
            p => Payment(p.paymentType, p.accountPaymentsAmount.get)
          )
          .toList
      } else List.empty
    )

  private def toCrsAccount(account: Account): Either[MappingError, AccountType] =
    for {
      isUndocumented           <- account.isUndocumentedAccount.toRight(MissingField("Missing isUndocumented"))
      isDormant                <- account.isDormantAccount.toRight(MissingField("Missing isDormant"))
      isClosed                 <- account.accountClosed.toRight(MissingField("Missing isClosed"))
      accountType              <- account.whatAccountType.toRight(MissingField("Missing accountType"))
      wasAccountOpen           <- account.wasAccountOpen.toRight(MissingField("Missing wasAccountOpen"))
      whatWasTheAccountBalance <- account.whatWasTheAccountBalance.toRight(MissingField("Missing whatWasTheAccountBalance"))
      haveAccNumber            <- account.haveNumber.toRight(MissingField("Missing haveNumber"))
      accountIdentifier <-
        if (haveAccNumber) account.whatIsAccountNumber.toRight(MissingField("Missing whatIsAccountNumber"))
        else account.identifier.toRight(MissingField("Missing identifier"))
      havePayments <- account.havePayments.toRight(MissingField("Missing havePayments"))
      accountPayments <-
        if (havePayments) account.accountPayments.toRight(MissingField("accountPayments missing"))
        else Some(List.empty).toRight(MissingField("accountPayments missing"))
    } yield CrsAccount(
      account.numberType,
      accountIdentifier = AccountNumber(accountIdentifier),
      isUndocumented = isUndocumented,
      isDormant = isDormant,
      isClosed = isClosed,
      wasOpenInRP = wasAccountOpen,
      accountBalance = whatWasTheAccountBalance,
      howManyJointHolders = account.howManyJointAccountHolders,
      accountType = accountType,
      payments = if (havePayments && isAccountPaymentComplete(accountPayments)) {
        accountPayments
          .map(
            p => Payment(p.paymentType, p.accountPaymentsAmount.get)
          )
          .toList
      } else List.empty
    )

}
